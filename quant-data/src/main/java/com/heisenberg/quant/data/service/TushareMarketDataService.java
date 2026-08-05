package com.heisenberg.quant.data.service;

import com.heisenberg.quant.common.util.DateUtils;
import com.heisenberg.quant.data.client.TushareClient;
import com.heisenberg.quant.dao.entity.DailyBarDO;
import com.heisenberg.quant.dao.mapper.DailyBarMapper;
import com.heisenberg.quant.domain.model.DailyBar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * Tushare Pro 真实 HTTP 接入实现。
 *
 * 字段映射（daily 接口）：
 *   ts_code -> symbol（去掉 .SH/.SZ）；trade_date -> yyyyMMdd；
 *   open/high/low/close/vol/amount/pct_chg
 *
 * 限流：免费用户约 5 次/分钟，批量拉取时请在外层控制 QPS <= 1。
 */
@Service
public class TushareMarketDataService implements MarketDataService {

    private static final Logger log = LoggerFactory.getLogger(TushareMarketDataService.class);

    private final DailyBarMapper dailyBarMapper;
    private final TushareClient client;
    private final String token;

    public TushareMarketDataService(DailyBarMapper dailyBarMapper,
                                   @Value("${tushare.token:}") String token,
                                   @Value("${tushare.api-url:http://api.tushare.pro}") String apiUrl) {
        this.dailyBarMapper = dailyBarMapper;
        this.token = token;
        this.client = new TushareClient(token, apiUrl);
    }

    @Override
    public List<DailyBar> fetchDailyBars(String symbol, LocalDate start, LocalDate end) {
        if (!StringUtils.hasText(token)) {
            log.warn("Tushare token 未配置，返回空数据。");
            return Collections.emptyList();
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("ts_code", toTsCode(symbol));
        params.put("start_date", DateUtils.yyyymmdd(start));
        params.put("end_date", DateUtils.yyyymmdd(end));
        List<Map<String, Object>> rows = client.call("daily", params);
        return toBars(rows);
    }

    @Override
    public List<DailyBar> fetchDailyBars(LocalDate tradeDate) {
        if (!StringUtils.hasText(token)) {
            log.warn("Tushare token 未配置，返回空数据。");
            return Collections.emptyList();
        }
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("trade_date", DateUtils.yyyymmdd(tradeDate));
        List<Map<String, Object>> rows = client.call("daily", params);
        return toBars(rows);
    }

    @Override
    @Transactional
    public int fetchAndSave(String symbol, LocalDate start, LocalDate end) {
        List<DailyBar> bars = fetchDailyBars(symbol, start, end);
        int count = 0;
        for (DailyBar b : bars) {
            DailyBarDO d = toDO(b);
            // 简易幂等：先删后插（生产环境建议改 ON DUPLICATE KEY UPDATE）
            dailyBarMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DailyBarDO>()
                    .eq(DailyBarDO::getSymbol, symbol)
                    .eq(DailyBarDO::getTradeDate, b.getTradeDate()));
            dailyBarMapper.insert(d);
            count++;
        }
        log.info("[data] {} 写入 {} 条日线 {}", symbol, count, DateUtils.format(start) + "~" + DateUtils.format(end));
        return count;
    }

    // ---------- 映射 ----------

    private List<DailyBar> toBars(List<Map<String, Object>> rows) {
        List<DailyBar> bars = new ArrayList<>(rows.size());
        for (Map<String, Object> r : rows) {
            String ts = str(r.get("ts_code"));
            if (ts == null) continue;
            String symbol = ts.split("\\.")[0];
            DailyBar b = DailyBar.builder()
                    .symbol(symbol)
                    .tradeDate(parseYyyymmdd(str(r.get("trade_date"))))
                    .open(num(r.get("open")))
                    .high(num(r.get("high")))
                    .low(num(r.get("low")))
                    .close(num(r.get("close")))
                    .volume(parseLong(r.get("vol")))
                    .amount(num(r.get("amount")))
                    .pctChg(num(r.get("pct_chg")))
                    .adjFactor(BigDecimal.ONE)
                    .build();
            bars.add(b);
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

    private String toTsCode(String symbol) {
        if (symbol.contains(".")) return symbol;
        char first = symbol.charAt(0);
        return (first == '6' ? symbol + ".SH" : symbol + ".SZ");
    }

    private LocalDate parseYyyymmdd(String s) {
        if (s == null || s.length() != 8) return null;
        return LocalDate.parse(s, DateUtils.YYYYMMDD);
    }

    private BigDecimal num(Object v) {
        if (v == null) return null;
        try {
            return new BigDecimal(v.toString());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Long parseLong(Object v) {
        if (v == null) return null;
        try {
            return Long.parseLong(v.toString().split("\\.")[0]);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private String str(Object v) {
        return v == null ? null : v.toString();
    }
}
