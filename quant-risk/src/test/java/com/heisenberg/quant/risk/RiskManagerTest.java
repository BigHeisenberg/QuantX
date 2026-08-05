package com.heisenberg.quant.risk;

import com.heisenberg.quant.domain.model.StrategyConfig;
import com.heisenberg.quant.portfolio.Account;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link RiskManager} 风控引擎测试。
 */
class RiskManagerTest {

    private RiskManager riskManager;
    private StrategyConfig config;

    @BeforeEach
    void setUp() {
        config = StrategyConfig.defaults();
        riskManager = new RiskManager(config);
    }

    @Test
    @DisplayName("固定止损：亏损达 -8% 触发强平")
    void shouldForceSell_stopLossTriggered() {
        Account.Position pos = Account.Position.builder()
                .symbol("600519").volume(100).avgCost(BigDecimal.valueOf(100)).build();

        // 价格跌到 91（亏损 -9%），超过 -8% 止损线
        boolean result = riskManager.shouldForceSell(pos, BigDecimal.valueOf(91), 5);

        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("固定止损：亏损未达 -8% 不触发")
    void shouldForceSell_stopLossNotTriggered() {
        Account.Position pos = Account.Position.builder()
                .symbol("600519").volume(100).avgCost(BigDecimal.valueOf(100)).build();

        // 价格跌到 95（亏损 -5%），未达 -8% 止损线
        boolean result = riskManager.shouldForceSell(pos, BigDecimal.valueOf(95), 5);

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("移动止盈：浮盈 > 20% 后回撤 10% 触发")
    void shouldForceSell_trailingStopTriggered() {
        Account.Position pos = Account.Position.builder()
                .symbol("600519").volume(100).avgCost(BigDecimal.valueOf(100)).build();

        // 先涨到 130（浮盈 30% > 20% 止盈线）
        riskManager.shouldForceSell(pos, BigDecimal.valueOf(130), 5);
        // 然后跌到 116（从高点回撤 14/130 = 10.77% > 10%）
        boolean result = riskManager.shouldForceSell(pos, BigDecimal.valueOf(116), 6);

        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("时间止损：持仓 >= 20 日触发")
    void shouldForceSell_timeStopTriggered() {
        Account.Position pos = Account.Position.builder()
                .symbol("600519").volume(100).avgCost(BigDecimal.valueOf(100)).build();

        // 持仓 20 日，价格未变
        boolean result = riskManager.shouldForceSell(pos, BigDecimal.valueOf(100), 20);

        assertThat(result).isTrue();
    }

    @Test
    @DisplayName("时间止损：持仓 < 20 日不触发")
    void shouldForceSell_timeStopNotTriggered() {
        Account.Position pos = Account.Position.builder()
                .symbol("600519").volume(100).avgCost(BigDecimal.valueOf(100)).build();

        boolean result = riskManager.shouldForceSell(pos, BigDecimal.valueOf(100), 19);

        assertThat(result).isFalse();
    }

    @Test
    @DisplayName("持仓为 null 不触发")
    void shouldForceSell_nullPosition_returnsFalse() {
        assertThat(riskManager.shouldForceSell(null, BigDecimal.valueOf(100), 5)).isFalse();
    }

    @Test
    @DisplayName("持仓量为 0 不触发")
    void shouldForceSell_zeroVolume_returnsFalse() {
        Account.Position pos = Account.Position.builder()
                .symbol("600519").volume(0).avgCost(BigDecimal.valueOf(100)).build();

        assertThat(riskManager.shouldForceSell(pos, BigDecimal.valueOf(90), 5)).isFalse();
    }

    @Test
    @DisplayName("maxBuyVolume 受单股上限约束")
    void maxBuyVolume_respectsSingleWeightLimit() {
        // 资金 100 万，单股上限 10%，股价 100 元 → 最多买 1000 股 → 整手 1000 股
        int vol = riskManager.maxBuyVolume("600519", BigDecimal.valueOf(100),
                BigDecimal.valueOf(1_000_000), BigDecimal.valueOf(1_000_000));

        assertThat(vol).isEqualTo(1000);
    }

    @Test
    @DisplayName("maxBuyVolume 受现金约束")
    void maxBuyVolume_respectsCashLimit() {
        // 现金只有 5000 元，股价 100 元 → 最多买 50 股
        int vol = riskManager.maxBuyVolume("600519", BigDecimal.valueOf(100),
                BigDecimal.valueOf(1_000_000), BigDecimal.valueOf(5000));

        assertThat(vol).isEqualTo(50);
    }

    @Test
    @DisplayName("maxBuyVolume 返回整数手（不做整手舍入，由调用方处理）")
    void maxBuyVolume_returnsInteger() {
        int vol = riskManager.maxBuyVolume("600519", BigDecimal.valueOf(99),
                BigDecimal.valueOf(1_000_000), BigDecimal.valueOf(1_000_000));

        // RiskManager 返回原始计算值（不做整手舍入），由 BacktestEngine 调用方处理
        assertThat(vol).isGreaterThan(0);
        // 验证计算逻辑：maxByWeight = 1,000,000 * 0.10 = 100,000; volByWeight = 100,000 / 99 ≈ 1010
        assertThat(vol).isEqualTo(1010);
    }

    @Test
    @DisplayName("reset() 清空最高价记录")
    void reset_clearsHighWaterMark() {
        Account.Position pos = Account.Position.builder()
                .symbol("600519").volume(100).avgCost(BigDecimal.valueOf(100)).build();
        // 先更新价格，写入 highWaterMark
        riskManager.shouldForceSell(pos, BigDecimal.valueOf(130), 5);
        // 重置
        riskManager.reset();

        // 重置后再次测试移动止盈不应触发（因为 hwm 已清空）
        boolean result = riskManager.shouldForceSell(pos, BigDecimal.valueOf(118), 6);
        assertThat(result).isFalse();
    }
}
