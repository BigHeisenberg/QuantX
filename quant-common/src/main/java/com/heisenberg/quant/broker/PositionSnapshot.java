package com.heisenberg.quant.broker;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 持仓快照。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PositionSnapshot {
    private String symbol;
    private int volume;
    private BigDecimal avgCost;
    private BigDecimal currentPrice;
    private BigDecimal marketValue;
    private BigDecimal pnl;
}
