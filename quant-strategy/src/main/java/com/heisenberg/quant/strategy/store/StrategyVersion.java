package com.heisenberg.quant.strategy.store;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 策略版本。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StrategyVersion {

    public enum Status {
        DRAFT,          // 草稿
        BACKTESTING,    // 回测中
        VALIDATED,      // 已验证
        DEPLOYED,       // 已部署
        DEPRECATED      // 已下线
    }

    private String strategyId;
    private String name;
    private String version;
    private String description;
    private Status status;
    private String author;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 策略参数
    private Map<String, Object> parameters;

    // 回测结果摘要
    private double backtestSharpe;
    private double backtestReturn;
    private double backtestDrawdown;
    private String backtestPeriod;

    // 标签
    private String[] tags;

    public String getFullName() {
        return name + " v" + version;
    }
}
