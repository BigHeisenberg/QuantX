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
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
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
@Tag(name = "过拟合检验", description = "Walk-Forward 滚动窗口检验、蒙特卡洛模拟、实盘/模拟盘下单与查询")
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
    @Operation(summary = "Walk-Forward 滚动窗口过拟合检验", description = "通过滚动窗口方式对策略进行过拟合检验，输出回测结果")
    @PostMapping("/validate/walk-forward")
    public BacktestResult walkForward(
            @Parameter(description = "标的代码，如 600519") @RequestParam String symbol,
            @Parameter(description = "起始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @Parameter(description = "结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        List<DailyBar> bars = loadBars(symbol, start, end);
        WalkForwardEngine engine = WalkForwardEngine.defaults();
        return engine.run(symbol, bars, StrategyConfig.defaults());
    }

    /**
     * 蒙特卡洛检验。
     * POST /api/validate/monte-carlo?symbol=600519&start=2020-01-01&end=2024-12-31
     */
    @Operation(summary = "蒙特卡洛检验", description = "基于蒙特卡洛模拟计算收益分布、置信区间、p 值与参数稳健性")
    @PostMapping("/validate/monte-carlo")
    public Map<String, Object> monteCarlo(
            @Parameter(description = "标的代码，如 600519") @RequestParam String symbol,
            @Parameter(description = "起始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @Parameter(description = "结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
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
    @Operation(summary = "实盘/模拟盘下单", description = "提交买入或卖出委托")
    @PostMapping("/broker/order")
    public Map<String, Object> order(
            @Parameter(description = "标的代码，如 600519") @RequestParam String symbol,
            @Parameter(description = "交易动作，BUY 或 SELL") @RequestParam String action,
            @Parameter(description = "交易数量（股）") @RequestParam int volume) {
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
    @Operation(summary = "查询账户", description = "查询当前账户资金快照")
    @GetMapping("/broker/account")
    public AccountSnapshot account() {
        return broker.queryAccount();
    }

    /**
     * 查询持仓。
     * GET /api/broker/position?symbol=600519
     */
    @Operation(summary = "查询持仓", description = "查询指定标的的持仓快照")
    @GetMapping("/broker/position")
    public PositionSnapshot position(@Parameter(description = "标的代码，如 600519") @RequestParam String symbol) {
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
