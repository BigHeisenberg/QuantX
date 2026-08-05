package com.heisenberg.quant.server.api;

import com.heisenberg.quant.dao.entity.DailyBarDO;
import com.heisenberg.quant.dao.entity.StockDO;
import com.heisenberg.quant.dao.mapper.DailyBarMapper;
import com.heisenberg.quant.dao.mapper.StockMapper;
import com.heisenberg.quant.domain.model.DailyBar;
import com.heisenberg.quant.factor.engine.FactorEngine;
import com.heisenberg.quant.factor.engine.FactorNeutralizer;
import com.heisenberg.quant.report.FactorAnalysis;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 因子分析 / 中性化 API。
 */
@Tag(name = "因子分析", description = "因子 IC/IR 分析、因子中性化处理")
@RestController
@RequestMapping("/api/factor")
public class FactorController {

    @Autowired
    private DailyBarMapper dailyBarMapper;

    @Autowired
    private StockMapper stockMapper;

    /**
     * IC / IR 分析：计算某因子与未来 N 日收益的秩相关。
     *
     * POST /api/factor/ic?indexCode=hs300&factor=rsi6&forwardDays=5&start=2020-01-01&end=2024-12-31
     */
    @Operation(summary = "IC/IR 分析", description = "计算指定因子与未来 N 日收益的秩相关（IC），并汇总 IC 均值、标准差、IR、t 统计量与评级")
    @PostMapping("/ic")
    public Map<String, Object> icAnalysis(
            @Parameter(description = "指数代码，如 hs300；all 表示全市场") @RequestParam(defaultValue = "hs300") String indexCode,
            @Parameter(description = "因子名称，如 rsi6、ma20") @RequestParam String factor,
            @Parameter(description = "未来收益回看天数") @RequestParam(defaultValue = "5") int forwardDays,
            @Parameter(description = "起始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @Parameter(description = "结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {

        // 1. 标的池
        List<StockDO> stocks = "all".equals(indexCode)
                ? stockMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StockDO>().eq(StockDO::getStatus, 1))
                : stockMapper.selectByIndex(indexCode);
        if (stocks.isEmpty()) return Map.of("code", 1, "message", "标的池为空");

        // 2. 每只股票：计算因子 + 未来收益
        Map<String, Map<String, BigDecimal>> factorByDate = new LinkedHashMap<>();
        Map<String, Map<String, BigDecimal>> returnByDate = new LinkedHashMap<>();

        for (StockDO s : stocks) {
            List<DailyBarDO> rows = dailyBarMapper.selectRange(s.getSymbol(),
                    start.minusDays(30), end.plusDays(forwardDays * 2L));
            if (rows.size() < 60) continue;
            List<DailyBar> bars = rows.stream().map(this::toBar).collect(Collectors.toList());
            // 按日期排序
            bars.sort(Comparator.comparing(DailyBar::getTradeDate));
            List<com.heisenberg.quant.domain.model.FactorRow> factorRows = FactorEngine.compute(bars);

            for (int i = 0; i < bars.size(); i++) {
                LocalDate date = bars.get(i).getTradeDate();
                if (date.isBefore(start) || date.isAfter(end)) continue;
                BigDecimal fv = factorValue(factorRows.get(i), factor);
                if (fv == null) continue;
                factorByDate.computeIfAbsent(date.toString(), k -> new HashMap<>()).put(s.getSymbol(), fv);

                // 未来 N 日收益
                int futureIdx = i + forwardDays;
                if (futureIdx < bars.size()) {
                    double p0 = bars.get(i).close();
                    double p1 = bars.get(futureIdx).close();
                    if (p0 > 0) {
                        BigDecimal ret = BigDecimal.valueOf((p1 - p0) / p0).setScale(6, BigDecimal.ROUND_HALF_UP);
                        returnByDate.computeIfAbsent(date.toString(), k -> new HashMap<>()).put(s.getSymbol(), ret);
                    }
                }
            }
        }

        // 3. IC 序列 + 汇总
        List<Double> icSeries = FactorAnalysis.icSeries(factorByDate, returnByDate);
        FactorAnalysis.IcReport report = FactorAnalysis.summarize(icSeries);
        return Map.of("code", 0, "data", Map.of(
                "factor", factor,
                "forwardDays", forwardDays,
                "icMean", report.icMean(),
                "icStd", report.icStd(),
                "ir", report.ir(),
                "tStat", report.tStat(),
                "positiveRate", report.positiveRate(),
                "grade", report.grade(),
                "sampleDays", icSeries.size()
        ));
    }

    /**
     * 因子中性化演示：对某日全市场因子做行业 / 市值中性化，返回前后对比。
     *
     * POST /api/factor/neutralize?tradeDate=2024-12-31&mode=BOTH
     */
    @Operation(summary = "因子中性化", description = "对某日全市场因子做行业 / 市值中性化，返回中性化前后对比结果")
    @PostMapping("/neutralize")
    public Map<String, Object> neutralize(
            @Parameter(description = "交易日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate tradeDate,
            @Parameter(description = "中性化模式：INDUSTRY / CAPITAL / BOTH") @RequestParam(defaultValue = "INDUSTRY") String mode) {
        // 简化演示：取当日有日线的股票
        List<DailyBarDO> rows = dailyBarMapper.selectByDate(tradeDate);
        if (rows.isEmpty()) return Map.of("code", 1, "message", "当日无数据");

        Map<String, String> industryMap = new HashMap<>();
        Map<String, BigDecimal> capMap = new HashMap<>();
        List<DailyBar> bars = new ArrayList<>();
        for (DailyBarDO d : rows) {
            bars.add(toBar(d));
            StockDO s = stockMapper.selectOne(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StockDO>()
                    .eq(StockDO::getSymbol, d.getSymbol()));
            if (s != null) {
                industryMap.put(d.getSymbol(), s.getIndustry() == null ? "其他" : s.getIndustry());
                capMap.put(d.getSymbol(), BigDecimal.valueOf(200 + Math.random() * 800));
            }
        }

        List<com.heisenberg.quant.domain.model.FactorRow> rows2 = FactorEngine.compute(
                bars.stream().sorted(Comparator.comparing(DailyBar::getTradeDate)).collect(Collectors.toList()));
        // 仅取最后一行（当日）
        List<com.heisenberg.quant.domain.model.FactorRow> today = rows2.isEmpty()
                ? List.of()
                : List.of(rows2.get(rows2.size() - 1));

        FactorNeutralizer.Mode m = FactorNeutralizer.Mode.valueOf(mode.toUpperCase());
        List<com.heisenberg.quant.domain.model.FactorRow> neu = FactorNeutralizer.neutralize(
                today, new FactorNeutralizer.Context(industryMap, capMap), m);

        Map<String, Double> before = new HashMap<>();
        Map<String, Double> after = new HashMap<>();
        if (!today.isEmpty()) {
            com.heisenberg.quant.domain.model.FactorRow r = today.get(0);
            before.put("rsi6", r.getRsi6() == null ? 0 : r.getRsi6().doubleValue());
            before.put("ma20", r.getMa20() == null ? 0 : r.getMa20().doubleValue());
        }
        if (!neu.isEmpty()) {
            com.heisenberg.quant.domain.model.FactorRow r = neu.get(0);
            after.put("rsi6_neu", r.getRsi6() == null ? 0 : r.getRsi6().doubleValue());
            after.put("ma20_neu", r.getMa20() == null ? 0 : r.getMa20().doubleValue());
        }
        return Map.of("code", 0, "data", Map.of("before", before, "after", after, "mode", mode));
    }

    private BigDecimal factorValue(com.heisenberg.quant.domain.model.FactorRow r, String name) {
        try {
            java.lang.reflect.Field f = com.heisenberg.quant.domain.model.FactorRow.class.getDeclaredField(name);
            f.setAccessible(true);
            return (BigDecimal) f.get(r);
        } catch (Exception e) {
            return null;
        }
    }

    private DailyBar toBar(DailyBarDO d) {
        return DailyBar.builder()
                .symbol(d.getSymbol()).tradeDate(d.getTradeDate())
                .open(d.getOpen()).high(d.getHigh()).low(d.getLow()).close(d.getClose())
                .volume(d.getVolume()).amount(d.getAmount()).pctChg(d.getPctChg()).adjFactor(d.getAdjFactor())
                .build();
    }
}
