package com.heisenberg.quant.data.crossmarket;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 跨市场标的。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CrossMarketSymbol {

    public enum Market {
        SH,         // 上海
        SZ,         // 深圳
        BJ,         // 北京
        HK,         // 港股
        US,         // 美股
        UK          // 英国
    }

    public enum Currency {
        CNY, HKD, USD, GBP, JPY
    }

    private String symbol;          // 原始代码
    private String universalSymbol; // 统一代码（如 HK.00700 / US.AAPL）
    private Market market;
    private Currency currency;
    private String name;
    private String sector;
    private String industry;
    private double lotSize;         // 每手数量
    private double tickSize;        // 最小变动价位

    public static String toUniversal(Market market, String symbol) {
        return market.name() + "." + symbol;
    }

    public static CrossMarketSymbol hk(String symbol, String name) {
        return CrossMarketSymbol.builder().symbol(symbol).universalSymbol("HK." + symbol)
                .market(Market.HK).currency(Currency.HKD).name(name).lotSize(100).tickSize(0.01).build();
    }

    public static CrossMarketSymbol us(String symbol, String name) {
        return CrossMarketSymbol.builder().symbol(symbol).universalSymbol("US." + symbol)
                .market(Market.US).currency(Currency.USD).name(name).lotSize(1).tickSize(0.01).build();
    }
}
