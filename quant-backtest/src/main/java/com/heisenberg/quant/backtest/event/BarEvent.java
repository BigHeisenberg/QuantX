package com.heisenberg.quant.backtest.event;

import com.heisenberg.quant.common.event.Event;
import com.heisenberg.quant.domain.model.DailyBar;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class BarEvent extends Event {
    private final DailyBar bar;
    @Override public String getType() { return "BAR"; }
}
