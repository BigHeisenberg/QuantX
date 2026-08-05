package com.heisenberg.quant.common.event;

/**
 * 简单同步事件总线。策略 / 风控 / 组合通过它解耦。
 */
public interface EventBus {
    void register(Object listener);
    void post(Event event);
}
