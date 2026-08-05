package com.heisenberg.quant.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 回测结果汇总。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BacktestResult {
    private Long btId;
    private String btName;
    private LocalDate startDate;
    private LocalDate endDate;
    private BigDecimal initialCapital;
    private BigDecimal finalCapital;
    private BigDecimal annualReturn;
    private BigDecimal maxDrawdown;
    private BigDecimal sharpe;
    private BigDecimal calmar;
    private BigDecimal winRate;
    private BigDecimal profitLossRatio;
    private Integer totalTrades;
    private Integer winTrades;
    private Integer loseTrades;

    // ===== 过拟合检验指标 =====
    /** Walk-Forward：样本外（OOS）平均年化。*/
    private BigDecimal oosAnnualReturn;
    /** Walk-Forward：OOS 平均夏普。*/
    private BigDecimal oosSharpe;
    /** Walk-Forward：OOS 胜率（OOS 收益 > 0 的窗口占比）。*/
    private BigDecimal oosWinRate;
    /** Walk-Forward：窗口数。*/
    private Integer walkForwardWindows;
    /** 蒙特卡洛：1000 次随机路径的平均年化。*/
    private BigDecimal mcMeanReturn;
    /** 蒙特卡洛：95% 置信区间下界。*/
    private BigDecimal mcConfLow;
    /** 蒙特卡洛：95% 置信区间上界。*/
    private BigDecimal mcConfHigh;
    /** 蒙特卡洛：策略收益优于随机交易的 p 值。*/
    private BigDecimal mcPValue;
    /** 参数稳健性：核心参数 ±20% 扰动后的平均年化。*/
    private BigDecimal paramRobustnessReturn;
}
