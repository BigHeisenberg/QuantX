package com.heisenberg.quant.strategy;

import com.heisenberg.quant.common.enums.SignalType;
import com.heisenberg.quant.domain.model.FactorRow;
import com.heisenberg.quant.domain.model.Signal;
import com.heisenberg.quant.strategy.signal.MultiFactorStrategy;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link MultiFactorStrategy} 多因子策略测试。
 *
 * <p>验证 generate() 信号生成、score > 0.6 → BUY / score < 0.2 → SELL 的阈值规则，
 * 以及 rank() 按分数降序排列。
 *
 * <p>注意：FactorScorer 是均值回归模型（超卖 → 看多），因此"多头"行需配合
 * 超卖动量（RSI 低、W%R 低）才能获得高分，与趋势项形成共振。
 */
class MultiFactorStrategyTest {

    private final MultiFactorStrategy strategy = MultiFactorStrategy.defaults();

    @Test
    @DisplayName("generate() 为每行因子生成对应信号")
    void generate_producesOneSignalPerRow() {
        List<FactorRow> rows = new ArrayList<>();
        rows.add(strongBullRow());
        rows.add(strongBearRow());
        rows.add(neutralRow());

        List<Signal> signals = strategy.generate(rows);

        assertThat(signals).hasSize(3);
        assertThat(signals).extracting(Signal::getSymbol)
                .containsExactly("BULL", "BEAR", "NEUTRAL");
    }

    @Test
    @DisplayName("generate() 输出信号保留 tradeDate 与 reason")
    void generate_preservesTradeDateAndReason() {
        FactorRow row = strongBullRow();
        List<Signal> signals = strategy.generate(List.of(row));

        Signal s = signals.get(0);
        assertThat(s.getTradeDate()).isEqualTo(row.getTradeDate());
        assertThat(s.getReason()).isNotBlank();
        assertThat(s.getScore()).isNotNull();
    }

    @Test
    @DisplayName("generate() 强多头 + 超卖共振得分 > 0.6 → BUY")
    void generate_highScore_producesBuy() {
        FactorRow row = strongBullRow();

        List<Signal> signals = strategy.generate(List.of(row));

        assertThat(signals.get(0).getSignalType()).isEqualTo(SignalType.BUY.getCode());
    }

    @Test
    @DisplayName("generate() 突破型多头（触及下轨）得分 > 0.6 → BUY")
    void generate_breakoutBull_producesBuy() {
        FactorRow row = breakoutBullRow();

        List<Signal> signals = strategy.generate(List.of(row));

        assertThat(signals.get(0).getSignalType()).isEqualTo(SignalType.BUY.getCode());
    }

    @Test
    @DisplayName("generate() 强空头 + 超买得分 < 0.2 → SELL")
    void generate_lowScore_producesSell() {
        FactorRow row = strongBearRow();

        List<Signal> signals = strategy.generate(List.of(row));

        assertThat(signals.get(0).getSignalType()).isEqualTo(SignalType.SELL.getCode());
    }

    @Test
    @DisplayName("generate() 中性得分在 [0.2, 0.6] → HOLD")
    void generate_midScore_producesHold() {
        FactorRow row = neutralRow();

        List<Signal> signals = strategy.generate(List.of(row));

        assertThat(signals.get(0).getSignalType()).isEqualTo(SignalType.HOLD.getCode());
    }

    @Test
    @DisplayName("rank() 按分数降序排列")
    void rank_sortsByScoreDescending() {
        List<FactorRow> rows = new ArrayList<>();
        rows.add(neutralRow());    // HOLD
        rows.add(strongBullRow()); // BUY（高分）
        rows.add(strongBearRow()); // SELL（低分）

        List<Signal> ranked = strategy.rank(rows);

        assertThat(ranked).extracting(Signal::getScore).isSortedAccordingTo(
                (a, b) -> b.compareTo(a));
    }

    @Test
    @DisplayName("rank() 过滤掉 HOLD 信号")
    void rank_filtersOutHoldSignals() {
        List<FactorRow> rows = new ArrayList<>();
        rows.add(strongBullRow());
        rows.add(neutralRow()); // HOLD
        rows.add(strongBearRow());

        List<Signal> ranked = strategy.rank(rows);

        assertThat(ranked).extracting(Signal::getSignalType)
                .doesNotContain(SignalType.HOLD.getCode());
    }

    @Test
    @DisplayName("rank() 空输入返回空列表")
    void rank_emptyInput_returnsEmpty() {
        List<Signal> ranked = strategy.rank(new ArrayList<>());
        assertThat(ranked).isEmpty();
    }

    @Test
    @DisplayName("generate() 分数保留 4 位小数")
    void generate_scoreScaledTo4Decimals() {
        List<Signal> signals = strategy.generate(List.of(strongBullRow()));
        BigDecimal score = signals.get(0).getScore();
        assertThat(score.scale()).isLessThanOrEqualTo(4);
    }

    // -------------------------------------------------------------------
    // 测试数据构造
    // -------------------------------------------------------------------

