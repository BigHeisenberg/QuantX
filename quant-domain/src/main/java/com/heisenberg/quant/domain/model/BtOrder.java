package com.heisenberg.quant.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 回测订单。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class BtOrder {
    private Long id;
    private Long btId;
    private String symbol;
    private LocalDate tradeDate;
    /** 1 买 / -1 卖 */
    private Integer direction;
    private BigDecimal price;
    private Integer volume;
    private BigDecimal commission;
    private BigDecimal stampTax;
    private BigDecimal slippage;

    public BigDecimal cost() {
        if (price == null || volume == null) return BigDecimal.ZERO;
        return price.multiply(BigDecimal.valueOf(volume))
                .add(commission == null ? BigDecimal.ZERO : commission)
                .add(stampTax == null ? BigDecimal.ZERO : stampTax)
                .add(slippage == null ? BigDecimal.ZERO : slippage);
    }
}
