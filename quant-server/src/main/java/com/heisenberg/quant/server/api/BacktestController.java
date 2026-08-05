package com.heisenberg.quant.server.api;

import com.heisenberg.quant.backtest.engine.BacktestEngine;
import com.heisenberg.quant.common.event.EventBus;
import com.heisenberg.quant.common.util.DateUtils;
import com.heisenberg.quant.dao.entity.DailyBarDO;
import com.heisenberg.quant.dao.entity.StockDO;
import com.heisenberg.quant.dao.mapper.DailyBarMapper;
import com.heisenberg.quant.dao.mapper.StockMapper;
import com.heisenberg.quant.domain.model.*;
import com.heisenberg.quant.report.HtmlReportGenerator;
import com.heisenberg.quant.report.ReportMetrics;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 回测 / 报告 API。
 */
@Tag(name = "回测报告", description = "策略回测、HTML 报告生成")
@RestController
@RequestMapping("/api")
public class BacktestController {

    @Autowired
    private DailyBarMapper dailyBarMapper;

    @Autowired
    private StockMapper stockMapper;

    @Value("${quant.report-dir:./reports}")
    private String reportDir;

    /**
     * 触发一次回测。
     * POST /api/backtest?start=2020-01-01&end=2024-12-31&universe=hs300
     */
    @Operation(summary = "执行策略回测", description = "对指定标的池和区间执行多因子策略回测，返回年化收益/最大回撤/夏普等指标")
    @PostMapping("/backtest")
    public BacktestResult backtest(
            @Parameter(description = "开始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @Parameter(description = "结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @Parameter(description = "标的池（hs300/zz500/zz1000/all）") @RequestParam(defaultValue = "hs300") String universe) {

        StrategyConfig config = StrategyConfig.defaults();
        config.setUniverse(universe);

        // 1. 加载标的池
        List<StockDO> stocks = "all".equals(universe)
                ? stockMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StockDO>()
                        .eq(StockDO::getStatus, 1))
                : stockMapper.selectByIndex(universe);

        // 2. 每只股票拉日线，构建 symbol → bars
        Map<String, List<DailyBar>> data = new LinkedHashMap<>();
        for (StockDO s : stocks) {
            List<DailyBarDO> rows = dailyBarMapper.selectRange(s.getSymbol(), start, end);
            if (rows.size() < 60) continue;
            data.put(s.getSymbol(), rows.stream().map(BacktestController::toBar).collect(Collectors.toList()));
        }

        if (data.isEmpty()) {
            BacktestResult r = new BacktestResult();
            r.setBtName("no-data");
            return r;
        }

        // 3. 取所有股票日期的并集作为交易日序列
        List<LocalDate> tradeDates = data.values().stream()
                .flatMap(List::stream).map(DailyBar::getTradeDate)
                .distinct().sorted().collect(Collectors.toList());

        EventBus bus = new SimpleEventBus();
        BacktestEngine engine = new BacktestEngine(config, tradeDates, data, bus);
        BacktestResult result = engine.run();
        result.setBtName(universe + "_" + DateUtils.format(start) + "_" + DateUtils.format(end));

        // 4. 附加上报指标
        result.setSharpe(BigDecimal.valueOf(ReportMetrics.sharpe(engine.getNavs(), 0.03)));
        result.setCalmar(BigDecimal.valueOf(ReportMetrics.calmar(
                result.getAnnualReturn() == null ? 0 : result.getAnnualReturn().doubleValue(),
                result.getMaxDrawdown() == null ? 0 : result.getMaxDrawdown().doubleValue())));
        result.setWinRate(BigDecimal.valueOf(ReportMetrics.winRate(engine.getOrders())));
        result.setTotalTrades(engine.getOrders().size());

        return result;
    }

    /**
     * 回测并生成 HTML 报告。
     * POST /api/backtest/report?start=2020-01-01&end=2024-12-31&universe=hs300
     */
    @Operation(summary = "回测并生成 HTML 报告", description = "执行回测后生成包含净值曲线/回撤/月度热力图的 HTML 报告")
    @PostMapping("/backtest/report")
    public Map<String, Object> backtestAndReport(
            @Parameter(description = "开始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @Parameter(description = "结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end,
            @Parameter(description = "标的池（hs300/zz500/zz1000/all）") @RequestParam(defaultValue = "hs300") String universe) {

        // 复用回测逻辑
        BacktestResult result = backtest(start, end, universe);
        if ("no-data".equals(result.getBtName())) {
            return Map.of("code", 1, "message", "无数据，请先拉取日线");
        }

        // 重新跑一次拿到 navs/orders（简化：直接调私有逻辑代价大，这里再跑一次，数据量小可接受）
        StrategyConfig config = StrategyConfig.defaults();
        config.setUniverse(universe);
        List<StockDO> stocks = "all".equals(universe)
                ? stockMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StockDO>().eq(StockDO::getStatus, 1))
                : stockMapper.selectByIndex(universe);
        Map<String, List<DailyBar>> data = new LinkedHashMap<>();
        for (StockDO s : stocks) {
            List<DailyBarDO> rows = dailyBarMapper.selectRange(s.getSymbol(), start, end);
            if (rows.size() < 60) continue;
            data.put(s.getSymbol(), rows.stream().map(BacktestController::toBar).collect(Collectors.toList()));
        }
        List<LocalDate> tradeDates = data.values().stream().flatMap(List::stream).map(DailyBar::getTradeDate).distinct().sorted().collect(Collectors.toList());
        BacktestEngine engine = new BacktestEngine(config, tradeDates, data, new SimpleEventBus());
        engine.run();

        try {
            Path p = new HtmlReportGenerator().write(result, engine.getNavs(), engine.getOrders(), Path.of(reportDir));
            return Map.of("code", 0, "message", "ok", "report", p.toAbsolutePath().toString(),
                    "btId", result.getBtId() == null ? 0 : result.getBtId());
        } catch (Exception e) {
            return Map.of("code", 2, "message", "报告生成失败: " + e.getMessage());
        }
    }

    private static DailyBar toBar(DailyBarDO d) {
        return DailyBar.builder()
                .symbol(d.getSymbol()).tradeDate(d.getTradeDate())
                .open(d.getOpen()).high(d.getHigh()).low(d.getLow()).close(d.getClose())
                .volume(d.getVolume()).amount(d.getAmount()).pctChg(d.getPctChg()).build();
    }

    /** 简易事件总线。*/
    private static class SimpleEventBus implements EventBus {
        @Override public void register(Object listener) {}
        @Override public void post(com.heisenberg.quant.common.event.Event event) {}
    }
}
