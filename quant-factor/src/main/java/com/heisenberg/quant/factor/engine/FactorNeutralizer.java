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
     */
    public static List<FactorRow> neutralize(List<FactorRow> rows, Context ctx, Mode mode) {
        if (mode == null || mode == Mode.NONE || rows == null || rows.size() < 5) return rows;

        // BOTH 模式：先构建行业中性化后的 peers 因子表，供 cap 回归使用
        Map<String, Map<String, Double>> neutralPeerFactors = null;
        if (mode == Mode.BOTH) {
            neutralPeerFactors = buildNeutralPeerFactors(rows, ctx);
        }

        List<FactorRow> result = new ArrayList<>(rows.size());
        for (FactorRow r : rows) {
            result.add(neutralizeOne(r, rows, ctx, mode, neutralPeerFactors));
        }
        return result;
    }

    private static FactorRow neutralizeOne(FactorRow row, List<FactorRow> peers, Context ctx,
                                           Mode mode, Map<String, Map<String, Double>> neutralPeerFactors) {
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
                double neu = neutralizeValue(bv.doubleValue(), name, sym, peers, industry, cap, ctx, mode, neutralPeerFactors);
                f.set(clone, BigDecimal.valueOf(neu).setScale(6, RoundingMode.HALF_UP));
            } catch (IllegalAccessException ignored) {
            }
        }
        return clone;
    }

    private static double neutralizeValue(double value, String factorName, String symbol, List<FactorRow> peers,
                                         String industry, BigDecimal cap, Context ctx, Mode mode,
                                         Map<String, Map<String, Double>> neutralPeerFactors) {
        double neu = value;

        if (mode == Mode.INDUSTRY) {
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

        if (mode == Mode.BOTH) {
            // BOTH 模式：从预构建的行业中性化表中读取当前 symbol 的值（保证量纲一致）
            if (neutralPeerFactors != null && symbol != null) {
                Map<String, Double> neuMap = neutralPeerFactors.get(symbol);
                if (neuMap != null && neuMap.containsKey(factorName)) {
                    neu = neuMap.get(factorName);
                }
            }
        }

        if (mode == Mode.CAP || mode == Mode.BOTH) {
            neu = regressOutCap(neu, factorName, peers, cap, ctx, mode, neutralPeerFactors);
        }
        return neu;
    }

    /**
     * 从因子中回归掉 log(市值)，取残差。
     * @param value 当前因子值（BOTH 模式下已经是行业中性化后的值）
     */
    private static double regressOutCap(double value, String factorName, List<FactorRow> peers,
                                        BigDecimal cap, Context ctx, Mode mode,
                                        Map<String, Map<String, Double>> neutralPeerFactors) {
        if (cap == null || cap.doubleValue() <= 0) return value;
        double[] x = new double[peers.size()];
        double[] y = new double[peers.size()];
        int n = 0;
        for (FactorRow p : peers) {
            BigDecimal c = ctx.capMap != null ? ctx.capMap.get(p.getSymbol()) : null;
            if (c == null || c.doubleValue() <= 0) continue;
            x[n] = Math.log(c.doubleValue());
            // BOTH 模式：读行业中性化后的因子值；CAP 模式：读原始值
            y[n] = (mode == Mode.BOTH && neutralPeerFactors != null)
                    ? neutralPeerFactors.getOrDefault(p.getSymbol(), Map.of()).getOrDefault(factorName, factorValue(p, factorName))
                    : factorValue(p, factorName);
            n++;
        }
        if (n <= 2) return value;
        double[] coeffs = ols(Arrays.copyOf(x, n), Arrays.copyOf(y, n));
        double predicted = coeffs[0] + coeffs[1] * Math.log(cap.doubleValue());
        return value - predicted;
    }

    /**
     * 构建行业中性化后的 peers 因子表：Map<symbol, Map<factorName, neutralizedValue>>
     */
    private static Map<String, Map<String, Double>> buildNeutralPeerFactors(List<FactorRow> peers, Context ctx) {
        Map<String, Map<String, Double>> result = new LinkedHashMap<>();
        // 收集所有因子名
        List<String> factorNames = new ArrayList<>();
        for (java.lang.reflect.Field f : FactorRow.class.getDeclaredFields()) {
            if (f.getType().equals(BigDecimal.class)) {
                String name = f.getName();
                if (!"symbol".equals(name) && !"tradeDate".equals(name) && !"close".equals(name)) {
                    factorNames.add(name);
                }
            }
        }
        // 按行业分组求均值/标准差
        Map<String, List<FactorRow>> byIndustry = new LinkedHashMap<>();
        for (FactorRow p : peers) {
            String ind = ctx.industryMap != null ? ctx.industryMap.get(p.getSymbol()) : null;
            byIndustry.computeIfAbsent(ind == null ? "" : ind, k -> new ArrayList<>()).add(p);
        }
        // 对每个因子、每个行业计算 z-score
        for (Map.Entry<String, List<FactorRow>> entry : byIndustry.entrySet()) {
            List<FactorRow> group = entry.getValue();
            for (String factorName : factorNames) {
                List<Double> vals = new ArrayList<>();
                for (FactorRow p : group) {
                    vals.add(factorValue(p, factorName));
                }
                double mean = vals.stream().mapToDouble(Double::doubleValue).average().orElse(0);
                double std = std(vals);
                for (int i = 0; i < group.size(); i++) {
                    double neu = std == 0 ? 0 : (vals.get(i) - mean) / std;
                    result.computeIfAbsent(group.get(i).getSymbol(), k -> new HashMap<>()).put(factorName, neu);
                }
            }
        }
        return result;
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
