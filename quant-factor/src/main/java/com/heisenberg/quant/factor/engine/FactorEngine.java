package com.heisenberg.quant.factor.engine;

import com.heisenberg.quant.domain.model.DailyBar;
import com.heisenberg.quant.domain.model.FactorRow;
import com.heisenberg.quant.factor.indicator.TaLib;
import com.heisenberg.quant.factor.indicator.TaLib.BollResult;
import com.heisenberg.quant.factor.indicator.TaLib.KdjResult;
import com.heisenberg.quant.factor.indicator.TaLib.MacdResult;
import com.heisenberg.quant.common.util.DateUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * 因子计算引擎：输入一只股票按时间升序排列的日线，
 * 输出每日因子值（FactorRow）。
 *
 * 所有指标基于后复权价计算。
 */
public final class FactorEngine {

    private FactorEngine() {}

    /**
     * @param bars 按 tradeDate 升序排列的日线，长度建议 >= 250（覆盖 MA250）
     * @return 与 bars 等长的因子行列表（前 ~120 行因数据不足会有 NaN）
     */
    public static List<FactorRow> compute(List<DailyBar> bars) {
        int n = bars.size();
        double[] close = new double[n];
        double[] high = new double[n];
        double[] low = new double[n];
        double[] open = new double[n];
        double[] volume = new double[n];
        for (int i = 0; i < n; i++) {
            DailyBar b = bars.get(i);
            close[i] = b.close();
            high[i] = b.high_();
            low[i] = b.low_();
            open[i] = b.open_();
            volume[i] = b.volume();
        }

        // ---------- 趋势 ----------
        double[] ma5 = TaLib.sma(close, 5);
        double[] ma10 = TaLib.sma(close, 10);
        double[] ma20 = TaLib.sma(close, 20);
        double[] ma60 = TaLib.sma(close, 60);
        double[] ma120 = TaLib.sma(close, 120);
        double[] ma250 = TaLib.sma(close, 250);
        double[] ema12 = TaLib.ema(close, 12);
        double[] ema50 = TaLib.ema(close, 50);
        MacdResult macd = TaLib.macd(close, 12, 26, 9);

        // ---------- 动量 ----------
        double[] rsi6 = TaLib.rsi(close, 6);
        double[] rsi12 = TaLib.rsi(close, 12);
        double[] rsi24 = TaLib.rsi(close, 24);
        double[] roc12 = TaLib.roc(close, 12);
        double[] cci20 = TaLib.cci(high, low, close, 20);
        double[] willR14 = TaLib.willR(high, low, close, 14);

        // ---------- 波动 ----------
        BollResult boll = TaLib.boll(close, 20, 2.0);
        double[] atr14 = TaLib.atr(high, low, close, 14);
        KdjResult kdj = TaLib.kdj(high, low, close, 9, 3);

        // ---------- 量价 ----------
        double[] volMa5 = TaLib.sma(volume, 5);
        double[] volMa20 = TaLib.sma(volume, 20);
        double[] obv = TaLib.obv(close, volume);
        double[] mfi14 = TaLib.mfi(high, low, close, volume, 14);

        // ---------- 带宽 & 量比 ----------
        double[] bandwidth = new double[n];
        double[] volRatio = new double[n];
        for (int i = 0; i < n; i++) {
            // 带宽 = (upper - lower) / mid，要求三者均有效且 mid != 0
            double bollUpper = boll.upper()[i];
            double bollMid = boll.mid()[i];
            double bollLower = boll.lower()[i];
            if (bollUpper > 0 && bollMid > 0 && bollLower > 0) {
                bandwidth[i] = (bollUpper - bollLower) / bollMid;
            } else {
                bandwidth[i] = Double.NaN;
            }
            // 量比 = 当日量 / 20 日均量，要求均量 > 0
            if (volMa20[i] > 0) {
                volRatio[i] = volume[i] / volMa20[i];
            } else {
                volRatio[i] = Double.NaN;
            }
        }

        List<FactorRow> rows = new ArrayList<>(n);
        for (int i = 0; i < n; i++) {
            DailyBar b = bars.get(i);
            FactorRow row = FactorRow.builder()
                    .symbol(b.getSymbol())
                    .tradeDate(b.getTradeDate())
                    .close(b.getClose())
                    // 趋势
                    .ma5(d(ma5[i])).ma10(d(ma10[i])).ma20(d(ma20[i]))
                    .ma60(d(ma60[i])).ma120(d(ma120[i])).ma250(d(ma250[i]))
                    .ema12(d(ema12[i])).ema50(d(ema50[i]))
                    .macdDiff(d(macd.diff()[i])).macdDea(d(macd.dea()[i])).macdHist(d(macd.hist()[i]))
                    // 动量
                    .rsi6(d(rsi6[i])).rsi12(d(rsi12[i])).rsi24(d(rsi24[i]))
                    .roc12(d(roc12[i])).cci20(d(cci20[i])).williamsR14(d(willR14[i]))
                    // 波动
                    .bollUpper(d(boll.upper()[i])).bollMid(d(boll.mid()[i])).bollLower(d(boll.lower()[i]))
                    .bollBandwidth(d(bandwidth[i]))
                    .atr14(d(atr14[i]))
                    .kdjK(d(kdj.k()[i])).kdjD(d(kdj.d()[i])).kdjJ(d(kdj.j()[i]))
                    // 量价
                    .volMa5(d(volMa5[i])).volMa20(d(volMa20[i])).volumeRatio(d(volRatio[i]))
                    .obv(d(obv[i])).mfi14(d(mfi14[i]))
                    .build();
            rows.add(row);
        }
        return rows;
    }

    private static BigDecimal d(double v) {
        return Double.isNaN(v) ? null : BigDecimal.valueOf(v);
    }
}
