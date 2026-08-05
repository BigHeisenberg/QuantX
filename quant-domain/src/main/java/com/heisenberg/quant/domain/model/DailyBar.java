package com.heisenberg.quant.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 日K线（后复权）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DailyBar {
    private Long id;
    private String symbol;
    private LocalDate tradeDate;
    private BigDecimal open;
    private BigDecimal high;
    private BigDecimal low;
    private BigDecimal close;
    private Long volume;
    private BigDecimal amount;
    private BigDecimal pctChg;
    private BigDecimal adjFactor;

    public double close() { return close == null ? 0d : close.doubleValue(); }
    public double high_() { return high == null ? 0d : high.doubleValue(); }
    public double low_()  { return low == null ? 0d : low.doubleValue(); }
    public double open_(){ return open == null ? 0d : open.doubleValue(); }
    public long volume()  { return volume == null ? 0L : volume; }
}
