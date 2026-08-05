package com.heisenberg.quant.portfolio;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

/**
 * 回测账户：现金 + 持仓 + 净值。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Account {
    private BigDecimal cash;
    private BigDecimal initialCapital;
    @Builder.Default
    private Map<String, Position> positions = new HashMap<>();

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Position {
        private String symbol;
        private int volume;
        private BigDecimal avgCost;
    }

    public static Account of(BigDecimal initialCapital) {
        return Account.builder()
                .cash(initialCapital)
                .initialCapital(initialCapital)
                .positions(new HashMap<>())
                .build();
    }

    /**
     * 持仓市值（按当前价）。
     */
    public BigDecimal marketValue(Map<String, BigDecimal> priceMap) {
        BigDecimal mv = BigDecimal.ZERO;
        for (Map.Entry<String, Position> e : positions.entrySet()) {
            BigDecimal price = priceMap.getOrDefault(e.getKey(), BigDecimal.ZERO);
            mv = mv.add(price.multiply(BigDecimal.valueOf(e.getValue().getVolume())));
        }
        return mv;
    }

    public BigDecimal equity(Map<String, BigDecimal> priceMap) {
        return cash.add(marketValue(priceMap));
    }

    public void applyBuy(String symbol, int volume, BigDecimal price, BigDecimal cost) {
        cash = cash.subtract(cost);
        Position p = positions.getOrDefault(symbol, Position.builder().symbol(symbol).volume(0).avgCost(BigDecimal.ZERO).build());
        BigDecimal totalCost = p.getAvgCost().multiply(BigDecimal.valueOf(p.getVolume()))
                .add(price.multiply(BigDecimal.valueOf(volume)));
        int totalVol = p.getVolume() + volume;
        p.setVolume(totalVol);
        p.setAvgCost(totalVol == 0 ? BigDecimal.ZERO : totalCost.divide(BigDecimal.valueOf(totalVol), 6, RoundingMode.HALF_UP));
        positions.put(symbol, p);
    }

    public void applySell(String symbol, int volume, BigDecimal price, BigDecimal proceeds) {
        cash = cash.add(proceeds);
        Position p = positions.get(symbol);
        if (p != null) {
            p.setVolume(p.getVolume() - volume);
            if (p.getVolume() <= 0) positions.remove(symbol);
        }
    }
}
