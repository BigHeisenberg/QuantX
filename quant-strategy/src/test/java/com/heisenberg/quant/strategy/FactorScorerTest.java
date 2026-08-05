package com.heisenberg.quant.strategy;

import com.heisenberg.quant.domain.model.FactorRow;
import com.heisenberg.quant.strategy.scorer.FactorScorer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * {@link FactorScorer} 因子打分器测试。
 *
 * <p>验证打分范围 [-1, 1]、多头排列得分偏高、超卖信号得分偏高。
 */
class FactorScorerTest {

    private static final double W_TREND = 0.25;
    private static final double W_MOMENTUM = 0.20;
    private static final double W_VOL = 0.15;
    private static final double W_VOLUME = 0.20;
    private static final double W_PATTERN = 0.10;
    private static final double W_FUND = 0.10;

    @Test
    @DisplayName("score() 取值范围在 [-1, 1]")
    void score_withinRangeMinus1To1() {
        FactorRow bullish = bullishRow();
        FactorRow bearish = bearishRow();
        FactorRow neutral = neutralRow();

        double s1 = score(bullish);
        double s2 = score(bearish);
        double s3 = score(neutral);

        assertThat(s1).isBetween(-1.0, 1.0);
        assertThat(s2).isBetween(-1.0, 1.0);
        assertThat(s3).isBetween(-1.0, 1.0);
    }

    @Test
    @DisplayName("score() 权重全为 0 时返回 0")
    void score_allZeroWeights_returnsZero() {
        double s = FactorScorer.score(bullishRow(), 0, 0, 0, 0, 0, 0);
        assertThat(s).isZero();
    }

    @Test
    @DisplayName("score() 因子全为 null 时返回 0")
    void score_allNullFactors_returnsZero() {
        FactorRow empty = FactorRow.builder()
                .symbol("X").tradeDate(java.time.LocalDate.now()).build();
        double s = score(empty);
        assertThat(s).isZero();
    }

    @Test
    @DisplayName("score() 多头排列得分 > 中性得分")
    void score_bullishAlignment_scoresHigherThanNeutral() {
        double bullish = score(bullishRow());
        double neutral = score(neutralRow());

        assertThat(bullish).isGreaterThan(neutral);
    }

    @Test
    @DisplayName("score() 多头排列得分偏为正")
    void score_bullishAlignment_positive() {
        // 强多头：MA 多头排列 + MACD 金叉 + EMA12>EMA50 + 站上 MA20
        double s = score(bullishRow());
        assertThat(s).isGreaterThan(0.0);
    }

    @Test
    @DisplayName("score() 空头排列得分为负")
    void score_bearishAlignment_negative() {
        double s = score(bearishRow());
        assertThat(s).isLessThan(0.0);
    }

    @Test
    @DisplayName("score() 超卖信号得分高于中性")
    void score_oversold_signalsHigherThanNeutral() {
        double oversold = score(oversoldRow());
        double neutral = score(neutralRow());

        assertThat(oversold).isGreaterThan(neutral);
    }

    @Test
    @DisplayName("score() 超卖信号（RSI<30、W%R<-80、触及下轨）驱动看多")
    void score_oversold_drivesBullishMomentum() {
        FactorRow r = oversoldRow();
        // 动量子项：RSI6=20(<30 → +1), ROC12=0(中性 0), CCI20=0(中性), W%R=-90(<-80 → +1)
        // 形态子项：触及下轨 → +1
        double s = score(r);
        // 整体受超卖看多驱动，应高于纯空头
        assertThat(s).isGreaterThan(score(bearishRow()));
    }

    // -------------------------------------------------------------------
    // 测试数据构造
    // -------------------------------------------------------------------

    /** 强多头排列：MA5>MA10>MA20>MA60，MACD 金叉且 diff>0，EMA12>EMA50，收盘站上 MA20。 */
    private FactorRow bullishRow() {
        return FactorRow.builder()
                .symbol("BULL").tradeDate(java.time.LocalDate.now())
                .close(bd(120))
                // 趋势：多头排列
                .ma5(bd(130)).ma10(bd(120)).ma20(bd(110)).ma60(bd(100)).ma120(bd(90)).ma250(bd(80))
                .macdDiff(bd(2)).macdDea(bd(1)).macdHist(bd(1))
                .ema12(bd(125)).ema50(bd(100))
                // 动量：中性偏多
                .rsi6(bd(55)).rsi12(bd(55)).rsi24(bd(55))
                .roc12(bd(0)).cci20(bd(0)).williamsR14(bd(-50))
                // 波动
                .bollUpper(bd(140)).bollMid(bd(110)).bollLower(bd(80)).bollBandwidth(bd(0.1))
                .atr14(bd(3)).kdjK(bd(50)).kdjD(bd(50)).kdjJ(bd(50))
                // 量价
                .volMa5(bd(1e6)).volMa20(bd(1e6)).volumeRatio(bd(1.0))
                .obv(bd(1e6)).mfi14(bd(50))
                .build();
    }

