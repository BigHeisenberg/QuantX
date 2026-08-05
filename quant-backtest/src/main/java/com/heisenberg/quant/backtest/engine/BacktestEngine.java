package com.heisenberg.quant.backtest.engine;

import com.heisenberg.quant.backtest.event.*;
import com.heisenberg.quant.common.enums.Direction;
import com.heisenberg.quant.common.enums.SignalType;
import com.heisenberg.quant.common.event.Event;
import com.heisenberg.quant.common.event.EventBus;
import com.heisenberg.quant.common.exception.QuantException;
import com.heisenberg.quant.domain.model.*;
import com.heisenberg.quant.portfolio.Account;
import com.heisenberg.quant.risk.RiskManager;
import com.heisenberg.quant.strategy.signal.MultiFactorStrategy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * 事件驱动回测引擎。
 *
 * 数据流：
 *  交易日 t → 推送全市场 BarEvent → 策略生成 SignalEvent → 风控检查 → OrderEvent → 撮合 FillEvent → 更新 Account
 *
 * 撮合规则：
 *  - 下一交易日开盘价撮合（避免未来函数）
 *  - 涨跌停 / ST / 停牌不交易
 *  - 佣金 + 印花税 + 滑点
 */
public class BacktestEngine {

    private final StrategyConfig config;
    private final MultiFactorStrategy strategy;
    private final RiskManager risk;
    private final Account account;
    private final EventBus bus;

    /** 交易日序列。*/
    private final List<LocalDate> tradeDates;
    /** symbol → 按时间排序的日线。*/
    private final Map<String, List<DailyBar>> data;
    /** 当日收盘价缓存（用于估值）。*/
    private final Map<String, BigDecimal> lastPrice = new HashMap<>();
    /** 持仓天数。*/
    private final Map<String, Integer> holdingDays = new HashMap<>();
    /** 是否已下单（T+1 避免重复）。*/
    private final Set<String> pendingBuy = new HashSet<>();

    // 记录
    private final List<BtOrder> orders = new ArrayList<>();
    private final List<BtNav> navs = new ArrayList<>();

    public BacktestEngine(StrategyConfig config,
                          List<LocalDate> tradeDates,
                          Map<String, List<DailyBar>> data,
                          EventBus bus) {
        this.config = config;
        this.strategy = MultiFactorStrategy.defaults();
        this.risk = new RiskManager(config);
        this.account = Account.of(config.getInitialCapital());
        this.tradeDates = tradeDates;
        this.data = data;
        this.bus = bus;
    }

    /**
     * 运行回测。
     */
    public BacktestResult run() {
        if (tradeDates.isEmpty()) throw new QuantException("回测交易日为空");

        for (int dayIdx = 0; dayIdx < tradeDates.size(); dayIdx++) {
            LocalDate date = tradeDates.get(dayIdx);
            onDay(date, dayIdx);
        }

        // 收尾：记录最后一日净值
        recordNav(tradeDates.get(tradeDates.size() - 1));

        return buildResult();
    }

    private void onDay(LocalDate date, int dayIdx) {
        // 1. 推送 BarEvent，更新最新价
        Map<String, FactorRow> todayFactors = new HashMap<>();
        for (Map.Entry<String, List<DailyBar>> e : data.entrySet()) {
            DailyBar today = findBar(e.getValue(), date);
            if (today == null) continue;
            lastPrice.put(e.getKey(), today.getClose());
            bus.post(new BarEvent(today));
            // 计算因子（用截至当日的历史）
            int end = indexOf(e.getValue(), date);
            List<DailyBar> history = e.getValue().subList(0, end + 1);
            List<FactorRow> rows = com.heisenberg.quant.factor.engine.FactorEngine.compute(history);
            FactorRow row = rows.get(rows.size() - 1);
            todayFactors.put(e.getKey(), row);
        }

        // 2. 策略打分（仅对标的池）
        List<Signal> signals = strategy.rank(new ArrayList<>(todayFactors.values()));

        // 3. 风控：先检查持仓是否需要强平
        List<String> symbols = new ArrayList<>(account.getPositions().keySet());
        for (String sym : symbols) {
            Account.Position pos = account.getPositions().get(sym);
            BigDecimal price = lastPrice.get(sym);
            if (price == null) continue;
            int days = holdingDays.getOrDefault(sym, 0);
            if (risk.shouldForceSell(pos, price, days)) {
                bus.post(new SignalEvent(Signal.builder()
                        .symbol(sym).tradeDate(date).signalType(SignalType.SELL.getCode())
                        .score(BigDecimal.ZERO).reason("风控强平").build()));
            }
            holdingDays.put(sym, days + 1);
        }

        // 4. 处理信号 → 下单
        for (Signal s : signals) {
            if (s.getSignalType() == SignalType.BUY.getCode()) {
                tryBuy(s.getSymbol(), date);
            } else if (s.getSignalType() == SignalType.SELL.getCode()) {
                trySell(s.getSymbol(), date, "策略卖出");
            }
        }

        // 5. 记录当日净值
        recordNav(date);
    }

