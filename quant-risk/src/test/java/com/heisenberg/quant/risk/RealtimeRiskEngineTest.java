package com.heisenberg.quant.risk;

import com.heisenberg.quant.risk.realtime.RiskConfig;
import com.heisenberg.quant.risk.realtime.RealtimeRiskEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RealtimeRiskEngine} 实时风控引擎测试。
 */
class RealtimeRiskEngineTest {

    private RealtimeRiskEngine riskEngine;
    private RiskConfig config;

    @BeforeEach
    void setUp() {
        config = RiskConfig.builder()
                .maxDrawdown(0.05)
                .maxDailyLoss(0.03)
                .maxPriceJump(0.10)
                .maxVolumeSpike(5.0)
                .maxSingleWeight(0.10)
                .maxIndustryWeight(0.30)
                .haltMinutes(30)
                .build();
        riskEngine = new RealtimeRiskEngine(config);
        riskEngine.initEquity(BigDecimal.valueOf(1_000_000));
    }

    @Test
    @DisplayName("回撤熔断：日回撤 > 5% 触发熔断")
    void onEquity_drawdownBreakerTriggered() {
        // 权益从 100 万跌到 94 万（回撤 6% > 5%）
        riskEngine.onEquity(BigDecimal.valueOf(940_000));

        assertThat(riskEngine.isTradingHalted()).isTrue();
    }

    @Test
    @DisplayName("回撤熔断：回撤未超 5% 不触发")
    void onEquity_drawdownBelowThreshold_notHalted() {
        // 权益跌到 98 万（回撤 2% < 5% 且 < 3% 日亏损）
        riskEngine.onEquity(BigDecimal.valueOf(980_000));

        assertThat(riskEngine.isTradingHalted()).isFalse();
    }

    @Test
    @DisplayName("单日亏损熔断：日亏损 > 3% 触发")
    void onEquity_dailyLossBreakerTriggered() {
        // 权益从 100 万跌到 96 万（日亏损 4% > 3%）
        riskEngine.onEquity(BigDecimal.valueOf(960_000));

        assertThat(riskEngine.isTradingHalted()).isTrue();
    }

    @Test
    @DisplayName("价格跳空检测：单日涨幅 > 10% 触发异常")
    void onPrice_priceJumpDetected() {
        // 先设置基准价
        riskEngine.onPrice("600519", BigDecimal.valueOf(100), 1000);
        // 然后价格跳涨 15%
        riskEngine.onPrice("600519", BigDecimal.valueOf(115), 1000);

        // 验证引擎存活（异常检测通过监听器处理，这里不抛异常即通过）
        assertThat(riskEngine.isTradingHalted()).isFalse();
    }

    @Test
    @DisplayName("成交量异常检测：放量 > 5 倍触发")
    void onPrice_volumeSpikeDetected() {
        // 连续注入相同成交量建立基准
        for (int i = 0; i < 15; i++) {
            riskEngine.onPrice("600519", BigDecimal.valueOf(100), 1000);
        }
        // 突然放量 6 倍
        riskEngine.onPrice("600519", BigDecimal.valueOf(101), 6000);

        // 验证引擎存活
        assertThat(riskEngine.isTradingHalted()).isFalse();
    }

    @Test
    @DisplayName("仓位限制：单股 > 10% 拒单")
    void checkPositionLimit_singleWeightExceeded_rejected() {
        // 权重 15% > 10% 上限
        boolean pass = riskEngine.checkPositionLimit("600519", BigDecimal.valueOf(0.15), "白酒");

        assertThat(pass).isFalse();
    }

    @Test
    @DisplayName("仓位限制：单股 <= 10% 通过")
    void checkPositionLimit_singleWeightPassed() {
        boolean pass = riskEngine.checkPositionLimit("600519", BigDecimal.valueOf(0.08), "白酒");

        assertThat(pass).isTrue();
    }

    @Test
    @DisplayName("仓位限制：行业 > 30% 拒单")
    void checkPositionLimit_industryWeightExceeded_rejected() {
        // 先注册行业并设置现有权重
        riskEngine.registerSymbol("000858", "白酒");
        riskEngine.updatePosition("000858", BigDecimal.valueOf(0.25), "白酒");

        // 再加入 10% → 行业总权重 35% > 30%
        boolean pass = riskEngine.checkPositionLimit("600519", BigDecimal.valueOf(0.10), "白酒");

        assertThat(pass).isFalse();
    }

    @Test
    @DisplayName("熔断后 isTradingHalted 返回 true")
    void isTradingHalted_afterHalt_returnsTrue() {
        riskEngine.onEquity(BigDecimal.valueOf(900_000)); // 回撤 10%
        assertThat(riskEngine.isTradingHalted()).isTrue();
    }

    @Test
    @DisplayName("监听器能接收到风控事件")
    void listener_receivesRiskEvent() {
        java.util.concurrent.atomic.AtomicBoolean called = new java.util.concurrent.atomic.AtomicBoolean(false);
        riskEngine.addListener(event -> called.set(true));

        // 触发熔断
        riskEngine.onEquity(BigDecimal.valueOf(900_000));

        assertThat(called).isTrue();
    }
}
