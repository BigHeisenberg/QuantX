package com.heisenberg.quant.risk;

import com.heisenberg.quant.domain.model.StrategyConfig;
import com.heisenberg.quant.portfolio.Account;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.Map;

/**
 * 风控：止损 / 止盈 / 移动止盈 / 时间止损 / 仓位上限。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RiskManager {

    private final StrategyConfig config;

    /** 单只最高买入价（用于移动止盈）。*/
    private final Map<String, BigDecimal> highWaterMark = new HashMap<>();

    /**
     * 判断是否应该强制卖出（止损 / 移动止盈 / 时间止损）。
     */
    public boolean shouldForceSell(Account.Position pos, BigDecimal currentPrice, int holdingDays) {
        if (pos == null || pos.getVolume() <= 0) return false;
        if (pos.getAvgCost().compareTo(BigDecimal.ZERO) == 0) return false;

        // 固定止损
        BigDecimal pnlPct = currentPrice.subtract(pos.getAvgCost())
                .divide(pos.getAvgCost(), 6, RoundingMode.HALF_UP);
        if (pnlPct.doubleValue() <= config.getStopLoss()) return true;

        // 移动止盈：浮盈 > takeProfit 后，回撤 trailingDrawdown
        BigDecimal hwm = highWaterMark.getOrDefault(pos.getSymbol(), pos.getAvgCost());
        if (currentPrice.compareTo(hwm) > 0) {
            highWaterMark.put(pos.getSymbol(), currentPrice);
            hwm = currentPrice;
        }
        BigDecimal peakReturn = hwm.subtract(pos.getAvgCost()).divide(pos.getAvgCost(), 6, RoundingMode.HALF_UP);
        if (peakReturn.doubleValue() >= config.getTakeProfit()) {
            BigDecimal drawdown = hwm.subtract(currentPrice).divide(hwm, 6, RoundingMode.HALF_UP);
            if (drawdown.doubleValue() >= config.getTrailingDrawdown()) return true;
        }

        // 时间止损
        if (holdingDays >= config.getTimeStop()) return true;

        return false;
    }

    /**
     * 计算单只股票最大可买数量（受单股上限 + 现金约束）。
     */
    public int maxBuyVolume(String symbol, BigDecimal price, BigDecimal equity, BigDecimal availableCash) {
        BigDecimal maxByWeight = equity.multiply(BigDecimal.valueOf(config.getMaxSingleWeight()));
        int volByWeight = maxByWeight.divide(price, 0, RoundingMode.FLOOR).intValue();
        int volByCash = availableCash.divide(price, 0, RoundingMode.FLOOR).intValue();
        return Math.max(0, Math.min(volByWeight, volByCash));
    }

    public void reset() {
        highWaterMark.clear();
    }
}
