package com.heisenberg.quant.broker;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 模拟盘：纯内存撮合，用于策略验证。
 *
 * 撮合规则：
 *  - 市价单按当前价成交（含滑点）
 *  - 佣金万 2.5，卖出印花税千 1
 *  - 整手买入
 */
public class MockBroker implements Broker {

    private static final Logger log = LoggerFactory.getLogger(MockBroker.class);
    private static final BigDecimal COMMISSION_RATE = new BigDecimal("0.00025");
    private static final BigDecimal STAMP_TAX_RATE = new BigDecimal("0.001");
    private static final BigDecimal SLIPPAGE_RATE = new BigDecimal("0.001");

    private BigDecimal cash;
    private final Map<String, MockPosition> positions = new HashMap<>();
    private final Map<String, BigDecimal> priceMap = new HashMap<>();
    private final AtomicLong orderSeq = new AtomicLong();
    private long tradeCount = 0;

    public MockBroker(BigDecimal initialCash) {
        this.cash = initialCash;
    }

    /** 更新市价（策略 / 行情推送）。*/
    public void updatePrice(String symbol, BigDecimal price) {
        priceMap.put(symbol, price);
    }

    @Override
    public synchronized String orderId() {
        return "MOCK-" + orderSeq.incrementAndGet();
    }

    @Override
    public String placeOrder(OrderRequest req) {
        BigDecimal price = req.getPrice() == null ? priceMap.get(req.getSymbol()) : req.getPrice();
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            log.warn("[mock] 无报价，拒单 {}", req.getSymbol());
            return null;
        }
        // 滑点
        BigDecimal slip = price.multiply(SLIPPAGE_RATE);
        BigDecimal fillPrice = req.getAction() == OrderRequest.Action.BUY
                ? price.add(slip) : price.subtract(slip);
        int vol = req.getVolume();
        if (vol <= 0) return null;

        String orderId = orderId();
        if (req.getAction() == OrderRequest.Action.BUY) {
            BigDecimal cost = fillPrice.multiply(BigDecimal.valueOf(vol));
            BigDecimal commission = cost.multiply(COMMISSION_RATE).max(new BigDecimal("5"));
            BigDecimal total = cost.add(commission);
            if (total.compareTo(cash) > 0) {
                log.warn("[mock] 资金不足，拒单 {}", req.getSymbol());
                return null;
            }
            cash = cash.subtract(total);
            MockPosition p = positions.computeIfAbsent(req.getSymbol(), MockPosition::new);
            p.avgCost = p.totalCost().add(cost).divide(BigDecimal.valueOf(p.volume + vol), 6, RoundingMode.HALF_UP);
            p.volume += vol;
        } else {
            MockPosition p = positions.get(req.getSymbol());
            if (p == null || p.volume < vol) {
                log.warn("[mock] 持仓不足，拒单 {}", req.getSymbol());
                return null;
            }
            BigDecimal proceeds = fillPrice.multiply(BigDecimal.valueOf(vol));
            BigDecimal commission = proceeds.multiply(COMMISSION_RATE).max(new BigDecimal("5"));
            BigDecimal stampTax = proceeds.multiply(STAMP_TAX_RATE);
            cash = cash.add(proceeds).subtract(commission).subtract(stampTax);
            p.volume -= vol;
            if (p.volume == 0) positions.remove(req.getSymbol());
        }
        tradeCount++;
        log.info("[mock] 成交 {} {} {} × {} @ {}", orderId, req.getAction(), req.getSymbol(), vol, fillPrice);
        return orderId;
    }

    @Override
    public AccountSnapshot queryAccount() {
        BigDecimal mv = BigDecimal.ZERO;
        List<PositionSnapshot> list = new ArrayList<>();
        for (MockPosition p : positions.values()) {
            BigDecimal price = priceMap.getOrDefault(p.symbol, p.avgCost);
            BigDecimal marketValue = price.multiply(BigDecimal.valueOf(p.volume));
            mv = mv.add(marketValue);
            list.add(PositionSnapshot.builder()
                    .symbol(p.symbol).volume(p.volume).avgCost(p.avgCost)
                    .currentPrice(price).marketValue(marketValue)
                    .pnl(marketValue.subtract(p.avgCost.multiply(BigDecimal.valueOf(p.volume)))).build());
        }
        return AccountSnapshot.builder()
                .totalAsset(cash.add(mv)).cash(cash).marketValue(mv).positions(list).build();
    }

    @Override
    public PositionSnapshot queryPosition(String symbol) {
        MockPosition p = positions.get(symbol);
        if (p == null) return PositionSnapshot.builder().symbol(symbol).volume(0).build();
        BigDecimal price = priceMap.getOrDefault(symbol, p.avgCost);
        return PositionSnapshot.builder().symbol(symbol).volume(p.volume).avgCost(p.avgCost)
                .currentPrice(price)
                .marketValue(price.multiply(BigDecimal.valueOf(p.volume)))
                .pnl(price.multiply(BigDecimal.valueOf(p.volume)).subtract(p.avgCost.multiply(BigDecimal.valueOf(p.volume))))
                .build();
    }

    @Override
    public String name() { return "MOCK"; }

    public long getTradeCount() { return tradeCount; }

    /** 内部持仓。*/
    private static class MockPosition {
        final String symbol;
        int volume;
        BigDecimal avgCost = BigDecimal.ZERO;
        MockPosition(String symbol) { this.symbol = symbol; }
        BigDecimal totalCost() { return avgCost.multiply(BigDecimal.valueOf(volume)); }
    }
}
