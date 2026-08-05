package com.heisenberg.quant.server.api;

import com.heisenberg.quant.backtest.engine.MonteCarloValidator;
import com.heisenberg.quant.backtest.engine.WalkForwardEngine;
import com.heisenberg.quant.broker.AccountSnapshot;
import com.heisenberg.quant.broker.Broker;
import com.heisenberg.quant.broker.OrderRequest;
import com.heisenberg.quant.broker.PositionSnapshot;
import com.heisenberg.quant.dao.entity.DailyBarDO;
import com.heisenberg.quant.dao.mapper.DailyBarMapper;
import com.heisenberg.quant.domain.model.BacktestResult;
import com.heisenberg.quant.domain.model.DailyBar;
import com.heisenberg.quant.domain.model.StrategyConfig;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 过拟合检验 + 实盘 API。
 */
@RestController
@RequestMapping("/api")
public class ValidationController {

    @Autowired
    private DailyBarMapper dailyBarMapper;

    @Autowired
    private Broker broker;

    /**
     * Walk-Forward 滚动窗口过拟合检验。
     * POST /api/validate/walk-forward?symbol=600519&start=2020-01-01&end=2024-12-31
     */
    @PostMapping("/validate/walk-forward")
    public BacktestResult walkForward(
            @RequestParam String symbol,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        List<DailyBar> bars = loadBars(symbol, start, end);
        WalkForwardEngine engine = WalkForwardEngine.defaults();
        return engine.run(symbol, bars, StrategyConfig.defaults());
    }

    /**
     * 蒙特卡洛检验。
     * POST /api/validate/monte-carlo?symbol=600519&start=2020-01-01&end=2024-12-31
     */
    @PostMapping("/validate/monte-carlo")
    public Map<String, Object> monteCarlo(
            @RequestParam String symbol,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        List<DailyBar> bars = loadBars(symbol, start, end);
        List<LocalDate> dates = bars.stream().map(DailyBar::getTradeDate).toList();
        MonteCarloValidator mc = MonteCarloValidator.defaults();
        MonteCarloValidator.McResult r = mc.validate(bars, dates, StrategyConfig.defaults());
        return Map.of("code", 0, "data", Map.of(
                "mcMeanReturn", r.mean(),
                "mcConfLow", r.confLow(),
                "mcConfHigh", r.confHigh(),
                "mcPValue", r.pValue(),
                "paramRobustnessReturn", r.robustnessReturn()
        ));
    }

    /**
     * 实盘 / 模拟盘 下单。
     * POST /api/broker/order?symbol=600519&action=BUY&volume=100
     */
    @PostMapping("/broker/order")
    public Map<String, Object> order(
            @RequestParam String symbol,
            @RequestParam String action,
            @RequestParam int volume) {
        OrderRequest req = OrderRequest.builder()
                .symbol(symbol)
                .action(OrderRequest.Action.valueOf(action.toUpperCase()))
                .volume(volume)
                .orderType("MARKET")
                .build();
        String oid = broker.placeOrder(req);
        return Map.of("code", 0, "orderId", oid == null ? "" : oid, "broker", broker.name());
    }

    /**
     * 查询账户。
     * GET /api/broker/account
     */
    @GetMapping("/broker/account")
    public AccountSnapshot account() {
        return broker.queryAccount();
    }

    /**
     * 查询持仓。
     * GET /api/broker/position?symbol=600519
     */
    @GetMapping("/broker/position")
    public PositionSnapshot position(@RequestParam String symbol) {
        return broker.queryPosition(symbol);
    }

    private List<DailyBar> loadBars(String symbol, LocalDate start, LocalDate end) {
        List<DailyBarDO> rows = dailyBarMapper.selectRange(symbol, start, end);
        return rows.stream().map(d -> DailyBar.builder()
                .symbol(d.getSymbol()).tradeDate(d.getTradeDate())
                .open(d.getOpen()).high(d.getHigh()).low(d.getLow()).close(d.getClose())
                .volume(d.getVolume()).amount(d.getAmount()).pctChg(d.getPctChg()).adjFactor(d.getAdjFactor())
                .build()).collect(Collectors.toList());
    }
}
