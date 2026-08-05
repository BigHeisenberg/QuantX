package com.heisenberg.quant.data.realtime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * 盘口微观结构特征。
 *
 * 用于短线策略 / 高频因子：
 *  - VWAP：成交量加权均价
 *  - OFI（Order Flow Imbalance）：订单流失衡
 *  - 买卖压力比
 *  - 价差比率
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MicroStructureFeatures {
    private String symbol;
    private double vwap;
    private double ofi;             // 订单流失衡
    private double bidAskRatio;     // 买卖量比
    private double spreadPct;       // 价差百分比
    private double pressureBuy;     // 买压
    private double pressureSell;    // 卖压
    private double avgTradeSize;    // 平均单笔成交量

    /**
     * 从 Tick 序列计算特征。
     */
    public static MicroStructureFeatures compute(String symbol, List<Tick> ticks) {
        if (ticks == null || ticks.isEmpty()) {
            return new MicroStructureFeatures(symbol, 0, 0, 0, 0, 0, 0, 0);
        }

        double sumPV = 0, sumV = 0;
        double ofiAcc = 0;
        double bidVol = 0, askVol = 0;
        double sumSpread = 0;
        long totalVol = 0;

        Tick prev = null;
        for (Tick t : ticks) {
            double p = t.getLastPrice() == null ? 0 : t.getLastPrice().doubleValue();
            long vol = t.getVolume() == null ? 0 : t.getVolume();
            sumPV += p * vol;
            sumV += vol;
            totalVol += vol;

            // OFI：主动买量 - 主动卖量（用价格变动方向近似）
            if (prev != null) {
                double dp = p - (prev.getLastPrice() == null ? 0 : prev.getLastPrice().doubleValue());
                if (dp > 0) ofiAcc += vol;
                else if (dp < 0) ofiAcc -= vol;
            }

            bidVol += v(t.getBidVol1()) + v(t.getBidVol2()) + v(t.getBidVol3());
            askVol += v(t.getAskVol1()) + v(t.getAskVol2()) + v(t.getAskVol3());

            double mid = midPrice(t);
            if (mid > 0) sumSpread += t.spread() / mid;

            prev = t;
        }

        double vwap = sumV == 0 ? 0 : sumPV / sumV;
        double ratio = askVol == 0 ? 0 : bidVol / askVol;
        double avgSize = ticks.isEmpty() ? 0 : (double) totalVol / ticks.size();

        return MicroStructureFeatures.builder()
                .symbol(symbol)
                .vwap(vwap)
                .ofi(ofiAcc)
                .bidAskRatio(ratio)
                .spreadPct(ticks.isEmpty() ? 0 : sumSpread / ticks.size())
                .pressureBuy(bidVol)
                .pressureSell(askVol)
                .avgTradeSize(avgSize)
                .build();
    }

    private static double midPrice(Tick t) {
        if (t.getAsk1() == null || t.getBid1() == null) return 0;
        return (t.getAsk1().doubleValue() + t.getBid1().doubleValue()) / 2;
    }

    private static double v(Long vol) { return vol == null ? 0 : vol; }
}
