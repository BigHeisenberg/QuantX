package com.heisenberg.quant.common.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

public final class DateUtils {
    public static final DateTimeFormatter YYYY_MM_DD = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    public static final DateTimeFormatter YYYYMMDD = DateTimeFormatter.ofPattern("yyyyMMdd");

    private DateUtils() {}

    public static String format(LocalDate d) {
        return d == null ? null : d.format(YYYY_MM_DD);
    }

    public static LocalDate parse(String s) {
        if (s == null || s.isBlank()) return null;
        return LocalDate.parse(s, YYYY_MM_DD);
    }

    public static String yyyymmdd(LocalDate d) {
        return d == null ? null : d.format(YYYYMMDD);
    }
}
