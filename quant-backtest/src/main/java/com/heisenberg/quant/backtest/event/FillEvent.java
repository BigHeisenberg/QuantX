package com.heisenberg.quant.backtest.event;

import com.heisenberg.quant.common.enums.Direction;
import com.heisenberg.quant.common.event.Event;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@AllArgsConstructor
public class FillEvent extends Event {
    private final String symbol;
    private final Direction direction;
    private final BigDecimal price;
    private final int volume;
    private final BigDecimal commission;
    private final BigDecimal stampTax;
    private final BigDecimal slippage;
    @Override public String getType() { return "FILL"; }
}
