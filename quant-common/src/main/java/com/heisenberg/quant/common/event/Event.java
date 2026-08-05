package com.heisenberg.quant.common.event;

/**
 * 回测事件基类。所有事件携带发生时间戳（毫秒）。
 */
public abstract class Event {
    private final long timestamp = System.currentTimeMillis();

    public long getTimestamp() {
        return timestamp;
    }

    public abstract String getType();
}
