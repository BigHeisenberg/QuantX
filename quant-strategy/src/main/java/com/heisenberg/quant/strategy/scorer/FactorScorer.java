package com.heisenberg.quant.strategy.scorer;

import com.heisenberg.quant.domain.model.FactorRow;

import java.math.BigDecimal;

/**
 * 因子打分器：把每个因子归一化到 [-1, 1]，再加权求和。
 *
 * 归一化采用"阈值截断"方式：每个因子定义一个看多阈值区间，
 * 超出阈值上下限分别视为 +1 / -1，区间内线性映射。
 */
public final class FactorScorer {

    private FactorScorer() {}

    /**
     * 综合打分。返回 [-1, 1] 区间。
     */
    public static double score(FactorRow r,
                               double wTrend, double wMomentum, double wVol,
                               double wVolume, double wPattern, double wFund) {
        double trend = trendScore(r);
        double momentum = momentumScore(r);
        double vol = volatilityScore(r);
        double volume = volumePriceScore(r);
        double pattern = patternScore(r);

        // 基本面暂缺，默认 0（中性）
        double fundamental = 0;

        double total = wTrend + wMomentum + wVol + wVolume + wPattern + wFund;
        if (total == 0) return 0;

        return (wTrend * trend + wMomentum * momentum + wVol * vol
                + wVolume * volume + wPattern * pattern + wFund * fundamental) / total;
    }

    // ---------- 趋势：MA 多头排列 + MACD 金叉 + EMA ----------
    private static double trendScore(FactorRow r) {
        double s = 0; int cnt = 0;

        // MA 多头排列：MA5>MA10>MA20>MA60
        if (gt(r.getMa5(), r.getMa10()) && gt(r.getMa10(), r.getMa20()) && gt(r.getMa20(), r.getMa60())) {
            s += 1; cnt++;
        } else if (lt(r.getMa5(), r.getMa10()) && lt(r.getMa10(), r.getMa20())) {
            s -= 1; cnt++;
        } else cnt++;

        // MACD 金叉 / 死叉
        if (gt(r.getMacdDiff(), r.getMacdDea()) && gt(r.getMacdDiff(), BigDecimal.ZERO)) {
            s += 1; cnt++;
        } else if (lt(r.getMacdDiff(), r.getMacdDea()) && lt(r.getMacdDiff(), BigDecimal.ZERO)) {
            s -= 1; cnt++;
        } else cnt++;

        // EMA12 > EMA50
        if (gt(r.getEma12(), r.getEma50())) { s += 1; cnt++; }
        else if (lt(r.getEma12(), r.getEma50())) { s -= 1; cnt++; }
        else cnt++;

        return cnt == 0 ? 0 : s / cnt;
    }

    // ---------- 动量：RSI / ROC / CCI / W%R ----------
    private static double momentumScore(FactorRow r) {
        double s = 0; int cnt = 0;

        // RSI6 超卖 <30 看多，>70 看空
        s += band(r.getRsi6(), 30, 70, true); cnt++;
        // ROC12 > 0 看多
        s += band(r.getRoc12(), -5, 5, true); cnt++;
        // CCI20 上穿 -100 看多，下穿 +100 看空
        s += band(r.getCci20(), -100, 100, true); cnt++;
        // W%R14 < -80 看多（超卖），> -20 看空
        s += band(r.getWilliamsR14(), -80, -20, true); cnt++;

        return s / cnt;
    }

    // ---------- 波动：布林带宽压缩 + ATR + KDJ J 值 ----------
    private static double volatilityScore(FactorRow r) {
        double s = 0; int cnt = 0;

        // 带宽 < 0.05 视为压缩，酝酿突破（中性偏多）
        if (r.getBollBandwidth() != null && r.getBollBandwidth().doubleValue() < 0.05) {
            s += 0.3; cnt++;
        } else cnt++;

        // KDJ J < 0 看多，J > 100 看空
        s += band(r.getKdjJ(), 0, 100, true); cnt++;

        return s / cnt;
    }

    // ---------- 量价：量比 + OBV 新高 + MFI ----------
    private static double volumePriceScore(FactorRow r) {
        double s = 0; int cnt = 0;

        // 量比 > 1.5 放量看多
        if (r.getVolumeRatio() != null && r.getVolumeRatio().doubleValue() > 1.5) {
            s += 0.5; cnt++;
        } else cnt++;

        // MFI14 < 20 看多，> 80 看空
        s += band(r.getMfi14(), 20, 80, true); cnt++;

        return s / cnt;
    }

    // ---------- 形态：突破 20 日平台 + 触及布林下轨 ----------
    private static double patternScore(FactorRow r) {
        double s = 0; int cnt = 0;

        // 收盘价站上 MA20 看多
        if (r.getMa20() != null && r.getCloseProxy() != null
                && r.getCloseProxy().compareTo(r.getMa20()) > 0) {
            s += 0.5; cnt++;
        } else cnt++;

        // 触及下轨看多
        if (r.getBollLower() != null && r.getCloseProxy() != null
                && r.getCloseProxy().compareTo(r.getBollLower()) <= 0) {
            s += 1; cnt++;
        } else cnt++;

        return s / cnt;
    }

    // ---------- 工具 ----------
    private static double band(BigDecimal v, double lo, double hi, boolean bullishHigh) {
        if (v == null) return 0;
        double d = v.doubleValue();
        if (d <= lo) return bullishHigh ? 1 : -1;
        if (d >= hi) return bullishHigh ? -1 : 1;
        // 线性映射
        double mid = (lo + hi) / 2;
        double half = (hi - lo) / 2;
        double mapped = (d - mid) / half; // [-1,1]
        return bullishHigh ? -mapped : mapped;
    }

    private static boolean gt(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) > 0;
    }
    private static boolean lt(BigDecimal a, BigDecimal b) {
        return a != null && b != null && a.compareTo(b) < 0;
    }
}
