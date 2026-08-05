package com.heisenberg.quant.factor;

import com.heisenberg.quant.factor.registry.FactorMetadata;
import com.heisenberg.quant.factor.registry.FactorMetadata.Category;
import com.heisenberg.quant.factor.registry.FactorMetadata.Status;
import com.heisenberg.quant.factor.registry.FactorRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * {@link FactorRegistry} 因子注册表测试。
 *
 * <p>覆盖注册 / 查询 / 列出、IC 统计更新、因子去重、推荐排序与健康评分。
 */
class FactorRegistryTest {

    private FactorRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new FactorRegistry();
    }

    @Test
    @DisplayName("构造器注册 5 个内置因子")
    void constructor_registersFiveDefaults() {
        List<FactorMetadata> all = registry.listAll();
        assertThat(all).hasSize(5);
        assertThat(all).extracting(FactorMetadata::getName)
                .containsExactlyInAnyOrder("rsi6", "macdDiff", "bollBandwidth", "volumeRatio", "ml_score");
    }

    @Test
    @DisplayName("注册新因子后可查询")
    void register_thenGet_returnsMetadata() {
        registry.register(FactorMetadata.builder()
                .name("myRoc").displayName("ROC(12)").category(Category.MOMENTUM)
                .description("12 日变动率").status(Status.ACTIVE).build());

        Optional<FactorMetadata> got = registry.get("myRoc");

        assertThat(got).isPresent();
        assertThat(got.get().getDisplayName()).isEqualTo("ROC(12)");
        assertThat(got.get().getCategory()).isEqualTo(Category.MOMENTUM);
    }

    @Test
    @DisplayName("重复注册同名因子会覆盖（去重语义）")
    void register_duplicateName_overrides() {
        registry.register(FactorMetadata.builder()
                .name("rsi6").displayName("RSI(6) v2").category(Category.MOMENTUM)
                .description("updated").status(Status.ACTIVE).build());

        FactorMetadata got = registry.get("rsi6").orElseThrow();
        assertThat(got.getDisplayName()).isEqualTo("RSI(6) v2");
        // 总数不变
        assertThat(registry.listAll()).hasSize(5);
    }

    @Test
    @DisplayName("listActive() 仅返回 ACTIVE 状态的因子")
    void listActive_returnsOnlyActive() {
        List<FactorMetadata> active = registry.listActive();

        assertThat(active).extracting(FactorMetadata::getName)
                .containsExactlyInAnyOrder("rsi6", "macdDiff", "bollBandwidth", "volumeRatio");
        assertThat(active).extracting(FactorMetadata::getStatus).doesNotContain(Status.EXPERIMENTAL);
    }

    @Test
    @DisplayName("deprecate() 将因子状态改为 DEPRECATED")
    void deprecate_changesStatusToDeprecated() {
        registry.deprecate("rsi6");

        FactorMetadata got = registry.get("rsi6").orElseThrow();
        assertThat(got.getStatus()).isEqualTo(Status.DEPRECATED);
        assertThat(registry.listAll()).hasSize(5); // 不删除，仅改状态
    }

    @Test
    @DisplayName("updateIcStats() 更新 IC 统计并累加评估次数")
    void updateIcStats_updatesFields() {
        registry.updateIcStats("rsi6", 0.05, 0.45, 2.5, 120);

        FactorMetadata m = registry.get("rsi6").orElseThrow();
        assertThat(m.getLastIcMean()).isCloseTo(0.05, within(0.0001));
        assertThat(m.getLastIr()).isCloseTo(0.45, within(0.0001));
        assertThat(m.getLastTStat()).isCloseTo(2.5, within(0.0001));
        assertThat(m.getIcSampleDays()).isEqualTo(120);
        assertThat(m.getEvaluationCount()).isEqualTo(1);
        assertThat(m.getLastEvaluatedDate()).isNotNull();

        // 再次更新，评估次数累加
        registry.updateIcStats("rsi6", 0.06, 0.50, 3.0, 240);
        assertThat(m.getEvaluationCount()).isEqualTo(2);
    }

    @Test
    @DisplayName("updateIcStats() 对不存在的因子静默忽略")
    void updateIcStats_unknownFactor_doesNothing() {
        registry.updateIcStats("notExist", 0.1, 0.1, 0.1, 10);
        assertThat(registry.get("notExist")).isEmpty();
    }

    @Test
    @DisplayName("analyzeDecay() 计算 IC 衰减斜率与半衰期")
    void analyzeDecay_computesSlopeAndHalfLife() {
        // 构造一个 |IC| 指数衰减的序列：IC_t = 0.1 * 0.9^t
        int n = 30;
        List<Double> series = new java.util.ArrayList<>();
        for (int t = 0; t < n; t++) {
            series.add(0.1 * Math.pow(0.9, t));
        }

        registry.analyzeDecay("rsi6", series);

        FactorMetadata m = registry.get("rsi6").orElseThrow();
        // 衰减斜率为负
        assertThat(m.getIcDecaySlope()).isNegative();
        // 半衰期为正有限值
        assertThat(m.getIcHalfLife()).isPositive().isFinite();
    }

    @Test
    @DisplayName("analyzeDecay() 序列过短（< 10）静默忽略")
    void analyzeDecay_tooShortSeries_doesNothing() {
        registry.analyzeDecay("rsi6", List.of(0.1, 0.2, 0.3));

        FactorMetadata m = registry.get("rsi6").orElseThrow();
        assertThat(m.getIcDecaySlope()).isZero();
        assertThat(m.getIcHalfLife()).isZero();
    }

    @Test
    @DisplayName("deduplicate() 高相关组内只保留 IR 更高的因子")
    void deduplicate_keepsHigherIrInCorrelatedPair() {
        // 给两个因子设置不同的 IR
        registry.updateIcStats("rsi6", 0.05, 0.8, 3.0, 100);
        registry.updateIcStats("macdDiff", 0.04, 0.3, 2.0, 100);

        Map<String, Map<String, Double>> corr = new HashMap<>();
        corr.computeIfAbsent("rsi6", k -> new HashMap<>()).put("macdDiff", 0.9); // 高相关
        corr.computeIfAbsent("macdDiff", k -> new HashMap<>()).put("rsi6", 0.9);

        List<String> keep = registry.deduplicate(corr, 0.7);

        // rsi6 IR 更高，应保留 rsi6，移除 macdDiff
        assertThat(keep).contains("rsi6");
        assertThat(keep).doesNotContain("macdDiff");
        // 其余低相关因子保留
        assertThat(keep).contains("bollBandwidth", "volumeRatio", "ml_score");
    }

    @Test
    @DisplayName("deduplicate() 相关系数未超阈值时全部保留")
    void deduplicate_belowThreshold_keepsAll() {
        registry.updateIcStats("rsi6", 0.05, 0.8, 3.0, 100);
        registry.updateIcStats("macdDiff", 0.04, 0.3, 2.0, 100);

        Map<String, Map<String, Double>> corr = new HashMap<>();
        corr.computeIfAbsent("rsi6", k -> new HashMap<>()).put("macdDiff", 0.5); // 未超 0.7

        List<String> keep = registry.deduplicate(corr, 0.7);

        assertThat(keep).containsExactlyInAnyOrder("rsi6", "macdDiff", "bollBandwidth", "volumeRatio", "ml_score");
    }

    @Test
    @DisplayName("recommend() 按健康评分降序返回可用因子")
    void recommend_sortedByHealthScoreDesc() {
        // rsi6：高 IC / 高 IR / 高 tStat / 低相关 / 长半衰期 → 满分 100
        registry.updateIcStats("rsi6", 0.05, 0.5, 3.0, 200);
        FactorMetadata rsi6 = registry.get("rsi6").orElseThrow();
        rsi6.setMaxCorrelation(0.2);
        rsi6.setIcHalfLife(20);

        // macdDiff：中等表现 → 中等评分（半衰期短，拿不到 +10）
        registry.updateIcStats("macdDiff", 0.04, 0.4, 2.5, 100);
        FactorMetadata macd = registry.get("macdDiff").orElseThrow();
        macd.setMaxCorrelation(0.3);
        macd.setIcHalfLife(5);

        List<FactorMetadata> rec = registry.recommend(5);

        // 仅 ACTIVE 且 healthScore >= 60 的因子被推荐
        assertThat(rec).extracting(FactorMetadata::getName).doesNotContain("ml_score");
        // 降序排列
        assertThat(rec).isSortedAccordingTo(
                (a, b) -> Integer.compare(b.healthScore(), a.healthScore()));
        // rsi6 评分最高，排在首位
        assertThat(rec.get(0).getName()).isEqualTo("rsi6");
    }

    @Test
    @DisplayName("healthScore() 按五维加权计算（满分 100）")
    void healthScore_computesWeightedSum() {
        FactorMetadata m = FactorMetadata.builder()
                .name("t").displayName("t").category(Category.TREND)
                .description("t").status(Status.ACTIVE).build();

        // 全维度达标：|IC|>0.03(+25) IR>0.3(+25) |t|>2(+25) maxCor<0.5(+15) halfLife>10(+10) = 100
        m.setLastIcMean(0.05);
        m.setLastIr(0.5);
        m.setLastTStat(3.0);
        m.setMaxCorrelation(0.2);
        m.setIcHalfLife(20);

        assertThat(m.healthScore()).isEqualTo(100);
    }

    @Test
    @DisplayName("healthScore() 部分达标时按项累加")
    void healthScore_partialCredit() {
        FactorMetadata m = FactorMetadata.builder()
                .name("t").displayName("t").category(Category.TREND)
                .description("t").status(Status.ACTIVE).build();

        // 仅 |IC|>0.03(+25) 和 maxCor<0.5(+15) 达标 = 40
        m.setLastIcMean(0.05);
        m.setLastIr(0.1);
        m.setLastTStat(1.0);
        m.setMaxCorrelation(0.2);
        m.setIcHalfLife(5);

        assertThat(m.healthScore()).isEqualTo(40);
    }

    @Test
    @DisplayName("isUsable() 要求 ACTIVE 且健康评分 >= 60")
    void isUsable_requiresActiveAndHealthy() {
        FactorMetadata m = FactorMetadata.builder()
                .name("t").displayName("t").category(Category.TREND)
                .description("t").status(Status.ACTIVE).build();
        m.setLastIcMean(0.05);
        m.setLastIr(0.5);
        m.setLastTStat(3.0);
        m.setMaxCorrelation(0.2);
        m.setIcHalfLife(20);

        assertThat(m.isUsable()).isTrue();

        // 状态改为 DEPRECATED → 不可用
        m.setStatus(Status.DEPRECATED);
        assertThat(m.isUsable()).isFalse();
    }

    @Test
    @DisplayName("isUsable() 健康评分 < 60 时不可用")
    void isUsable_lowHealth_notUsable() {
        FactorMetadata m = FactorMetadata.builder()
                .name("t").displayName("t").category(Category.TREND)
                .description("t").status(Status.ACTIVE).build();
        m.setLastIcMean(0.01); // 仅 maxCor 达标 = 15 分

        assertThat(m.healthScore()).isLessThan(60);
        assertThat(m.isUsable()).isFalse();
    }
}
