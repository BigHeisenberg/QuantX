package com.heisenberg.quant.report;

import org.apache.commons.math3.stat.correlation.PearsonsCorrelation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * IC / IR 因子分析。
 *
 * IC（Information Coefficient）：某因子值与未来 N 日收益的 Spearman 秩相关。
 *   IC > 0.05 → 因子有较好预测力
 *   IC 均值 / IC 标准差 = IR（Information Ratio），IR > 0.5 为优秀
 *   t 统计量 = IC 均值 / (IC 标准差 / √T)，|t| > 2 → 显著
 *
 * 本实现采用横截面 Spearman：每个交易日计算当日因子值与未来收益的秩相关，
 * 再跨时间求均值 / 标准差。
 */
public final class FactorAnalysis {

    private FactorAnalysis() {}

    /**
     * 单因子 IC 序列。
     * @param factorDateFactor Map<tradeDate, Map<symbol, factorValue>>
     * @param forwardReturns   Map<tradeDate, Map<symbol, forwardReturn>>（同一日期的未来收益）
     * @return 每日 IC 列表
     */
    public static List<Double> icSeries(Map<String, Map<String, BigDecimal>> factorDateFactor,
                                        Map<String, Map<String, BigDecimal>> forwardReturns) {
        List<Double> ics = new ArrayList<>();
        for (String date : factorDateFactor.keySet()) {
            Map<String, BigDecimal> factors = factorDateFactor.get(date);
            Map<String, BigDecimal> returns = forwardReturns.get(date);
            if (factors == null || returns == null) continue;
            // 取交集
            List<String> symbols = new ArrayList<>(factors.keySet());
            symbols.retainAll(returns.keySet());
            if (symbols.size() < 5) continue;

            double[] f = new double[symbols.size()];
            double[] r = new double[symbols.size()];
            for (int i = 0; i < symbols.size(); i++) {
                f[i] = factors.get(symbols.get(i)).doubleValue();
                r[i] = returns.get(symbols.get(i)).doubleValue();
            }
            ics.add(spearman(f, r));
        }
        return ics;
    }

    /**
     * 汇总统计。
     */
    public static IcReport summarize(List<Double> icSeries) {
        if (icSeries == null || icSeries.isEmpty()) {
            return new IcReport(0, 0, 0, 0, 0);
        }
        double mean = icSeries.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double var = icSeries.stream().mapToDouble(d -> (d - mean) * (d - mean)).average().orElse(0);
        double std = Math.sqrt(var);
        double ir = std == 0 ? 0 : mean / std;
        double t = (std == 0 || icSeries.isEmpty()) ? 0 : mean / (std / Math.sqrt(icSeries.size()));
        long positive = icSeries.stream().filter(d -> d > 0).count();
        double positiveRate = (double) positive / icSeries.size();
        return new IcReport(mean, std, ir, t, positiveRate);
    }

    /** Spearman 秩相关：对两个序列分别排序得秩，再求 Pearson 相关。*/
    public static double spearman(double[] x, double[] y) {
        if (x.length < 3) return 0;
        double[] rx = ranks(x);
        double[] ry = ranks(y);
        return new PearsonsCorrelation().correlation(rx, ry);
    }

    /** 平均秩（处理并列）。*/
    private static double[] ranks(double[] v) {
        int n = v.length;
        Integer[] idx = new Integer[n];
        for (int i = 0; i < n; i++) idx[i] = i;
        Arrays.sort(idx, (a, b) -> Double.compare(v[a], v[b]));
        double[] r = new double[n];
        int i = 0;
        while (i < n) {
            int j = i;
            while (j < n - 1 && Double.compare(v[idx[j]], v[idx[j + 1]]) == 0) j++;
            double avg = (i + j) / 2.0 + 1;
            for (int k = i; k <= j; k++) r[idx[k]] = avg;
            i = j + 1;
        }
        return r;
    }

    public record IcReport(double icMean, double icStd, double ir, double tStat, double positiveRate) {
        public String grade() {
            if (ir > 0.5 && Math.abs(tStat) > 2) return "A";
            if (ir > 0.3) return "B";
            if (ir > 0.1) return "C";
            return "D";
        }
    }
}
