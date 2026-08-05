package com.heisenberg.quant.strategy.signal;

import com.heisenberg.quant.common.enums.SignalType;
import com.heisenberg.quant.common.constant.QuantConst;
import com.heisenberg.quant.domain.model.FactorRow;
import com.heisenberg.quant.domain.model.Signal;
import com.heisenberg.quant.strategy.scorer.FactorScorer;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * 多因子策略引擎：基于因子打分 + 阈值生成信号。
 *
 * 规则：
 *  - score > BUY_THRESHOLD  → BUY
 *  - score < SELL_THRESHOLD → SELL
 *  - 否则 HOLD
 *
 * 同时输出 reason（命中因子摘要），便于回测归因。
 */
public class MultiFactorStrategy {

    private final double wTrend, wMomentum, wVol, wVolume, wPattern, wFund;

    public MultiFactorStrategy(double wTrend, double wMomentum, double wVol,
                               double wVolume, double wPattern, double wFund) {
        this.wTrend = wTrend; this.wMomentum = wMomentum; this.wVol = wVol;
        this.wVolume = wVolume; this.wPattern = wPattern; this.wFund = wFund;
    }

    public static MultiFactorStrategy defaults() {
        return new MultiFactorStrategy(
                QuantConst.W_TREND, QuantConst.W_MOMENTUM, QuantConst.W_VOLATILITY,
                QuantConst.W_VOLUME, QuantConst.W_PATTERN, QuantConst.W_FUNDAMENTAL);
    }

    /**
     * 对单只股票按时间序列的因子打分，生成信号。
     */
    public List<Signal> generate(List<FactorRow> rows) {
        List<Signal> signals = new ArrayList<>(rows.size());
        for (FactorRow r : rows) {
            double score = FactorScorer.score(r, wTrend, wMomentum, wVol, wVolume, wPattern, wFund);
            SignalType type = score > QuantConst.BUY_THRESHOLD ? SignalType.BUY
                    : score < QuantConst.SELL_THRESHOLD ? SignalType.SELL
                    : SignalType.HOLD;
            Signal s = Signal.builder()
                    .symbol(r.getSymbol())
                    .tradeDate(r.getTradeDate())
                    .signalType(type.getCode())
                    .score(BigDecimal.valueOf(score).setScale(4, RoundingMode.HALF_UP))
                    .reason(String.format("score=%.3f %s", score, type))
                    .build();
            signals.add(s);
        }
        return signals;
    }

    /**
     * 对单日全市场因子池打分，返回买入候选（按 score 降序）。
     */
    public List<Signal> rank(List<FactorRow> rows) {
        List<Signal> list = generate(rows);
        list.removeIf(s -> s.getSignalType() == SignalType.HOLD.getCode());
        list.sort((a, b) -> b.getScore().compareTo(a.getScore()));
        return list;
    }
}
