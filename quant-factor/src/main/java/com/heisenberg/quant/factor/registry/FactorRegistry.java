package com.heisenberg.quant.factor.registry;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 因子注册表服务：管理因子动物园。
 *
 * 职责：
 *  - 因子注册 / 下线 / 状态流转
 *  - IC 滚动更新 + 衰减分析
 *  - 因子去重（高相关因子只保留 IC 更高的）
 *  - 因子推荐（按健康评分排序）
 */
@Service
public class FactorRegistry {

    private static final Logger log = LoggerFactory.getLogger(FactorRegistry.class);

    private final Map<String, FactorMetadata> registry = new java.util.concurrent.ConcurrentHashMap<>();

    public FactorRegistry() {
        registerDefaults();
    }

    /** 注册内置因子。*/
    private void registerDefaults() {
        register(FactorMetadata.builder()
                .name("rsi6").displayName("RSI(6)").category(FactorMetadata.Category.MOMENTUM)
                .description("6 日相对强弱指数").status(FactorMetadata.Status.ACTIVE).build());
        register(FactorMetadata.builder()
                .name("macdDiff").displayName("MACD DIF").category(FactorMetadata.Category.TREND)
                .description("MACD 快慢线差值").status(FactorMetadata.Status.ACTIVE).build());
        register(FactorMetadata.builder()
                .name("bollBandwidth").displayName("布林带宽").category(FactorMetadata.Category.VOLATILITY)
                .description("布林带宽度/中轨").status(FactorMetadata.Status.ACTIVE).build());
        register(FactorMetadata.builder()
                .name("volumeRatio").displayName("量比").category(FactorMetadata.Category.VOLUME)
                .description("当日量/20 日均量").status(FactorMetadata.Status.ACTIVE).build());
        register(FactorMetadata.builder()
                .name("ml_score").displayName("ML 合成因子").category(FactorMetadata.Category.ML)
                .description("XGBoost 因子合成").status(FactorMetadata.Status.EXPERIMENTAL).build());
    }

    public void register(FactorMetadata meta) {
        registry.put(meta.getName(), meta);
        log.info("[registry] 注册因子 {} ({})", meta.getName(), meta.getCategory());
    }

    public void deprecate(String name) {
        FactorMetadata m = registry.get(name);
        if (m != null) m.setStatus(FactorMetadata.Status.DEPRECATED);
    }

    public Optional<FactorMetadata> get(String name) {
        return Optional.ofNullable(registry.get(name));
    }

    public List<FactorMetadata> listAll() {
        return List.copyOf(registry.values());
    }

    public List<FactorMetadata> listActive() {
        return registry.values().stream()
                .filter(m -> m.getStatus() == FactorMetadata.Status.ACTIVE)
                .collect(Collectors.toList());
    }

    /**
     * 更新因子 IC 统计。
     */
    public void updateIcStats(String name, double icMean, double ir, double tStat, int sampleDays) {
        FactorMetadata m = registry.get(name);
        if (m == null) return;
        m.setLastIcMean(icMean);
        m.setLastIr(ir);
        m.setLastTStat(tStat);
        m.setIcSampleDays(sampleDays);
        m.setLastEvaluatedDate(LocalDate.now().toString());
        m.setEvaluationCount(m.getEvaluationCount() + 1);
    }

    /**
     * IC 衰减分析：用近期 IC 序列拟合指数衰减。
     *
     * @param name       因子名
     * @param icSeries   近期 IC 序列（按时间升序）
     */
    public void analyzeDecay(String name, List<Double> icSeries) {
        FactorMetadata m = registry.get(name);
        if (m == null || icSeries == null || icSeries.size() < 10) return;
        // 对 |IC| 做对数线性回归：log(|IC|) = a + b·t
        int n = icSeries.size();
        double[] t = new double[n];
        double[] logIc = new double[n];
        for (int i = 0; i < n; i++) {
            t[i] = i;
            logIc[i] = Math.log(Math.abs(icSeries.get(i)) + 1e-6);
        }
        double[] coeffs = ols(t, logIc);
        double slope = coeffs[1];
        m.setIcDecaySlope(slope);
        m.setIcHalfLife(slope < 0 ? -Math.log(2) / slope : Double.POSITIVE_INFINITY);
    }

    /**
     * 因子去重：高相关因子组内只保留 IC 最高的。
     *
     * @param correlationMap Map<因子 A, Map<因子 B, 相关系数>>
     * @return 应保留的因子列表
     */
    public List<String> deduplicate(Map<String, Map<String, Double>> correlationMap, double threshold) {
        Set<String> keep = new LinkedHashSet<>(registry.keySet());
        Set<String> removed = new LinkedHashSet<>();
        for (String a : registry.keySet()) {
            for (String b : registry.keySet()) {
                if (a.equals(b) || removed.contains(a) || removed.contains(b)) continue;
                double corr = correlationMap.getOrDefault(a, Map.of()).getOrDefault(b, 0.0);
                if (Math.abs(corr) > threshold) {
                    FactorMetadata ma = registry.get(a), mb = registry.get(b);
                    if (ma.getLastIr() >= mb.getLastIr()) removed.add(b);
                    else removed.add(a);
                }
            }
        }
        keep.removeAll(removed);
        log.info("[registry] 去重：移除 {}，保留 {}", removed, keep);
        return new ArrayList<>(keep);
    }

    /**
     * 推荐因子（按健康评分降序）。
     */
    public List<FactorMetadata> recommend(int topN) {
        return registry.values().stream()
                .filter(FactorMetadata::isUsable)
                .sorted(Comparator.comparingInt(FactorMetadata::healthScore).reversed())
                .limit(topN)
                .collect(Collectors.toList());
    }

    /** 简单 OLS：y = a + bx。*/
    private double[] ols(double[] x, double[] y) {
        int n = x.length;
        double sx = 0, sy = 0, sxy = 0, sxx = 0;
        for (int i = 0; i < n; i++) {
            sx += x[i]; sy += y[i]; sxy += x[i] * y[i]; sxx += x[i] * x[i];
        }
        double denom = n * sxx - sx * sx;
        if (denom == 0) return new double[]{0, 0};
        double b = (n * sxy - sx * sy) / denom;
        double a = (sy - b * sx) / n;
        return new double[]{a, b};
    }
}
