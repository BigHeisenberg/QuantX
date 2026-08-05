package com.heisenberg.quant.common.enums;

public enum IndexGroup {
    HS300("hs300"), ZZ500("zz500"), ZZ1000("zz1000"), ALL("all");

    private final String code;
    IndexGroup(String code) { this.code = code; }
    public String getCode() { return code; }
}