    /** 强空头排列：MA5<MA10<MA20，MACD 死叉且 diff<0，EMA12<EMA50。 */
    private FactorRow bearishRow() {
        return FactorRow.builder()
                .symbol("BEAR").tradeDate(java.time.LocalDate.now())
                .close(bd(80))
                // 趋势：空头排列
                .ma5(bd(80)).ma10(bd(90)).ma20(bd(100)).ma60(bd(110)).ma120(bd(120)).ma250(bd(130))
                .macdDiff(bd(-2)).macdDea(bd(-1)).macdHist(bd(-1))
                .ema12(bd(80)).ema50(bd(100))
                // 动量：超买看空
                .rsi6(bd(80)).rsi12(bd(80)).rsi24(bd(80))
                .roc12(bd(0)).cci20(bd(0)).williamsR14(bd(-10))
                // 波动
                .bollUpper(bd(140)).bollMid(bd(110)).bollLower(bd(80)).bollBandwidth(bd(0.1))
                .atr14(bd(3)).kdjK(bd(50)).kdjD(bd(50)).kdjJ(bd(50))
                // 量价
                .volMa5(bd(1e6)).volMa20(bd(1e6)).volumeRatio(bd(1.0))
                .obv(bd(1e6)).mfi14(bd(50))
                .build();
    }

    /** 超卖状态：RSI6<30、W%R<-80、收盘触及布林下轨。 */
    private FactorRow oversoldRow() {
        return FactorRow.builder()
                .symbol("OVERSOLD").tradeDate(java.time.LocalDate.now())
                .close(bd(80)) // 触及下轨
                // 趋势：中性（均线持平避免趋势项干扰）
                .ma5(bd(100)).ma10(bd(100)).ma20(bd(100)).ma60(bd(100)).ma120(bd(100)).ma250(bd(100))
                .macdDiff(bd(0)).macdDea(bd(0)).macdHist(bd(0))
                .ema12(bd(100)).ema50(bd(100))
                // 动量：超卖 → 看多
                .rsi6(bd(20)).rsi12(bd(20)).rsi24(bd(20))
                .roc12(bd(0)).cci20(bd(0)).williamsR14(bd(-90))
                // 波动：触及下轨
                .bollUpper(bd(140)).bollMid(bd(110)).bollLower(bd(80)).bollBandwidth(bd(0.1))
                .atr14(bd(3)).kdjK(bd(50)).kdjD(bd(50)).kdjJ(bd(50))
                // 量价
                .volMa5(bd(1e6)).volMa20(bd(1e6)).volumeRatio(bd(1.0))
                .obv(bd(1e6)).mfi14(bd(50))
                .build();
    }

    /** 完全中性：所有子项打分接近 0。 */
    private FactorRow neutralRow() {
        return FactorRow.builder()
                .symbol("NEUTRAL").tradeDate(java.time.LocalDate.now())
                .close(bd(100))
                // 趋势：均线持平（既不多头也不空头）
                .ma5(bd(100)).ma10(bd(100)).ma20(bd(100)).ma60(bd(100)).ma120(bd(100)).ma250(bd(100))
                .macdDiff(bd(0)).macdDea(bd(0)).macdHist(bd(0))
                .ema12(bd(100)).ema50(bd(100))
                // 动量：区间中点
                .rsi6(bd(50)).rsi12(bd(50)).rsi24(bd(50))
                .roc12(bd(0)).cci20(bd(0)).williamsR14(bd(-50))
                // 波动
                .bollUpper(bd(140)).bollMid(bd(110)).bollLower(bd(80)).bollBandwidth(bd(0.1))
                .atr14(bd(3)).kdjK(bd(50)).kdjD(bd(50)).kdjJ(bd(50))
                // 量价
                .volMa5(bd(1e6)).volMa20(bd(1e6)).volumeRatio(bd(1.0))
                .obv(bd(1e6)).mfi14(bd(50))
                .build();
    }

    private double score(FactorRow r) {
        return FactorScorer.score(r, W_TREND, W_MOMENTUM, W_VOL, W_VOLUME, W_PATTERN, W_FUND);
    }

    private BigDecimal bd(double v) {
        return BigDecimal.valueOf(v);
    }
}
