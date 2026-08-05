package com.heisenberg.quant.data.crossmarket;

import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * 跨市场数据服务。
 *
 * 核心能力：
 *  1. 汇率转换（CNY / HKD / USD / GBP / JPY）
 *  2. 跨市场数据接入（港股 / 美股）
 *  3. 汇率对冲计算
 */
@Service
public class CrossMarketService {

    /** 汇率（对 CNY）。*/
    private final Map<CrossMarketSymbol.Currency, BigDecimal> fxRates = new HashMap<>();

    public CrossMarketService() {
        // 默认汇率（生产环境从接口拉取）
        fxRates.put(CrossMarketSymbol.Currency.CNY, BigDecimal.ONE);
        fxRates.put(CrossMarketSymbol.Currency.HKD, BigDecimal.valueOf(0.92));
        fxRates.put(CrossMarketSymbol.Currency.USD, BigDecimal.valueOf(7.20));
        fxRates.put(CrossMarketSymbol.Currency.GBP, BigDecimal.valueOf(9.10));
        fxRates.put(CrossMarketSymbol.Currency.JPY, BigDecimal.valueOf(0.048));
    }

    /**
     * 汇率转换。
     */
    public BigDecimal convert(BigDecimal amount, CrossMarketSymbol.Currency from, CrossMarketSymbol.Currency to) {
        BigDecimal fromRate = fxRates.getOrDefault(from, BigDecimal.ONE);
        BigDecimal toRate = fxRates.getOrDefault(to, BigDecimal.ONE);
        // amount * fromRate = CNY 价值，再 / toRate = 目标货币
        return amount.multiply(fromRate).divide(toRate, 4, RoundingMode.HALF_UP);
    }

    /**
     * 统一转换为 CNY。
     */
    public BigDecimal toCNY(BigDecimal amount, CrossMarketSymbol.Currency from) {
        return convert(amount, from, CrossMarketSymbol.Currency.CNY);
    }

    /**
     * 更新汇率。
     */
    public void updateRate(CrossMarketSymbol.Currency currency, BigDecimal rateToCNY) {
        fxRates.put(currency, rateToCNY);
    }

    /**
     * 汇率对冲计算。
     *
     * @param exposure    外汇敞口（原币）
     * @param currency    币种
     * @param hedgeRatio  对冲比例（0-1）
     * @return 对冲所需合约价值（CNY）
     */
    public BigDecimal hedgeAmount(BigDecimal exposure, CrossMarketSymbol.Currency currency, double hedgeRatio) {
        BigDecimal cnyValue = toCNY(exposure, currency);
        return cnyValue.multiply(BigDecimal.valueOf(hedgeRatio)).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * 跨市场相关性（简化：用预设值，生产环境从历史数据计算）。
     */
    public double crossMarketCorrelation(CrossMarketSymbol.Market a, CrossMarketSymbol.Market b) {
        if (a == b) return 1.0;
        if ((a == CrossMarketSymbol.Market.SH || a == CrossMarketSymbol.Market.SZ) && b == CrossMarketSymbol.Market.HK) return 0.6;
        if ((a == CrossMarketSymbol.Market.SH || a == CrossMarketSymbol.Market.SZ) && b == CrossMarketSymbol.Market.US) return 0.3;
        if (a == CrossMarketSymbol.Market.HK && b == CrossMarketSymbol.Market.US) return 0.5;
        return 0.2;
    }

    /**
     * 跨市场资产列表（示例）。
     */
    public List<CrossMarketSymbol> listAvailable() {
        return List.of(
                CrossMarketSymbol.us("AAPL", "苹果公司"),
                CrossMarketSymbol.us("MSFT", "微软"),
                CrossMarketSymbol.us("GOOGL", "谷歌"),
                CrossMarketSymbol.us("TSLA", "特斯拉"),
                CrossMarketSymbol.us("NVDA", "英伟达"),
                CrossMarketSymbol.hk("00700", "腾讯控股"),
                CrossMarketSymbol.hk("09988", "阿里巴巴"),
                CrossMarketSymbol.hk("03690", "美团"),
                CrossMarketSymbol.hk("01810", "小米集团")
        );
    }
}
