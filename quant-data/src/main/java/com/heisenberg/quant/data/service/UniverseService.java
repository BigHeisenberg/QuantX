package com.heisenberg.quant.data.service;

import com.heisenberg.quant.data.client.EastMoneyClient;
import com.heisenberg.quant.dao.entity.StockDO;
import com.heisenberg.quant.dao.mapper.StockMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.*;

/**
 * 标的池初始化：从东方财富拉股票基础信息并写入 t_stock。
 */
@Service
public class UniverseService {

    private static final Logger log = LoggerFactory.getLogger(UniverseService.class);

    private final StockMapper stockMapper;
    private final EastMoneyClient client = new EastMoneyClient();

    public UniverseService(StockMapper stockMapper) {
        this.stockMapper = stockMapper;
    }

    /**
     * 拉取 A 股基础信息，写入 / 更新 t_stock。
     * @return 写入条数
     */
    @Transactional
    public int syncStockBasic() {
        int pageSize = 5000;
        int page = 1;
        int total = 0;
        while (true) {
            List<List<String>> rows = client.fetchStockList(page, pageSize);
            if (rows.isEmpty()) break;

            for (List<String> r : rows) {
                if (r.size() < 2) continue;
                String symbol = r.get(0);
                String name = r.get(1);
                if (symbol == null || symbol.length() != 6) continue;

                StockDO s = new StockDO();
                s.setSymbol(symbol);
                s.setExchange(symbol.charAt(0) == '6' ? "SH" : "SZ");
                s.setName(name);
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
                total++;
            }
            if (rows.size() < pageSize) break;
            page++;
        }
        log.info("[universe] 同步股票基础信息 {} 条", total);
        return total;
    }

    /**
     * 按指数代码同步成分股到 t_stock.index_code（沪深 300 / 中证 500 / 中证 1000）。
     * 注：东方财富无直接成分股接口，此方法暂保留为空实现。
     */
    @Transactional
    public int syncIndexWeight(String indexCode, String tsCode) {
        log.warn("[universe] 东方财富暂不支持成分股同步，请手动维护 index_code");
        return 0;
    }
}
