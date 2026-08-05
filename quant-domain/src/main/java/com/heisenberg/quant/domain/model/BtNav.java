package com.heisenberg.quant.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 回测每日净值。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BtNav {
    private Long id;
    private Long btId;
    private LocalDate tradeDate;
    private BigDecimal nav;
    private BigDecimal equity;
    private BigDecimal cash;
    private BigDecimal positionsValue;
}
