package com.heisenberg.quant.strategy.advisor;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 投资者画像（风险测评结果）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InvestorProfile {

    public enum RiskLevel {
        CONSERVATIVE,       // 稳健型
        MODERATELY_CONSERVATIVE, // 偏稳健
        BALANCED,           // 平衡型
        MODERATELY_AGGRESSIVE,   // 偏积极
        AGGRESSIVE          // 积极型
    }

    private String userId;
    private RiskLevel riskLevel;
    private int score;              // 风险测评得分（0-100）
    private int investmentHorizon;  // 投资期限（月）
    private BigDecimal annualIncome;
    private BigDecimal investableAssets;
    private int age;
    private String experience;       // 投资经验

    // 风险承受能力
    private double maxAcceptableDrawdown;  // 最大可接受回撤
    private double targetReturn;           // 目标年化收益

    public static InvestorProfile fromAnswers(Map<String, Integer> answers) {
        // 简化：根据答题得分映射风险等级
        int total = answers.values().stream().mapToInt(Integer::intValue).sum();
        RiskLevel level;
        if (total < 20) level = RiskLevel.CONSERVATIVE;
        else if (total < 40) level = RiskLevel.MODERATELY_CONSERVATIVE;
        else if (total < 60) level = RiskLevel.BALANCED;
        else if (total < 80) level = RiskLevel.MODERATELY_AGGRESSIVE;
        else level = RiskLevel.AGGRESSIVE;
        return InvestorProfile.builder().riskLevel(level).score(total).build();
    }
}
