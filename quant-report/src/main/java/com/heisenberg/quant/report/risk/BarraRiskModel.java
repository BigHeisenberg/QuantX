package com.heisenberg.quant.report.risk;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Barra 风格风险模型。
 *
 * 核心概念：
 *  - 因子暴露（Factor Exposure）：组合在因子上的权重（z-score 标准化后的因子值）
 *  - 因子协方差矩阵（Factor Covariance）：因子收益的协方差
 *  - 特异性风险（Specific Risk）：不能被因子解释的残差风险
 *  - 组合风险分解：总风险 = 因子风险 + 特异性风险
 *
 * 公式：
 *  组合收益 r = X·f + ε   （X=因子暴露矩阵，f=因子收益，ε=特异性收益）
 *  组合方差 σ² = X'·Σ·X + X'·Δ·X   （Σ=因子协方差，Δ=特异性协方差对角阵）
 */
public final class BarraRiskModel {

    private BarraRiskModel() {}

    /**
     * 计算因子暴露：对每个因子做横截面 z-score。
     *
     * @param factorRows 同一交易日多只股票因子
     * @return Map<因子名, Map<股票, 暴露>>
     */
    public static Map<String, Map<String, Double>> factorExposures(List<Map<String, BigDecimal>> factorRows) {
        if (factorRows == null || factorRows.isEmpty()) return Map.of();

        // 收集所有因子名（排除元数据字段）
        Set<String> factors = new LinkedHashSet<>();
        for (Map<String, BigDecimal> row : factorRows) {
            for (String k : row.keySet()) {
                if (!"_symbol".equals(k)) factors.add(k);
            }
        }

        Map<String, Map<String, Double>> exposures = new LinkedHashMap<>();
        int n = factorRows.size();
        for (String f : factors) {
            double[] vals = new double[n];
            String[] syms = new String[n];
            for (int i = 0; i < n; i++) {
                Map<String, BigDecimal> row = factorRows.get(i);
                BigDecimal sv = row.get("_symbol");
                syms[i] = sv == null ? "s" + i : sv.toString();
                BigDecimal v = row.get(f);
                vals[i] = v == null ? 0 : v.doubleValue();
            }
            double mean = Arrays.stream(vals).average().orElse(0);
            double std = std(vals);
            Map<String, Double> exp = new LinkedHashMap<>();
            for (int j = 0; j < n; j++) {
                exp.put(syms[j], std == 0 ? 0 : (vals[j] - mean) / std);
            }
            exposures.put(f, exp);
        }
        return exposures;
    }

    /**
     * 因子协方差矩阵（简化：用历史因子收益序列计算）。
     *
     * @param factorReturns Map<因子, double[]>（每个因子一段历史收益）
     * @return 协方差矩阵（二维数组）
     */
    public static double[][] factorCovariance(Map<String, double[]> factorReturns) {
        List<String> names = new ArrayList<>(factorReturns.keySet());
        int k = names.size();
        double[][] cov = new double[k][k];
        for (int i = 0; i < k; i++) {
            for (int j = 0; j < k; j++) {
                cov[i][j] = covariance(factorReturns.get(names.get(i)), factorReturns.get(names.get(j)));
            }
        }
        return cov;
    }

    /**
     * 组合风险分解。
     *
     * @param weights    股权重 Map<symbol, weight>
     * @param exposures  因子暴露 Map<factor, Map<symbol, exposure>>
     * @param factorCov  因子协方差矩阵
     * @param specificVar 特异性方差 Map<symbol, var>
     * @return 风险报告
     */
    public static RiskReport riskDecomposition(Map<String, Double> weights,
                                               Map<String, Map<String, Double>> exposures,
                                               double[][] factorCov,
                                               Map<String, Double> specificVar) {
        List<String> factors = new ArrayList<>(exposures.keySet());
        int k = factors.size();
        // 组合因子暴露 = Σ w_i · X_ij
        double[] portExposure = new double[k];
        for (int j = 0; j < k; j++) {
            Map<String, Double> exp = exposures.get(factors.get(j));
            double sum = 0;
            for (Map.Entry<String, Double> w : weights.entrySet()) {
                sum += w.getValue() * exp.getOrDefault(w.getKey(), 0.0);
            }
            portExposure[j] = sum;
        }

        // 因子风险 = X'·Σ·X
        double[] sigmaX = matVec(factorCov, portExposure);
        double factorRisk = dot(portExposure, sigmaX);

        // 特异性风险 = Σ w_i² · σ²_εi
        double specificRisk = 0;
        for (Map.Entry<String, Double> w : weights.entrySet()) {
            double v = specificVar.getOrDefault(w.getKey(), 0.0);
            specificRisk += w.getValue() * w.getValue() * v;
        }

        double totalRisk = factorRisk + specificRisk;

        // 因子风险贡献
        Map<String, Double> factorContrib = new LinkedHashMap<>();
        for (int j = 0; j < k; j++) {
            factorContrib.put(factors.get(j), portExposure[j] * sigmaX[j]);
        }

        return new RiskReport(totalRisk, factorRisk, specificRisk, factorContrib, portExposure, factors);
    }

    // ---------- 统计工具 ----------

    private static double std(double[] v) {
        if (v.length < 2) return 0;
        double mean = Arrays.stream(v).average().orElse(0);
        double var = Arrays.stream(v).map(d -> (d - mean) * (d - mean)).sum() / (v.length - 1);
        return Math.sqrt(var);
    }

    private static double covariance(double[] a, double[] b) {
        if (a == null || b == null || a.length < 2 || a.length != b.length) return 0;
        double ma = Arrays.stream(a).average().orElse(0);
        double mb = Arrays.stream(b).average().orElse(0);
        double sum = 0;
        for (int i = 0; i < a.length; i++) sum += (a[i] - ma) * (b[i] - mb);
        return sum / (a.length - 1);
    }

    private static double[] matVec(double[][] m, double[] v) {
        int n = m.length;
        double[] r = new double[n];
        for (int i = 0; i < n; i++) {
            for (int j = 0; j < n; j++) r[i] += m[i][j] * v[j];
        }
        return r;
    }

    private static double dot(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += a[i] * b[i];
        return s;
    }

    // ---------- 报告 ----------

    public record RiskReport(double totalRisk, double factorRisk, double specificRisk,
                             Map<String, Double> factorContributions,
                             double[] portfolioExposure, List<String> factorNames) {
        public double factorRiskRatio() {
            return totalRisk == 0 ? 0 : factorRisk / totalRisk;
        }
        public double annualizedVol() {
            return Math.sqrt(totalRisk) * Math.sqrt(252);
        }
    }
}
