package com.heisenberg.quant.data.realtime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Level-2 Tick 数据（快照）。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Tick {
    private String symbol;
    private LocalDateTime time;
    private BigDecimal lastPrice;
    private Long volume;
    private BigDecimal amount;

    // 五档盘口
    private BigDecimal ask1, ask2, ask3, ask4, ask5;
    private BigDecimal bid1, bid2, bid3, bid4, bid5;
    private Long askVol1, askVol2, askVol3, askVol4, askVol5;
    private Long bidVol1, bidVol2, bidVol3, bidVol4, bidVol5();

    /** 加权平均卖价。*/
    public double weightedAsk() {
        double sum = 0, w = 0;
        sum += w(ask1, askVol1); w += v(askVol1);
        sum += w(ask2, askVol2); w += v(askVol2);
        sum += w(ask3, askVol3); w += v(askVol3);
        sum += w(ask4, askVol4); w += v(askVol4);
        sum += w(ask5, askVol5); w += v(askVol5);
        return w == 0 ? 0 : sum / w;
    }

    /** 加权平均买价。*/
    public double weightedBid() {
        double sum = 0, w = 0;
        sum += w(bid1, bidVol1); w += v(bidVol1);
        sum += w(bid2, bidVol2); w += v(bidVol2);
        sum += w(bid3, bidVol3); w += v(bidVol3);
        sum += w(bid4, bidVol4); w += v(bidVol4);
        sum += w(bid5, bidVol5); w += v(bidVol5);
        return w == 0 ? 0 : sum / w;
    }

    /** 买卖价差。*/
    public double spread() {
        return ask1 == null || bid1 == null ? 0 : ask1.subtract(bid1).doubleValue();
    }

    private double w(BigDecimal p, Long v) { return (p == null ? 0 : p.doubleValue()) * (v == null ? 0 : v); }
    private double v(Long v) { return v == null ? 0 : v; }
}
