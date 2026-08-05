package com.heisenberg.quant.factor.engine;

import com.heisenberg.quant.domain.enums.AdjustType;
import com.heisenberg.quant.domain.model.DailyBar;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 复权价格转换工具。
 *
 * 后复权（BACKWARD）：raw_price × (adj / latest_adj) —— 最新日价格不变，历史调高/调低
 * 前复权（FORWARD）：raw_price × (adj / first_adj)  —— 首日价格不变，最新调高/调低
 *
 * @param baseAdj 基准复权因子（后复权 = 最新日复权因子；前复权 = 首发日复权因子）
 */
public final class AdjPriceConverter {

    private AdjPriceConverter() {}

    /**
     * 把一组日线转换为指定复权类型。
     *
     * @param bars    原始日线（需含 adjFactor）
     * @param type    复权类型
     * @return        新列表（不修改原对象）
     */
    public static List<DailyBar> convert(List<DailyBar> bars, AdjustType type) {
        if (bars == null || bars.isEmpty() || type == null || type == AdjustType.NONE) {
            return bars;
        }
        BigDecimal baseAdj = baseAdj(bars, type);
        if (baseAdj == null || baseAdj.compareTo(BigDecimal.ZERO) == 0) {
            return bars;
        }

        List<DailyBar> result = new java.util.ArrayList<>(bars.size());
        for (DailyBar b : bars) {
            BigDecimal adj = b.getAdjFactor() == null ? BigDecimal.ONE : b.getAdjFactor();
            BigDecimal ratio = adj.divide(baseAdj, 8, RoundingMode.HALF_UP);
            DailyBar converted = DailyBar.builder()
                    .symbol(b.getSymbol())
                    .tradeDate(b.getTradeDate())
                    .open(mul(b.getOpen(), ratio))
                    .high(mul(b.getHigh(), ratio))
                    .low(mul(b.getLow(), ratio))
                    .close(mul(b.getClose(), ratio))
                    .volume(b.getVolume())
                    .amount(b.getAmount())
                    .pctChg(b.getPctChg())
                    .adjFactor(adj)
                    .build();
            result.add(converted);
        }
        return result;
    }

    private static BigDecimal baseAdj(List<DailyBar> bars, AdjustType type) {
        if (type == AdjustType.BACKWARD) {
            // 最新日复权因子
            for (int i = bars.size() - 1; i >= 0; i--) {
                BigDecimal a = bars.get(i).getAdjFactor();
                if (a != null) return a;
            }
        } else {
            // 首发日复权因子
            for (DailyBar b : bars) {
                if (b.getAdjFactor() != null) return b.getAdjFactor();
            }
        }
        return BigDecimal.ONE;
    }

    private static BigDecimal mul(BigDecimal price, BigDecimal ratio) {
        if (price == null) return null;
        return price.multiply(ratio).setScale(4, RoundingMode.HALF_UP);
    }
}
