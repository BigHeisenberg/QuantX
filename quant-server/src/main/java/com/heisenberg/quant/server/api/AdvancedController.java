package com.heisenberg.quant.server.api;

import com.heisenberg.quant.data.realtime.MicroStructureFeatures;
import com.heisenberg.quant.data.realtime.RealtimeMarketService;
import com.heisenberg.quant.data.realtime.Tick;
import com.heisenberg.quant.factor.ml.MlFactorService;
import com.heisenberg.quant.report.risk.BarraRiskModel;
import com.heisenberg.quant.report.risk.BarraRiskModel.RiskReport;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * 高级因子 / 风险 / 实时行情 API。
 */
@Tag(name = "高级因子与风险", description = "ML 因子训练预测、Barra 风险分解、实时盘口行情")
@RestController
@RequestMapping("/api/advanced")
public class AdvancedController {

    @Autowired
    private MlFactorService mlFactorService;

    @Autowired
    private RealtimeMarketService realtimeService;

    /**
     * ML 因子训练 + 预测。
     * POST /api/advanced/ml-factor?indexCode=hs300&trainStart=2020-01-01&trainEnd=2023-12-31&predictDate=2024-12-31&forwardDays=5
     */
    @Operation(summary = "ML 因子训练预测", description = "基于历史数据训练机器学习因子，并预测指定日期的因子重要性")
    @PostMapping("/ml-factor")
    public Map<String, Object> mlFactor(
            @Parameter(description = "指数代码，如 hs300") @RequestParam(defaultValue = "hs300") String indexCode,
            @Parameter(description = "训练集起始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate trainStart,
            @Parameter(description = "训练集结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate trainEnd,
            @Parameter(description = "预测日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate predictDate,
            @Parameter(description = "未来收益回看天数") @RequestParam(defaultValue = "5") int forwardDays) {
        Map<String, Double> importance = mlFactorService.trainAndPredict(
                indexCode, trainStart, trainEnd, predictDate, forwardDays);
        return Map.of("code", 0, "data", Map.of("importance", importance));
    }

    /**
     * Barra 风险分解演示。
     * POST /api/advanced/risk?symbol=600519&weight=0.3&factorVol=0.02
     */
    @Operation(summary = "Barra 风险分解", description = "对组合进行 Barra 风险分解，输出总风险、因子风险、特异性风险及因子贡献")
    @PostMapping("/risk")
    public Map<String, Object> risk(
            @Parameter(description = "标的代码，如 600519") @RequestParam String symbol,
            @Parameter(description = "持仓权重") @RequestParam double weight,
            @Parameter(description = "因子波动率") @RequestParam(defaultValue = "0.02") double factorVol) {
        // 简化演示：单股单因子风险分解
        Map<String, Double> weights = Map.of(symbol, weight);
        Map<String, Map<String, Double>> exposures = Map.of(
                "momentum", Map.of(symbol, 0.5),
                "volatility", Map.of(symbol, -0.3),
                "size", Map.of(symbol, 0.8)
        );
        double[][] factorCov = {
                {factorVol * factorVol, 0.0001, 0.00005},
                {0.0001, 0.0004, 0.0001},
                {0.00005, 0.0001, 0.0009}
        };
        Map<String, Double> specificVar = Map.of(symbol, 0.0004);

        RiskReport r = BarraRiskModel.riskDecomposition(weights, exposures, factorCov, specificVar);
        return Map.of("code", 0, "data", Map.of(
                "totalRisk", r.totalRisk(),
                "factorRisk", r.factorRisk(),
                "specificRisk", r.specificRisk(),
                "factorRiskRatio", r.factorRiskRatio(),
                "annualizedVol", r.annualizedVol(),
                "factorContributions", r.factorContributions()
        ));
    }

    /**
     * 实时盘口特征。
     * GET /api/advanced/realtime/features?symbol=600519
     */
    @Operation(summary = "实时盘口特征", description = "获取指定标的的盘口微观结构特征")
    @GetMapping("/realtime/features")
    public MicroStructureFeatures features(@Parameter(description = "标的代码，如 600519") @RequestParam String symbol) {
        return realtimeService.getFeatures(symbol);
    }

    /**
     * 最新 tick。
     * GET /api/advanced/realtime/tick?symbol=600519
     */
    @Operation(summary = "最新 tick", description = "获取指定标的的最新 tick 行情")
    @GetMapping("/realtime/tick")
    public Tick tick(@Parameter(description = "标的代码，如 600519") @RequestParam String symbol) {
        return realtimeService.getLatestTick(symbol);
    }

    /**
     * 全市场实时特征。
     * GET /api/advanced/realtime/all
     */
    @Operation(summary = "全市场实时特征", description = "获取全市场所有标的的实时盘口特征")
    @GetMapping("/realtime/all")
    public Map<String, MicroStructureFeatures> all() {
        return realtimeService.getAllFeatures();
    }
}
