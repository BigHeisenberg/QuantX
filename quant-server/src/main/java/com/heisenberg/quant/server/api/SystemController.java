package com.heisenberg.quant.server.api;

import com.heisenberg.quant.backtest.accelerator.BacktestAccelerator;
import com.heisenberg.quant.factor.registry.FactorMetadata;
import com.heisenberg.quant.factor.registry.FactorRegistry;
import com.heisenberg.quant.report.portfolio.PortfolioOptimizer;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * 因子数据库 / 组合优化 / 回测加速 API。
 */
@Tag(name = "因子数据库与组合", description = "因子注册表管理、组合优化、回测加速")
@RestController
@RequestMapping("/api/system")
public class SystemController {

    @Autowired
    private FactorRegistry factorRegistry;

    /**
     * 因子注册表列表。
     * GET /api/system/factors?status=ACTIVE
     */
    @Operation(summary = "因子注册表列表", description = "查询因子元数据列表，可按状态过滤")
    @GetMapping("/factors")
    public List<FactorMetadata> factors(@Parameter(description = "因子状态过滤，如 ACTIVE") @RequestParam(required = false) String status) {
        if (status == null) return factorRegistry.listAll();
        return factorRegistry.listActive().stream()
                .filter(m -> m.getStatus().name().equalsIgnoreCase(status))
                .toList();
    }

    /**
     * 推荐因子。
     * GET /api/system/factors/recommend?topN=10
     */
    @Operation(summary = "推荐因子", description = "按综合评分推荐 TOP N 个因子")
    @GetMapping("/factors/recommend")
    public List<FactorMetadata> recommend(@Parameter(description = "推荐数量") @RequestParam(defaultValue = "10") int topN) {
        return factorRegistry.recommend(topN);
    }

    /**
     * 更新因子 IC 统计。
     * POST /api/system/factors/ic?name=rsi6&icMean=0.04&ir=0.5&tStat=2.5&sampleDays=250
     */
    @Operation(summary = "更新因子 IC 统计", description = "更新指定因子的 IC 均值、IR、t 统计量与样本天数")
    @PostMapping("/factors/ic")
    public Map<String, Object> updateIc(@Parameter(description = "因子名称") @RequestParam String name,
                                        @Parameter(description = "IC 均值") @RequestParam double icMean,
                                        @Parameter(description = "信息比率 IR") @RequestParam double ir,
                                        @Parameter(description = "t 统计量") @RequestParam double tStat,
                                        @Parameter(description = "样本天数") @RequestParam int sampleDays) {
        factorRegistry.updateIcStats(name, icMean, ir, tStat, sampleDays);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 因子去重。
     * POST /api/system/factors/deduplicate?threshold=0.7
     */
    @Operation(summary = "因子去重", description = "基于相关系数阈值对高相关因子去重，保留代表性因子")
    @PostMapping("/factors/deduplicate")
    public Map<String, Object> deduplicate(@Parameter(description = "相关系数阈值，超过则视为重复") @RequestParam(defaultValue = "0.7") double threshold) {
        // 演示：用空 map（生产环境应传入真实相关系数矩阵）
        List<String> kept = factorRegistry.deduplicate(Map.of(), threshold);
        return Map.of("code", 0, "data", Map.of("kept", kept));
    }

    /**
     * 组合优化。
     * POST /api/system/portfolio/optimize?model=risk_parity
     * body: {"cov": [[0.0004, 0.0001], [0.0001, 0.0009]], "budget": [0.5, 0.5]}
     */
    @Operation(summary = "组合优化", description = "基于协方差矩阵进行组合优化，支持最小方差、最大分散化、风险平价、风险预算等模型")
    @PostMapping("/portfolio/optimize")
    public Map<String, Object> optimize(@Parameter(description = "优化模型：min_variance / max_diversification / risk_parity / risk_budgeting") @RequestParam(defaultValue = "risk_parity") String model,
                                        @io.swagger.v3.oas.annotations.parameters.RequestBody(description = "协方差矩阵与风险预算") @RequestBody Map<String, Object> body) {
        List<List<Double>> covList = (List<List<Double>>) body.get("cov");
        int n = covList.size();
        double[][] cov = new double[n][n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) cov[i][j] = covList.get(i).get(j);

        double[] w;
        switch (model.toLowerCase()) {
            case "min_variance" -> w = PortfolioOptimizer.minVariance(cov);
            case "max_diversification" -> w = PortfolioOptimizer.maxDiversification(cov);
            case "risk_budgeting" -> {
                List<Double> budgetList = (List<Double>) body.get("budget");
                double[] budget = new double[n];
                for (int i = 0; i < n; i++) budget[i] = budgetList.get(i);
                w = PortfolioOptimizer.riskBudgeting(cov, budget, 1000, 1e-8);
            }
            default -> w = PortfolioOptimizer.riskParity(cov, 1000, 1e-8);
        }
        return Map.of("code", 0, "data", Map.of("model", model, "weights", w));
    }

    /**
     * 回测加速演示。
     * POST /api/system/backtest/accelerate
     * body: {"closeMatrix": [[...]], "signalMatrix": [[...]], "initialCapital": 1000000}
     */
    @Operation(summary = "回测加速", description = "基于矩阵运算的向量化回测加速演示，返回净值曲线与耗时")
    @PostMapping("/backtest/accelerate")
    public Map<String, Object> accelerate(@io.swagger.v3.oas.annotations.parameters.RequestBody(description = "收盘价矩阵、信号矩阵与初始资金") @RequestBody Map<String, Object> body) {
        List<List<Double>> closeList = (List<List<Double>>) body.get("closeMatrix");
        List<List<Integer>> sigList = (List<List<Integer>>) body.get("signalMatrix");
        double initialCapital = ((Number) body.getOrDefault("initialCapital", 1000000)).doubleValue();

        int stocks = closeList.size();
        int days = closeList.get(0).size();
        double[][] close = new double[stocks][days];
        int[][] sig = new int[stocks][days];
        for (int i = 0; i < stocks; i++)
            for (int j = 0; j < days; j++) {
                close[i][j] = closeList.get(i).get(j);
                sig[i][j] = sigList.get(i).get(j);
            }

        long t0 = System.nanoTime();
        double[] nav = BacktestAccelerator.run(close, sig, initialCapital, 0.00025, 0.001);
        long elapsed = (System.nanoTime() - t0) / 1_000_000;

        return Map.of("code", 0, "data", Map.of(
                "nav", nav,
                "elapsedMs", elapsed,
                "nativeLoaded", nav.length > 0
        ));
    }
}
