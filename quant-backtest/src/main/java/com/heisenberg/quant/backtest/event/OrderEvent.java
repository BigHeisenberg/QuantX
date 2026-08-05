package com.heisenberg.quant.backtest.event;

import com.heisenberg.quant.common.enums.Direction;
import com.heisenberg.quant.common.event.Event;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.math.BigDecimal;

@Getter
@AllArgsConstructor
public class OrderEvent extends Event {
    private final String symbol;
    private final Direction direction;
    private final BigDecimal price;
    private final int volume;
    @Override public String getType() { return "ORDER"; }
}
