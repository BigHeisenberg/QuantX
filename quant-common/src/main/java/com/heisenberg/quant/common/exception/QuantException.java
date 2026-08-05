package com.heisenberg.quant.common.exception;

public class QuantException extends RuntimeException {
    private final String code;

    public QuantException(String message) { super(message); this.code = "QUANT_ERROR"; }
    public QuantException(String code, String message) { super(message); this.code = code; }
    public QuantException(String message, Throwable cause) { super(message, cause); this.code = "QUANT_ERROR"; }

    public String getCode() { return code; }
}