    /**
     * 强多头：趋势满分（MA 多头排列 + MACD 金叉 + EMA12>EMA50）+
     * 动量超卖共振（RSI<30、ROC<-5、CCI<-100、W%R<-80）+
     * 波动带宽压缩 + KDJ J<0 + 量比放大 + MFI<20。
     *
     * <p>预期各项：trend=1.0, momentum=1.0, vol=0.65, volume=0.75, pattern=0.25
     * → 加权分 ≈ 0.72 > 0.6 → BUY。
     */
    private FactorRow strongBullRow() {
        return FactorRow.builder()
                .symbol("BULL").tradeDate(LocalDate.now())
                .close(bd(112))
                // 趋势：满分
                .ma5(bd(130)).ma10(bd(120)).ma20(bd(110)).ma60(bd(100)).ma120(bd(90)).ma250(bd(80))
                .macdDiff(bd(3)).macdDea(bd(1)).macdHist(bd(2))
                .ema12(bd(125)).ema50(bd(100))
                // 动量：超卖共振 → 看多
                .rsi6(bd(25)).rsi12(bd(25)).rsi24(bd(25))
                .roc12(bd(-8)).cci20(bd(-150)).williamsR14(bd(-90))
                // 波动：带宽压缩 + KDJ J < 0
                .bollUpper(bd(140)).bollMid(bd(110)).bollLower(bd(80)).bollBandwidth(bd(0.03))
                .atr14(bd(3)).kdjK(bd(10)).kdjD(bd(20)).kdjJ(bd(-10))
                // 量价：放量 + MFI 超卖
                .volMa5(bd(1e6)).volMa20(bd(1e6)).volumeRatio(bd(2.0))
                .obv(bd(1e6)).mfi14(bd(15))
                .build();
    }

    /**
     * 突破型多头：在强多头基础上收盘触及布林下轨（pattern 额外 +1），
     * 进一步强化看多信号。预期加权分 ≈ 0.75 > 0.6 → BUY。
     */
    private FactorRow breakoutBullRow() {
        return FactorRow.builder()
                .symbol("BREAKOUT").tradeDate(LocalDate.now())
                .close(bd(80)) // 触及下轨
                .ma5(bd(130)).ma10(bd(120)).ma20(bd(110)).ma60(bd(100)).ma120(bd(90)).ma250(bd(80))
                .macdDiff(bd(3)).macdDea(bd(1)).macdHist(bd(2))
                .ema12(bd(125)).ema50(bd(100))
                .rsi6(bd(25)).rsi12(bd(25)).rsi24(bd(25))
                .roc12(bd(-8)).cci20(bd(-150)).williamsR14(bd(-90))
                .bollUpper(bd(140)).bollMid(bd(110)).bollLower(bd(80)).bollBandwidth(bd(0.03))
                .atr14(bd(3)).kdjK(bd(10)).kdjD(bd(20)).kdjJ(bd(-10))
                .volMa5(bd(1e6)).volMa20(bd(1e6)).volumeRatio(bd(2.0))
                .obv(bd(1e6)).mfi14(bd(15))
                .build();
    }

    /**
     * 强空头：趋势满分看空（MA 空头排列 + MACD 死叉 + EMA12<EMA50）+
     * 动量超买（RSI>70、ROC>5、CCI>100、W%R>-20）+
     * KDJ J>100 + MFI>80。
     *
     * <p>预期各项：trend=-1.0, momentum=-1.0, vol=-0.5, volume=-0.5, pattern=0
     * → 加权分 ≈ -0.63 < 0.2 → SELL。
     */
    private FactorRow strongBearRow() {
        return FactorRow.builder()
                .symbol("BEAR").tradeDate(LocalDate.now())
                .close(bd(80))
                // 趋势：满分看空
                .ma5(bd(80)).ma10(bd(90)).ma20(bd(100)).ma60(bd(110)).ma120(bd(120)).ma250(bd(130))
                .macdDiff(bd(-3)).macdDea(bd(-1)).macdHist(bd(-2))
                .ema12(bd(80)).ema50(bd(100))
                // 动量：超买 → 看空
                .rsi6(bd(80)).rsi12(bd(80)).rsi24(bd(80))
                .roc12(bd(8)).cci20(bd(150)).williamsR14(bd(-10))
                // 波动：KDJ J > 100
                .bollUpper(bd(140)).bollMid(bd(110)).bollLower(bd(70)).bollBandwidth(bd(0.1))
                .atr14(bd(3)).kdjK(bd(90)).kdjD(bd(80)).kdjJ(bd(110))
                // 量价：MFI 超买
                .volMa5(bd(1e6)).volMa20(bd(1e6)).volumeRatio(bd(0.8))
                .obv(bd(1e6)).mfi14(bd(90))
                .build();
    }

    /**
     * 中性：仅趋势看多（MA 多头排列 + MACD 金叉 + EMA12>EMA50），
     * 其余维度中性（RSI=50、W%R=-50、量比=1、MFI=50、KDJ J=50）。
     *
     * <p>预期：trend=1.0, 其余 ≈ 0 → 加权分 ≈ 0.25，落在 [0.2, 0.6] → HOLD。
     */
    private FactorRow neutralRow() {
        return FactorRow.builder()
                .symbol("NEUTRAL").tradeDate(LocalDate.now())
                .close(bd(104))
                // 趋势：看多
                .ma5(bd(105)).ma10(bd(104)).ma20(bd(103)).ma60(bd(100)).ma120(bd(99)).ma250(bd(98))
                .macdDiff(bd(1)).macdDea(bd(0.5)).macdHist(bd(0.5))
                .ema12(bd(104)).ema50(bd(100))
                // 动量：中性
                .rsi6(bd(50)).rsi12(bd(50)).rsi24(bd(50))
                .roc12(bd(0)).cci20(bd(0)).williamsR14(bd(-50))
                // 波动：中性
                .bollUpper(bd(140)).bollMid(bd(110)).bollLower(bd(80)).bollBandwidth(bd(0.1))
                .atr14(bd(3)).kdjK(bd(50)).kdjD(bd(50)).kdjJ(bd(50))
                // 量价：中性
                .volMa5(bd(1e6)).volMa20(bd(1e6)).volumeRatio(bd(1.0))
                .obv(bd(1e6)).mfi14(bd(50))
                .build();
    }

    private BigDecimal bd(double v) {
        return BigDecimal.valueOf(v);
    }
}
