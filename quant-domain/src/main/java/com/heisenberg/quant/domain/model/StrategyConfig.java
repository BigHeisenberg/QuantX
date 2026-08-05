package com.heisenberg.quant.domain.model;

import com.heisenberg.quant.common.constant.QuantConst;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 回测 / 策略配置。可序列化到 JSON 存 t_backtest.config_json。
 */
@Data
@Builder
public class StrategyConfig {
    private String universe;            // hs300 / zz500 / zz1000
    private int rebalance;              // 调仓周期（交易日）
    private int maxPositions;
    private double maxSingleWeight;
    private double stopLoss;
    private double takeProfit;
    private double trailingDrawdown;
    private int timeStop;
    private double commissionRate;
    private double stampTaxRate;
    private double slippageRate;
    private BigDecimal initialCapital;

    // 策略阈值（可覆盖 QuantConst 默认值）
    private double buyThreshold;
    private double sellThreshold;

    // 因子权重
    private double wTrend;
    private double wMomentum;
    private double wVolatility;
    private double wVolume;
    private double wPattern;
    private double wFundamental;

    public static StrategyConfig defaults() {
        return StrategyConfig.builder()
                .universe("hs300")
                .rebalance(5)
                .maxPositions(QuantConst.DEFAULT_MAX_POSITIONS)
                .maxSingleWeight(QuantConst.DEFAULT_MAX_SINGLE_WEIGHT)
                .stopLoss(QuantConst.DEFAULT_STOP_LOSS)
                .takeProfit(QuantConst.DEFAULT_TAKE_PROFIT)
                .trailingDrawdown(QuantConst.DEFAULT_TRAILING_DRAWDOWN)
                .timeStop(QuantConst.DEFAULT_TIME_STOP)
                .commissionRate(QuantConst.DEFAULT_COMMISSION_RATE)
                .stampTaxRate(QuantConst.DEFAULT_STAMP_TAX_RATE)
                .slippageRate(QuantConst.DEFAULT_SLIPPAGE_RATE)
                .initialCapital(BigDecimal.valueOf(1_000_000))
                .buyThreshold(QuantConst.BUY_THRESHOLD)
                .sellThreshold(QuantConst.SELL_THRESHOLD)
                .wTrend(QuantConst.W_TREND)
                .wMomentum(QuantConst.W_MOMENTUM)
                .wVolatility(QuantConst.W_VOLATILITY)
                .wVolume(QuantConst.W_VOLUME)
                .wPattern(QuantConst.W_PATTERN)
                .wFundamental(QuantConst.W_FUNDAMENTAL)
                .build();
    }
}
