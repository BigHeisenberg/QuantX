package com.heisenberg.quant.report.compliance;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 合规审计报告。
 *
 * 检测以下违规行为：
 *  - 内幕交易嫌疑（重大消息前异常交易）
 *  - 操纵市场嫌疑（频繁挂撤 / 大单影响价格）
 *  - 超限交易（超过持仓限制）
 *  - 异常盈亏（远超市场平均）
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ComplianceAudit {

    public enum Severity { LOW, MEDIUM, HIGH, CRITICAL }

    public enum ViolationType {
        INSIDER_TRADING,        // 内幕交易嫌疑
        MARKET_MANIPULATION,    // 操纵市场嫌疑
        POSITION_LIMIT,         // 超限交易
        ABNORMAL_PROFIT,        // 异常盈亏
        WASH_TRADING,           // 对敲嫌疑
        LATE_TRADING            // 尾盘异常
    }

    private String auditId;
    private LocalDateTime auditTime;
    private int totalTrades;
    private int violationCount;
    private double complianceRate;

    private List<Violation> violations;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Violation {
        private Severity severity;
        private ViolationType type;
        private String symbol;
        private LocalDateTime time;
        private String description;
        private BigDecimal amount;
        private String evidence;
    }

    public boolean isCompliant() {
        return complianceRate >= 0.95 && violations.stream().noneMatch(v -> v.getSeverity() == Severity.CRITICAL);
    }
}
