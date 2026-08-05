package com.heisenberg.quant.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Signal {
    private Long id;
    private String symbol;
    private LocalDate tradeDate;
    /** 1 买入 / -1 卖出 / 0 持有 */
    private Integer signalType;
    private BigDecimal score;
    private String reason;
}
