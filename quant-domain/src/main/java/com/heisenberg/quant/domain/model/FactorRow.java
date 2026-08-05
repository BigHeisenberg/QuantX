package com.heisenberg.quant.domain.model;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 单只股票在某一交易日的全部因子值。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FactorRow {
    private String symbol;
    private LocalDate tradeDate;

    // 价格代理（收盘价），方便策略直接引用
    private BigDecimal close;

    // 别名兼容：getCloseProxy() 返回 close
    public BigDecimal getCloseProxy() { return close; }
    // 趋势
    private BigDecimal ma5, ma10, ma20, ma60, ma120, ma250;
    private BigDecimal macdDiff, macdDea, macdHist;
    private BigDecimal ema12, ema50;

    // 动量
    private BigDecimal rsi6, rsi12, rsi24;
    private BigDecimal roc12;
    private BigDecimal cci20;
    private BigDecimal williamsR14;

    // 波动
    private BigDecimal bollUpper, bollMid, bollLower, bollBandwidth;
    private BigDecimal atr14;
    private BigDecimal kdjK, kdjD, kdjJ;

    // 量价
    private BigDecimal volMa5, volMa20, volumeRatio;
    private BigDecimal obv;
    private BigDecimal mfi14;

    // 综合打分
    private BigDecimal score;
}
