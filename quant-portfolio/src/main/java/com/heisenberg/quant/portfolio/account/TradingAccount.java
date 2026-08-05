package com.heisenberg.quant.portfolio.account;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 交易账户。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TradingAccount {

    public enum Type {
        MOCK,       // 模拟盘
        QMT,        // miniQMT
        JOINQUANT,  // 掘金
        MANUAL      // 手工录入
    }

    public enum Status {
        ACTIVE, SUSPENDED, CLOSED
    }

    private String accountId;
    private String name;
    private Type type;
    private Status status;
    private BigDecimal cash;
    private BigDecimal initialCapital;
    private BigDecimal totalAsset;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    // 风控配置
    private double maxSingleWeight;
    private double maxDrawdown;
    private int maxPositions;

    // 持仓
    @Builder.Default
    private List<AccountPosition> positions = new ArrayList<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AccountPosition {
        private String symbol;
        private int volume;
        private BigDecimal avgCost;
        private BigDecimal currentPrice;
        private String industry;

        public double marketValue() {
            return currentPrice == null ? 0 : currentPrice.doubleValue() * volume;
        }
        public double pnl() {
            return avgCost == null || currentPrice == null ? 0 : (currentPrice.doubleValue() - avgCost.doubleValue()) * volume;
        }
    }

    public double totalMarketValue() {
        return positions.stream().mapToDouble(AccountPosition::marketValue).sum();
    }

    public double totalPnl() {
        return positions.stream().mapToDouble(AccountPosition::pnl).sum();
    }

    public double weight(String symbol) {
        double mv = totalMarketValue();
        return mv == 0 ? 0 : (positions.stream().filter(p -> p.getSymbol().equals(symbol))
                .mapToDouble(AccountPosition::marketValue).sum()) / mv;
    }
}
