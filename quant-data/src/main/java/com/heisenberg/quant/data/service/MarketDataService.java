package com.heisenberg.quant.data.service;

import com.heisenberg.quant.domain.model.DailyBar;

import java.time.LocalDate;
import java.util.List;

/**
 * 行情数据服务：从 Tushare / AKShare 拉日线并落库。
 */
public interface MarketDataService {

    /**
     * 拉取单只股票某段时间日线。
     */
    List<DailyBar> fetchDailyBars(String symbol, LocalDate start, LocalDate end);

    /**
     * 拉取某交易日全市场日线。
     */
    List<DailyBar> fetchDailyBars(LocalDate tradeDate);

    /**
     * 拉取并持久化。
     */
    int fetchAndSave(String symbol, LocalDate start, LocalDate end);
}
