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
public class Stock {
    private Long id;
    private String symbol;
    private String exchange;
    private String name;
    private String industry;
    private String indexCode;
    private LocalDate listDate;
    private LocalDate delistDate;
    private Integer status;
}
