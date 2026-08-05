package com.heisenberg.quant.common.enums;

public enum SignalType {
    BUY(1), SELL(-1), HOLD(0);

    private final int code;

    SignalType(int code) { this.code = code; }
    public int getCode() { return code; }

    public static SignalType of(int code) {
        for (SignalType s : values()) if (s.code == code) return s;
        return HOLD;
    }
}
