package com.heisenberg.quant.backtest.event;

import com.heisenberg.quant.common.event.Event;
import com.heisenberg.quant.domain.model.Signal;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class SignalEvent extends Event {
    private final Signal signal;
    @Override public String getType() { return "SIGNAL"; }
}
