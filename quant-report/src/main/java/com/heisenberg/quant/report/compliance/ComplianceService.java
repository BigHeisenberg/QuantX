package com.heisenberg.quant.report.compliance;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 监管报送服务。
 *
 * 生成交易报告 + 合规审计报告。
 */
@Service
public class ComplianceService {

    /**
     * 生成交易报告。
     */
    public TradeReport generateTradeReport(TradeReport.Period period,
                                           LocalDate start, LocalDate end,
                                           List<TradeReport.TradeRecord> records) {
        int buy = 0, sell = 0;
        BigDecimal commission = BigDecimal.ZERO;
        BigDecimal stampTax = BigDecimal.ZERO;
        BigDecimal turnover = BigDecimal.ZERO;
        BigDecimal grossPnl = BigDecimal.ZERO;
        BigDecimal maxProfit = BigDecimal.ZERO;
        BigDecimal maxLoss = BigDecimal.ZERO;
        int winCount = 0;

        for (TradeReport.TradeRecord r : records) {
            if ("BUY".equals(r.getDirection())) buy++;
            else sell++;
            commission = commission.add(r.getCommission() == null ? BigDecimal.ZERO : r.getCommission());
            stampTax = stampTax.add(r.getStampTax() == null ? BigDecimal.ZERO : r.getStampTax());
            turnover = turnover.add(r.getAmount() == null ? BigDecimal.ZERO : r.getAmount());
            if (r.getPnl() != null) {
                grossPnl = grossPnl.add(r.getPnl());
                if (r.getPnl().compareTo(BigDecimal.ZERO) > 0) {
                    winCount++;
                    if (r.getPnl().compareTo(maxProfit) > 0) maxProfit = r.getPnl();
                } else if (r.getPnl().compareTo(maxLoss) < 0) {
                    maxLoss = r.getPnl();
                }
            }
        }

        int total = records.size();
        double winRate = total == 0 ? 0 : (double) winCount / total;

        return TradeReport.builder()
                .reportId("RPT-" + System.currentTimeMillis())
                .period(period)
                .startDate(start)
                .endDate(end)
                .generatedAt(LocalDateTime.now())
                .totalTrades(total)
                .buyTrades(buy)
                .sellTrades(sell)
                .totalCommission(commission)
                .totalStampTax(stampTax)
                .totalTurnover(turnover)
                .grossPnl(grossPnl)
                .netPnl(grossPnl.subtract(commission).subtract(stampTax))
                .records(records)
                .winRate(winRate)
                .maxSingleProfit(maxProfit)
                .maxSingleLoss(maxLoss)
                .build();
    }

    /**
     * 合规审计。
     */
    public ComplianceAudit audit(List<TradeReport.TradeRecord> records,
                                 Map<String, BigDecimal> positionLimits) {
        List<ComplianceAudit.Violation> violations = new ArrayList<>();

        // 1. 超限交易检测
        Map<String, BigDecimal> positionAmounts = new HashMap<>();
        for (TradeReport.TradeRecord r : records) {
            if (!"BUY".equals(r.getDirection())) continue;
            BigDecimal amt = r.getAmount() == null ? BigDecimal.ZERO : r.getAmount();
            positionAmounts.merge(r.getSymbol(), amt, BigDecimal::add);
        }
        for (Map.Entry<String, BigDecimal> e : positionAmounts.entrySet()) {
            BigDecimal limit = positionLimits.get(e.getKey());
            if (limit != null && e.getValue().compareTo(limit) > 0) {
                violations.add(ComplianceAudit.Violation.builder()
                        .severity(ComplianceAudit.Severity.HIGH)
                        .type(ComplianceAudit.ViolationType.POSITION_LIMIT)
                        .symbol(e.getKey())
                        .time(LocalDateTime.now())
                        .description(String.format("持仓 %.2f 超限 %.2f", e.getValue(), limit))
                        .amount(e.getValue())
                        .build());
            }
        }

        // 2. 异常盈亏检测（单笔盈利 > 10 万且无合理解释）
        for (TradeReport.TradeRecord r : records) {
            if (r.getPnl() != null && r.getPnl().abs().compareTo(new BigDecimal("100000")) > 0) {
                violations.add(ComplianceAudit.Violation.builder()
                        .severity(ComplianceAudit.Severity.MEDIUM)
                        .type(ComplianceAudit.ViolationType.ABNORMAL_PROFIT)
                        .symbol(r.getSymbol())
                        .time(r.getTime())
                        .description(String.format("单笔盈亏 %s", r.getPnl()))
                        .amount(r.getPnl())
                        .build());
            }
        }

        // 3. 尾盘异常（14:55 后大单）
        for (TradeReport.TradeRecord r : records) {
            if (r.getTime() != null && r.getTime().getHour() == 14 && r.getTime().getMinute() >= 55) {
                if (r.getAmount() != null && r.getAmount().compareTo(new BigDecimal("500000")) > 0) {
                    violations.add(ComplianceAudit.Violation.builder()
                            .severity(ComplianceAudit.Severity.LOW)
                            .type(ComplianceAudit.ViolationType.LATE_TRADING)
                            .symbol(r.getSymbol())
                            .time(r.getTime())
                            .description("尾盘大单")
                            .amount(r.getAmount())
                            .build());
                }
            }
        }

        int total = records.size();
        double complianceRate = total == 0 ? 1.0 : 1.0 - (double) violations.size() / total;

        return ComplianceAudit.builder()
                .auditId("AUD-" + System.currentTimeMillis())
                .auditTime(LocalDateTime.now())
                .totalTrades(total)
                .violationCount(violations.size())
                .complianceRate(Math.max(0, complianceRate))
                .violations(violations)
                .build();
    }
}