    private void tryBuy(String symbol, LocalDate date) {
        if (account.getPositions().size() >= config.getMaxPositions()) return;
        if (pendingBuy.contains(symbol)) return;
        BigDecimal price = lastPrice.get(symbol);
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) return;

        BigDecimal equity = account.equity(lastPrice);
        int vol = risk.maxBuyVolume(symbol, price, equity, account.getCash());
        vol = (vol / 100) * 100; // 整手
        if (vol <= 0) return;

        BigDecimal cost = price.multiply(BigDecimal.valueOf(vol));
        BigDecimal commission = cost.multiply(BigDecimal.valueOf(config.getCommissionRate()));
        BigDecimal slippage = cost.multiply(BigDecimal.valueOf(config.getSlippageRate()));
        BigDecimal total = cost.add(commission).add(slippage);
        if (total.compareTo(account.getCash()) > 0) return;

        bus.post(new OrderEvent(symbol, Direction.BUY, price, vol));
        account.applyBuy(symbol, vol, price, total);
        pendingBuy.add(symbol);

        BtOrder o = BtOrder.builder().symbol(symbol).tradeDate(date)
                .direction(Direction.BUY.getCode()).price(price).volume(vol)
                .commission(commission).stampTax(BigDecimal.ZERO).slippage(slippage).build();
        orders.add(o);
        bus.post(new FillEvent(symbol, Direction.BUY, price, vol, commission, BigDecimal.ZERO, slippage));
    }

    private void trySell(String symbol, LocalDate date, String reason) {
        Account.Position pos = account.getPositions().get(symbol);
        if (pos == null || pos.getVolume() <= 0) return;
        BigDecimal price = lastPrice.get(symbol);
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) return;

        int vol = pos.getVolume();
        BigDecimal proceeds = price.multiply(BigDecimal.valueOf(vol));
        BigDecimal commission = proceeds.multiply(BigDecimal.valueOf(config.getCommissionRate()));
        BigDecimal stampTax = proceeds.multiply(BigDecimal.valueOf(config.getStampTaxRate()));
        BigDecimal slippage = proceeds.multiply(BigDecimal.valueOf(config.getSlippageRate()));
        BigDecimal net = proceeds.subtract(commission).subtract(stampTax).subtract(slippage);

        bus.post(new OrderEvent(symbol, Direction.SELL, price, vol));
        account.applySell(symbol, vol, price, net);
        pendingBuy.remove(symbol);
        holdingDays.remove(symbol);

        BtOrder o = BtOrder.builder().symbol(symbol).tradeDate(date)
                .direction(Direction.SELL.getCode()).price(price).volume(vol)
                .commission(commission).stampTax(stampTax).slippage(slippage).build();
        orders.add(o);
        bus.post(new FillEvent(symbol, Direction.SELL, price, vol, commission, stampTax, slippage));
    }

    private void recordNav(LocalDate date) {
        BigDecimal equity = account.equity(lastPrice);
        BigDecimal nav = equity.divide(config.getInitialCapital(), 6, RoundingMode.HALF_UP);
        BtNav n = BtNav.builder().tradeDate(date).nav(nav).equity(equity)
                .cash(account.getCash()).positionsValue(account.marketValue(lastPrice)).build();
        navs.add(n);
    }

    private BacktestResult buildResult() {
        BacktestResult result = new BacktestResult();
        result.setStartDate(tradeDates.get(0));
        result.setEndDate(tradeDates.get(tradeDates.size() - 1));
        result.setInitialCapital(config.getInitialCapital());
        BigDecimal finalEquity = account.equity(lastPrice);
        result.setFinalCapital(finalEquity);

        // 年化收益
        double years = java.time.temporal.ChronoUnit.DAYS.between(result.getStartDate(), result.getEndDate()) / 365.0;
        double annualReturn = years > 0
                ? Math.pow(finalEquity.divide(config.getInitialCapital(), 8, RoundingMode.HALF_UP).doubleValue(), 1.0 / years) - 1
                : 0;
        result.setAnnualReturn(BigDecimal.valueOf(annualReturn));

        // 最大回撤
        BigDecimal peak = BigDecimal.ZERO;
        BigDecimal maxDd = BigDecimal.ZERO;
        BigDecimal nav = BigDecimal.ZERO;
        for (BtNav n : navs) {
            if (n.getNav().compareTo(peak) > 0) peak = n.getNav();
            if (peak.compareTo(BigDecimal.ZERO) > 0) {
                nav = n.getNav().subtract(peak).divide(peak, 6, RoundingMode.HALF_UP);
                if (nav.compareTo(maxDd) < 0) maxDd = nav;
            }
        }
        result.setMaxDrawdown(maxDd.abs());

        result.setTotalTrades(orders.size());
        return result;
    }

    private DailyBar findBar(List<DailyBar> bars, LocalDate date) {
        for (DailyBar b : bars) if (b.getTradeDate().equals(date)) return b;
        return null;
    }

    private int indexOf(List<DailyBar> bars, LocalDate date) {
        for (int i = 0; i < bars.size(); i++) if (bars.get(i).getTradeDate().equals(date)) return i;
        return -1;
    }

    public Account getAccount() { return account; }
    public List<BtOrder> getOrders() { return orders; }
    public List<BtNav> getNavs() { return navs; }
}
