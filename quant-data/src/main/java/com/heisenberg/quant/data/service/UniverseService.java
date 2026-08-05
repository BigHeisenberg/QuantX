package com.heisenberg.quant.data.service;

import com.heisenberg.quant.common.util.DateUtils;
import com.heisenberg.quant.data.client.TushareClient;
import com.heisenberg.quant.dao.entity.StockDO;
import com.heisenberg.quant.dao.mapper.StockMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/**
 * 标的池初始化：从 Tushare 拉股票基础信息并写入 t_stock。
 */
@Service
public class UniverseService {

    private static final Logger log = LoggerFactory.getLogger(UniverseService.class);

    private final StockMapper stockMapper;
    private final TushareClient client;

    public UniverseService(StockMapper stockMapper,
                           @Value("${tushare.token:}") String token,
                           @Value("${tushare.api-url:http://api.tushare.pro}") String apiUrl) {
        this.stockMapper = stockMapper;
        this.client = new TushareClient(token, apiUrl);
    }

    /**
     * 拉取 A 股基础信息，写入 / 更新 t_stock。
     * @return 写入条数
     */
    @Transactional
    public int syncStockBasic() {
        List<Map<String, Object>> rows = client.call("stock_basic",
                Map.of("list_status", "L", "fields", "ts_code,symbol,name,industry,list_date"));
        int count = 0;
        for (Map<String, Object> r : rows) {
            String symbol = str(r.get("symbol"));
            if (symbol == null) continue;
            StockDO s = new StockDO();
            s.setSymbol(symbol);
            s.setExchange(exchangeOf(str(r.get("ts_code"))));
            s.setName(str(r.get("name")));
            s.setIndustry(str(r.get("industry")));
            s.setListDate(parseDate(str(r.get("list_date"))));
            s.setStatus(1);

            // 简易 upsert：symbol 唯一键，存在则更新
            StockDO exist = stockMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StockDO>()
                            .eq(StockDO::getSymbol, symbol));
            if (exist == null) {
                stockMapper.insert(s);
            } else {
                s.setId(exist.getId());
                stockMapper.updateById(s);
            }
            count++;
        }
        log.info("[universe] 同步股票基础信息 {} 条", count);
        return count;
    }

    /**
     * 按指数代码同步成分股到 t_stock.index_code（沪深 300 / 中证 500 / 中证 1000）。
     * 指数代码：hs300=399300.SZ，zz500=399905.SZ，zz1000=399852.SZ（实际用 Tushare index_weight）。
     */
    @Transactional
    public int syncIndexWeight(String indexCode, String tsCode) {
        List<Map<String, Object>> rows = client.call("index_weight",
                Map.of("index_code", tsCode, "trade_date", DateUtils.yyyymmdd(LocalDate.now())));
        int count = 0;
        for (Map<String, Object> r : rows) {
            String con = str(r.get("con_code"));
            if (con == null) continue;
            String symbol = con.split("\\.")[0];
            StockDO exist = stockMapper.selectOne(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StockDO>()
                            .eq(StockDO::getSymbol, symbol));
            if (exist != null) {
                exist.setIndexCode(indexCode);
                stockMapper.updateById(exist);
                count++;
            }
        }
        log.info("[universe] {} 同步成分股 {} 条", indexCode, count);
        return count;
    }

    private String exchangeOf(String tsCode) {
        if (tsCode == null) return null;
        int dot = tsCode.lastIndexOf('.');
        return dot < 0 ? null : tsCode.substring(dot + 1);
    }

    private LocalDate parseDate(String s) {
        if (s == null || s.length() != 8) return null;
        return LocalDate.parse(s, DateUtils.YYYYMMDD);
    }

    private String str(Object v) {
        return v == null ? null : v.toString();
    }
}
