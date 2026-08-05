package com.heisenberg.quant.data.service;

import com.heisenberg.quant.data.client.TushareClient;
import com.heisenberg.quant.dao.entity.DailyBarDO;
import com.heisenberg.quant.dao.mapper.DailyBarMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * 复权因子服务。
 *
 * Tushare daily_basic 接口返回 adj_factor，按 trade_date 升序。
 * 本服务缓存并对外提供"指定日期的复权因子"查询。
 *
 * 后复权价 = raw_price × (adj_factor / 最新日_adj_factor)
 * 前复权价 = raw_price × (adj_factor / 首日_adj_factor)
 */
@Service
public class AdjFactorService {

    private static final Logger log = LoggerFactory.getLogger(AdjFactorService.class);

    private final DailyBarMapper dailyBarMapper;
    private final TushareClient client;
    private final String token;

    public AdjFactorService(DailyBarMapper dailyBarMapper,
                           @Value("${tushare.token:}") String token,
                           @Value("${tushare.api-url:http://api.tushare.pro}") String apiUrl) {
        this.dailyBarMapper = dailyBarMapper;
        this.token = token;
        this.client = new TushareClient(token, apiUrl);
    }

    /**
     * 拉取单只股票的复权因子并更新 t_daily_bar.adj_factor。
     */
    public int syncAdjFactor(String symbol) {
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("ts_code", toTsCode(symbol));
        params.put("fields", "trade_date,adj_factor");
        List<Map<String, Object>> rows = client.call("daily_basic", params);
        int count = 0;
        for (Map<String, Object> r : rows) {
            String dateStr = r.get("trade_date") == null ? null : r.get("trade_date").toString();
            BigDecimal adj = r.get("adj_factor") == null ? null : new BigDecimal(r.get("adj_factor").toString());
            if (dateStr == null || adj == null) continue;
            LocalDate date = LocalDate.parse(dateStr, com.heisenberg.quant.common.util.DateUtils.YYYYMMDD);
            // 更新对应日线的 adj_factor
            DailyBarDO exist = dailyBarMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DailyBarDO>()
                            .eq(DailyBarDO::getSymbol, symbol)
                            .eq(DailyBarDO::getTradeDate, date));
            if (exist != null) {
                exist.setAdjFactor(adj);
                dailyBarMapper.updateById(exist);
                count++;
            }
        }
        log.info("[adj] {} 同步复权因子 {} 条", symbol, count);
        return count;
    }

    /**
     * 获取指定日期的复权因子（未命中返回 1.0）。
     */
    public BigDecimal getAdjFactor(String symbol, LocalDate date) {
        DailyBarDO d = dailyBarMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DailyBarDO>()
                        .eq(DailyBarDO::getSymbol, symbol)
                        .eq(DailyBarDO::getTradeDate, date));
        return d == null || d.getAdjFactor() == null ? BigDecimal.ONE : d.getAdjFactor();
    }

    private String toTsCode(String symbol) {
        if (symbol.contains(".")) return symbol;
        return (symbol.charAt(0) == '6' ? symbol + ".SH" : symbol + ".SZ");
    }
}
