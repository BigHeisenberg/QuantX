package com.heisenberg.quant.report.compliance;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 交易报告（日报 / 周报 / 月报）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradeReport {

    public enum Period { DAILY, WEEKLY, MONTHLY, QUARTERLY, YEARLY }

    private String reportId;
    private Period period;
    private LocalDate startDate;
    private LocalDate endDate;
    private LocalDateTime generatedAt;

    // 汇总
    private int totalTrades;
    private int buyTrades;
    private int sellTrades;
    private BigDecimal totalCommission;
    private BigDecimal totalStampTax;
    private BigDecimal totalTurnover;
    private BigDecimal grossPnl;
    private BigDecimal netPnl;

    // 明细
    private List<TradeRecord> records;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TradeRecord {
        private LocalDateTime time;
        private String symbol;
        private String name;
        private String direction;
        private BigDecimal price;
        private int volume;
        private BigDecimal amount;
        private BigDecimal commission;
        private BigDecimal stampTax;
        private BigDecimal pnl;
    }

    // 统计
    private double winRate;
    private double profitLossRatio;
    private BigDecimal maxSingleProfit;
    private BigDecimal maxSingleLoss;
    private double avgHoldingDays;
}
