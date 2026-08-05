package com.heisenberg.quant.risk.realtime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 风控事件。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RiskEvent {

    public enum Level {
        INFO,       // 提示
        WARNING,    // 警告
        CRITICAL,   // 严重（触发熔断）
        EMERGENCY   // 紧急（全平）
    }

    public enum Type {
        CIRCUIT_BREAKER_DRAWDOWN,    // 回撤熔断
        CIRCUIT_BREAKER_VOLATILITY,  // 波动率熔断
        CIRCUIT_BREAKER_LOSS,        // 单日亏损熔断
        ANOMALY_PRICE_JUMP,          // 价格跳空异常
        ANOMALY_VOLUME_SPIKE,        // 成交量异常
        POSITION_LIMIT,              // 仓位限制
        ORDER_REJECT                 // 拒单
    }

    private String symbol;
    private Level level;
    private Type type;
    private String message;
    private BigDecimal value;        // 触发值
    private BigDecimal threshold;    // 阈值
    private LocalDateTime time;
}
