package com.heisenberg.quant.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 数值工具：统一精度与舍入。金融计算一律用 HALF_UP，6 位小数足够。
 */
public final class MathUtils {
    public static final int SCALE = 6;
    public static final RoundingMode RM = RoundingMode.HALF_UP;

    private MathUtils() {}

    public static BigDecimal of(Double v) {
        return v == null ? BigDecimal.ZERO : BigDecimal.valueOf(v).setScale(SCALE, RM);
    }

    public static BigDecimal of(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v.setScale(SCALE, RM);
    }

    public static BigDecimal div(BigDecimal a, BigDecimal b) {
        if (b.compareTo(BigDecimal.ZERO) == 0) return BigDecimal.ZERO;
        return a.divide(b, SCALE, RM);
    }

    /** 百分比：0.05 表示 5% */
    public static BigDecimal pct(BigDecimal a, BigDecimal b) {
        return div(a.subtract(b), b).multiply(BigDecimal.valueOf(100));
    }
}
