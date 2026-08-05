package com.heisenberg.quant.factor.engine;

import com.heisenberg.quant.domain.model.FactorRow;
import lombok.AllArgsConstructor;
import lombok.Data;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * 因子中性化：消除行业与市值暴露。
 *
 * 1. 行业中性：在每个行业内对因子去均值 + 标准化（z-score）。
 * 2. 市值中性：对因子值 ~ log(总市值) 做 OLS 回归，取残差。
 * 3. 行业 + 市值双中性：先行业去均值，再对残差做市值回归。
 */
public final class FactorNeutralizer {

    private FactorNeutralizer() {}

    public enum Mode { NONE, INDUSTRY, CAP, BOTH }

    /** 中性化所需的外部信息。*/
    @Data
    @AllArgsConstructor
    public static class Context {
        private final Map<String, String> industryMap;  // symbol -> 行业
        private final Map<String, BigDecimal> capMap;   // symbol -> 总市值（亿元）
    }

    /**
     * 对一批同交易日的因子行做中性化。
     *
     * @param rows    同一交易日的因子行（多只股票）
     * @param ctx     行业 + 市值信息
     * @param mode    中性化模式
     * @return        新列表（不修改原对象）
     */
    public static List<FactorRow> neutralize(List<FactorRow> rows, Context ctx, Mode mode) {
        if (mode == null || mode == Mode.NONE || rows == null || rows.size() < 5) return rows;
        List<FactorRow> result = new ArrayList<>(rows.size());
        for (FactorRow r : rows) {
            result.add(neutralizeOne(r, rows, ctx, mode));
        }
        return result;
    }

    private static FactorRow neutralizeOne(FactorRow row, List<FactorRow> peers, Context ctx, Mode mode) {
        String sym = row.getSymbol();
        String industry = ctx.industryMap != null ? ctx.industryMap.get(sym) : null;
        BigDecimal cap = ctx.capMap != null ? ctx.capMap.get(sym) : null;

        FactorRow clone = copy(row);
        for (java.lang.reflect.Field f : FactorRow.class.getDeclaredFields()) {
            f.setAccessible(true);
            String name = f.getName();
            if ("symbol".equals(name) || "tradeDate".equals(name) || "close".equals(name)) continue;
            if (!f.getType().equals(BigDecimal.class)) continue;

            try {
                BigDecimal bv = (BigDecimal) f.get(row);
                if (bv == null) continue;
                double neu = neutralizeValue(bv.doubleValue(), name, peers, industry, cap, ctx, mode);
                f.set(clone, BigDecimal.valueOf(neu).setScale(6, RoundingMode.HALF_UP));
            } catch (IllegalAccessException ignored) {
            }
        }
        return clone;
    }

    private static double neutralizeValue(double value, String factorName, List<FactorRow> peers,
                                         String industry, BigDecimal cap, Context ctx, Mode mode) {
        double neu = value;

        if (mode == Mode.INDUSTRY || mode == Mode.BOTH) {
            List<Double> sameIndustry = new ArrayList<>();
            for (FactorRow p : peers) {
                String pInd = ctx.industryMap != null ? ctx.industryMap.get(p.getSymbol()) : null;
                if (industry != null && industry.equals(pInd)) {
                    sameIndustry.add(factorValue(p, factorName));
                }
            }
            if (sameIndustry.size() >= 3) {
                double mean = sameIndustry.stream().mapToDouble(Double::doubleValue).average().orElse(0);
                double std = std(sameIndustry);
                neu = std == 0 ? 0 : (value - mean) / std;
            }
        }

        if (mode == Mode.CAP || mode == Mode.BOTH) {
            neu = regressOutCap(neu, factorName, peers, cap, ctx);
        }
        return neu;
    }

    /** 从因子中回归掉 log(市值)，取残差。*/
    private static double regressOutCap(double value, String factorName, List<FactorRow> peers,
                                        BigDecimal cap, Context ctx) {
        if (cap == null || cap.doubleValue() <= 0) return value;
        double[] x = new double[peers.size()];
        double[] y = new double[peers.size()];
        int n = 0;
        for (FactorRow p : peers) {
            BigDecimal c = ctx.capMap != null ? ctx.capMap.get(p.getSymbol()) : null;
            if (c == null || c.doubleValue() <= 0) continue;
            x[n] = Math.log(c.doubleValue());
            y[n] = factorValue(p, factorName);
            n++;
        }
        if (n <= 2) return value;
        double[] coeffs = ols(Arrays.copyOf(x, n), Arrays.copyOf(y, n));
        double predicted = coeffs[0] + coeffs[1] * Math.log(cap.doubleValue());
        return value - predicted;
    }

    private static double factorValue(FactorRow r, String name) {
        try {
            java.lang.reflect.Field f = FactorRow.class.getDeclaredField(name);
            f.setAccessible(true);
            BigDecimal v = (BigDecimal) f.get(r);
            return v == null ? 0 : v.doubleValue();
        } catch (Exception e) {
            return 0;
        }
    }

    private static double std(List<Double> v) {
        if (v.size() < 2) return 0;
        double mean = v.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double var = v.stream().mapToDouble(d -> (d - mean) * (d - mean)).sum() / (v.size() - 1);
        return Math.sqrt(var);
    }

    /** 简单 OLS：y = a + bx，返回 [a, b]。*/
    public static double[] ols(double[] x, double[] y) {
        int n = x.length;
        double sx = 0, sy = 0, sxy = 0, sxx = 0;
        for (int i = 0; i < n; i++) {
            sx += x[i]; sy += y[i];
            sxy += x[i] * y[i]; sxx += x[i] * x[i];
        }
        double denom = n * sxx - sx * sx;
        if (denom == 0) return new double[]{0, 0};
        double b = (n * sxy - sx * sy) / denom;
        double a = (sy - b * sx) / n;
        return new double[]{a, b};
    }

    private static FactorRow copy(FactorRow r) {
        try {
            FactorRow c = new FactorRow();
            for (java.lang.reflect.Field f : FactorRow.class.getDeclaredFields()) {
                f.setAccessible(true);
                f.set(c, f.get(r));
            }
            return c;
        } catch (IllegalAccessException e) {
            return r;
        }
    }
}
