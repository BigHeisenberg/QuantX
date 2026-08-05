package com.heisenberg.quant.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 回测持仓快照。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BtPosition {
    private Long id;
    private Long btId;
    private String symbol;
    private LocalDate tradeDate;
    private Integer volume;
    private BigDecimal avgCost;
    private BigDecimal marketValue;
    private BigDecimal pnl;
}
