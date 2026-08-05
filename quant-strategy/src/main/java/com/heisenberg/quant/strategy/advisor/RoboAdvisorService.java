package com.heisenberg.quant.strategy.advisor;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * 智能投顾服务。
 *
 * 核心能力：
 *  1. 资产配置（根据风险等级推荐股债比例）
 *  2. 自动再平衡（偏离目标权重时触发调仓）
 *  3. 定投计划（定期定额投资）
 */
@Service
public class RoboAdvisorService {

    /** 资产配置模板：风险等级 -> 资产类别权重。*/
    private static final Map<InvestorProfile.RiskLevel, Map<String, Double>> ALLOCATION_TEMPLATES = Map.of(
            InvestorProfile.RiskLevel.CONSERVATIVE, Map.of("stock", 0.20, "bond", 0.60, "money_fund", 0.20),
            InvestorProfile.RiskLevel.MODERATELY_CONSERVATIVE, Map.of("stock", 0.40, "bond", 0.45, "money_fund", 0.15),
            InvestorProfile.RiskLevel.BALANCED, Map.of("stock", 0.60, "bond", 0.30, "money_fund", 0.10),
            InvestorProfile.RiskLevel.MODERATELY_AGGRESSIVE, Map.of("stock", 0.75, "bond", 0.20, "money_fund", 0.05),
            InvestorProfile.RiskLevel.AGGRESSIVE, Map.of("stock", 0.90, "bond", 0.10, "money_fund", 0.00)
    );

    /**
     * 推荐资产配置。
     */
    public Map<String, Double> recommendAllocation(InvestorProfile profile) {
        return ALLOCATION_TEMPLATES.getOrDefault(profile.getRiskLevel(), ALLOCATION_TEMPLATES.get(InvestorProfile.RiskLevel.BALANCED));
    }

    /**
     * 推荐资产配置金额。
     */
    public Map<String, BigDecimal> recommendAllocationAmount(InvestorProfile profile, BigDecimal totalAmount) {
        Map<String, Double> weights = recommendAllocation(profile);
        Map<String, BigDecimal> amounts = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : weights.entrySet()) {
            amounts.put(e.getKey(), totalAmount.multiply(BigDecimal.valueOf(e.getValue()))
                    .setScale(2, RoundingMode.HALF_UP));
        }
        return amounts;
    }

    /**
     * 再平衡检测：当前权重偏离目标超过阈值时触发。
     *
     * @param currentWeights  当前权重
     * @param targetWeights   目标权重
     * @param threshold       偏离阈值（如 0.05 = 5%）
     * @return 需要调仓的资产（正数 = 买入，负数 = 卖出）
     */
    public Map<String, Double> rebalance(Map<String, Double> currentWeights,
                                         Map<String, Double> targetWeights,
                                         double threshold) {
        Map<String, Double> adjustments = new LinkedHashMap<>();
        for (String asset : targetWeights.keySet()) {
            double current = currentWeights.getOrDefault(asset, 0.0);
            double target = targetWeights.get(asset);
            double diff = target - current;
            if (Math.abs(diff) > threshold) {
                adjustments.put(asset, diff);
            }
        }
        return adjustments;
    }

    /**
     * 定投计划。
     *
     * @param monthlyAmount  每月定投金额
     * @param targetWeights  目标权重
     * @param months         定投月数
     * @return 每月投资明细
     */
    public List<Map<String, BigDecimal>> dcaPlan(BigDecimal monthlyAmount,
                                                  Map<String, Double> targetWeights,
                                                  int months) {
        List<Map<String, BigDecimal>> plan = new ArrayList<>();
        for (int m = 0; m < months; m++) {
            Map<String, BigDecimal> monthly = new LinkedHashMap<>();
            for (Map.Entry<String, Double> e : targetWeights.entrySet()) {
                monthly.put(e.getKey(), monthlyAmount.multiply(BigDecimal.valueOf(e.getValue()))
                        .setScale(2, RoundingMode.HALF_UP));
            }
            plan.add(monthly);
        }
        return plan;
    }

    /**
     * 风险匹配检测：当前组合风险是否超过投资者承受能力。
     */
    public boolean isRiskMatched(double portfolioVolatility, InvestorProfile profile) {
        return portfolioVolatility <= profile.getMaxAcceptableDrawdown();
    }
}
