package com.heisenberg.quant.risk.realtime;

import lombok.Builder;
import lombok.Data;

/**
 * 实时风控配置。
 */
@Data
@Builder
public class RiskConfig {
    private double maxDrawdown;       // 最大回撤熔断（0.05 = 5%）
    private double maxDailyLoss;      // 单日亏损熔断
    private double maxPriceJump;      // 价格跳空阈值
    private double maxVolumeSpike;    // 成交量放大倍数
    private double maxSingleWeight;   // 单股上限
    private double maxIndustryWeight; // 行业上限
    private int haltMinutes;          // 熔断暂停分钟

    public static RiskConfig defaults() {
        return RiskConfig.builder()
                .maxDrawdown(0.05)
                .maxDailyLoss(0.03)
                .maxPriceJump(0.10)
                .maxVolumeSpike(5.0)
                .maxSingleWeight(0.10)
                .maxIndustryWeight(0.30)
                .haltMinutes(30)
                .build();
    }
}
