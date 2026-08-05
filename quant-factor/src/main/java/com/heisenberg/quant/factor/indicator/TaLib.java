package com.heisenberg.quant.factor.indicator;

import com.tictactec.ta.lib.Core;
import com.tictactec.ta.lib.MAType;
import com.tictactec.ta.lib.RetCode;

import java.util.Arrays;

/**
 * TA-Lib 薄封装。所有输出都是 double[]，长度与输入对齐，
 * 头部无效位用 NaN 填充（与 TA-Lib 约定一致）。
 */
public final class TaLib {

    private static final Core CORE = new Core();

    private TaLib() {}

    // ---------- 趋势 ----------
    public static double[] sma(double[] close, int period) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.sma(0, close.length - 1, close, period, outIdx, outNb, out);
        return out;
    }

    public static double[] ema(double[] close, int period) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.ema(0, close.length - 1, close, period, outIdx, outNb, out);
        return out;
    }

    /** MACD 三输出：diff, dea, hist */
    public static MacdResult macd(double[] close, int fast, int slow, int signal) {
        double[] diff = new double[close.length];
        double[] dea = new double[close.length];
        double[] hist = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.macd(0, close.length - 1, close, fast, slow, signal, outIdx, outNb, diff, dea, hist);
        // TA-Lib MACD 把 hist 算成 diff-dea 的两倍，这里修正为 diff-dea
        for (int i = 0; i < hist.length; i++) {
            if (!Double.isNaN(diff[i]) && !Double.isNaN(dea[i])) {
                hist[i] = diff[i] - dea[i];
            }
        }
        return new MacdResult(diff, dea, hist);
    }

    // ---------- 动量 ----------
    public static double[] rsi(double[] close, int period) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.rsi(0, close.length - 1, close, period, outIdx, outNb, out);
        return out;
    }

    public static double[] roc(double[] close, int period) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.roc(0, close.length - 1, close, period, outIdx, outNb, out);
        return out;
    }

    public static double[] cci(double[] high, double[] low, double[] close, int period) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.cci(0, close.length - 1, high, low, close, period, outIdx, outNb, out);
        return out;
    }

    public static double[] willR(double[] high, double[] low, double[] close, int period) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.willR(0, close.length - 1, high, low, close, period, outIdx, outNb, out);
        return out;
    }

    // ---------- 波动 ----------
    public static BollResult boll(double[] close, int period, double dev) {
        double[] upper = new double[close.length];
        double[] mid = new double[close.length];
        double[] lower = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.bbands(0, close.length - 1, close, period, dev, dev, MAType.Sma, outIdx, outNb, upper, mid, lower);
        return new BollResult(upper, mid, lower);
    }

    public static double[] atr(double[] high, double[] low, double[] close, int period) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.atr(0, close.length - 1, high, low, close, period, outIdx, outNb, out);
        return out;
    }

    public static KdjResult kdj(double[] high, double[] low, double[] close, int kPeriod, int dPeriod) {
        double[] k = new double[close.length];
        double[] d = new double[close.length];
        // TA-Lib 没有原生 KDJ，用 STOCH 近似：slowk -> K, slowd -> D, J = 3K - 2D
        double[] slowk = new double[close.length];
        double[] slowd = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.stoch(0, close.length - 1, high, low, close, kPeriod, dPeriod, MAType.Sma, dPeriod, MAType.Sma,
                outIdx, outNb, slowk, slowd);
        double[] j = new double[close.length];
        for (int i = 0; i < close.length; i++) {
            k[i] = slowk[i];
            d[i] = slowd[i];
            if (!Double.isNaN(k[i]) && !Double.isNaN(d[i])) {
                j[i] = 3 * k[i] - 2 * d[i];
            } else {
                j[i] = Double.NaN;
            }
        }
        return new KdjResult(k, d, j);
    }

    // ---------- 量价 ----------
    public static double[] obv(double[] close, double[] volume) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.obv(0, close.length - 1, close, volume, outIdx, outNb, out);
        return out;
    }

    public static double[] mfi(double[] high, double[] low, double[] close, double[] volume, int period) {
        double[] out = new double[close.length];
        com.tictactec.ta.lib.MInteger outIdx = new com.tictactec.ta.lib.MInteger();
        com.tictactec.ta.lib.MInteger outNb = new com.tictactec.ta.lib.MInteger();
        CORE.mfi(0, close.length - 1, high, low, close, volume, period, outIdx, outNb, out);
        return out;
    }

    // ---------- 结果包装 ----------
    public record MacdResult(double[] diff, double[] dea, double[] hist) {}
    public record BollResult(double[] upper, double[] mid, double[] lower) {}
    public record KdjResult(double[] k, double[] d, double[] j) {}
}
