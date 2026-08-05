package com.heisenberg.quant.backtest.engine;

import lombok.AllArgsConstructor;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * 参数空间：定义策略核心参数的搜索范围。
 *
 * 采用随机采样（Random Search），在 walk-forward 的每个训练窗口内
 * 随机抽取 N 组参数，按训练集夏普比率选最优。
 */
@Data
@AllArgsConstructor
public class ParameterSpace {

    private double minBuyThreshold;
    private double maxBuyThreshold;
    private double minSellThreshold;
    private double maxSellThreshold;
    private int[] maxPositionsOptions;
    private double minStopLoss;
    private double maxStopLoss;

    public static ParameterSpace defaults() {
        return new ParameterSpace(
                0.5, 0.75,      // buy threshold
                0.1, 0.35,      // sell threshold
                new int[]{5, 8, 10, 12},
                -0.12, -0.05    // stop loss
        );
    }

    /**
     * 随机采样一组参数。
     */
    public SampledParams sample(Random rnd) {
        return new SampledParams(
                minBuyThreshold + rnd.nextDouble() * (maxBuyThreshold - minBuyThreshold),
                minSellThreshold + rnd.nextDouble() * (maxSellThreshold - minSellThreshold),
                maxPositionsOptions[rnd.nextInt(maxPositionsOptions.length)],
                minStopLoss + rnd.nextDouble() * (maxStopLoss - minStopLoss)
        );
    }

    public record SampledParams(double buyThreshold, double sellThreshold,
                                int maxPositions, double stopLoss) {}
}
