package com.heisenberg.quant.factor.registry;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 因子元数据（因子注册表）。
 *
 * 管理因子动物园：每个因子一段元数据（名称、类别、描述、参数、IC 统计、生命周期）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FactorMetadata {

    public enum Category {
        TREND, MOMENTUM, VOLATILITY, VOLUME, PATTERN, FUNDAMENTAL, ML, MICROSTRUCTURE
    }

    public enum Status {
        ACTIVE,      // 使用中
        CANDIDATE,   // 观察中
        DEPRECATED,  // 已下线
        EXPERIMENTAL // 实验中
    }

    private String name;
    private String displayName;
    private Category category;
    private String description;
    private Status status;

    // IC 统计（滚动更新）
    private double lastIcMean;
    private double lastIr;
    private double lastTStat;
    private int icSampleDays;

    // 衰减分析
    private double icHalfLife;       // IC 半衰期（交易日）
    private double icDecaySlope;     // IC 衰减斜率

    // 相关性（与其他因子的最大相关系数）
    private double maxCorrelation;

    // 生命周期
    private String createdDate;
    private String lastEvaluatedDate;
    private int evaluationCount;

    /** 因子健康评分（0-100）。*/
    public int healthScore() {
        int score = 0;
        if (Math.abs(lastIcMean) > 0.03) score += 25;
        if (lastIr > 0.3) score += 25;
        if (Math.abs(lastTStat) > 2) score += 25;
        if (maxCorrelation < 0.5) score += 15;
        if (icHalfLife > 10) score += 10;
        return Math.min(100, score);
    }

    /** 是否可投入使用。*/
    public boolean isUsable() {
        return status == Status.ACTIVE && healthScore() >= 60;
    }
}
