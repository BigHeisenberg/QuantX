package com.heisenberg.quant.common.enums;

public enum Direction {
    BUY(1), SELL(-1);

    private final int code;
    Direction(int code) { this.code = code; }
    public int getCode() { return code; }
}
