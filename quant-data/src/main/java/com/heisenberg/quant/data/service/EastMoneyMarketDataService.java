package com.heisenberg.quant.data.service;

import com.heisenberg.quant.data.client.EastMoneyClient;
import com.heisenberg.quant.dao.entity.DailyBarDO;
import com.heisenberg.quant.dao.mapper.DailyBarMapper;
import com.heisenberg.quant.domain.model.DailyBar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * 东方财富数据源实现。
 *
 * 替换 Tushare，使用东方财富公开接口拉取行情数据。
 * 优势：免费、无需注册 token、数据质量与 Tushare 基本一致。
 * 限制：QPS <= 2，避免被封 IP。
 */
@Service
public class EastMoneyMarketDataService implements MarketDataService {

    private static final Logger log = LoggerFactory.getLogger(EastMoneyMarketDataService.class);

    private final DailyBarMapper dailyBarMapper;
    private final EastMoneyClient client = new EastMoneyClient();

    public EastMoneyMarketDataService(DailyBarMapper dailyBarMapper) {
        this.dailyBarMapper = dailyBarMapper;
    }

    @Override
    public List<DailyBar> fetchDailyBars(String symbol, LocalDate start, LocalDate end) {
        // 东方财富接口按条数拉取，需估算条数（交易日约为日历日的 70%）
        long days = java.time.temporal.ChronoUnit.DAYS.between(start, end);
        int limit = Math.min(1000, (int) (days * 2 + 50));

        List<List<String>> rows = client.fetchDailyBars(symbol, limit, 0);
        return toBars(rows, symbol, start, end);
    }

    @Override
    public List<DailyBar> fetchDailyBars(LocalDate tradeDate) {
        // 全市场日线：东方财富不支持按日期拉全市场，退化为按股票拉取
        // 生产环境应从 t_stock 表遍历标的池逐只拉取
        log.warn("[eastmoney] fetchDailyBars(tradeDate) 不支持全市场拉取，返回空");
        return Collections.emptyList();
    }

    @Override
    @Transactional
    public int fetchAndSave(String symbol, LocalDate start, LocalDate end) {
        List<DailyBar> bars = fetchDailyBars(symbol, start, end);
        int count = 0;
        for (DailyBar b : bars) {
            DailyBarDO d = toDO(b);
            // 幂等：先删后插
            dailyBarMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DailyBarDO>()
                    .eq(DailyBarDO::getSymbol, symbol)
                    .eq(DailyBarDO::getTradeDate, b.getTradeDate()));
            dailyBarMapper.insert(d);
            count++;
        }
        log.info("[eastmoney] {} 写入 {} 条日线 {}", symbol, count, start + "~" + end);
        return count;
    }

    // ---------- 映射 ----------

    private List<DailyBar> toBars(List<List<String>> rows, String symbol, LocalDate start, LocalDate end) {
        List<DailyBar> bars = new ArrayList<>(rows.size());
        for (List<String> r : rows) {
            if (r.size() < 6) continue;
            try {
                LocalDate date = LocalDate.parse(r.get(0));
                if (date.isBefore(start) || date.isAfter(end)) continue;
                DailyBar b = DailyBar.builder()
                        .symbol(symbol)
                        .tradeDate(date)
                        .open(num(r.get(1)))
                        .close(num(r.get(2)))
                        .high(num(r.get(3)))
                        .low(num(r.get(4)))
                        .volume(parseLong(r.get(5)))
                        .amount(r.size() > 6 ? num(r.get(6)) : null)
                        .pctChg(r.size() > 8 ? num(r.get(8)) : null)
                        .adjFactor(BigDecimal.ONE)
                        .build();
                bars.add(b);
            } catch (Exception e) {
                log.warn("[eastmoney] 解析行失败 {}: {}", symbol, r);
            }
        }
        return bars;
    }

    private DailyBarDO toDO(DailyBar b) {
        DailyBarDO d = new DailyBarDO();
        d.setSymbol(b.getSymbol());
        d.setTradeDate(b.getTradeDate());
        d.setOpen(b.getOpen());
        d.setHigh(b.getHigh());
        d.setLow(b.getLow());
        d.setClose(b.getClose());
        d.setVolume(b.getVolume());
        d.setAmount(b.getAmount());
        d.setPctChg(b.getPctChg());
        d.setAdjFactor(b.getAdjFactor() == null ? BigDecimal.ONE : b.getAdjFactor());
        return d;
    }

    private BigDecimal num(String v) {
        if (v == null || v.isEmpty() || "--".equals(v) || "null".equals(v)) return null;
        try {
            return new BigDecimal(v);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Long parseLong(String v) {
        if (v == null || v.isEmpty() || "--".equals(v)) return null;
        try {
            return Double.valueOf(v).longValue();
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
