package com.heisenberg.quant.data.service;

import com.heisenberg.quant.data.client.EastMoneyClient;
import com.heisenberg.quant.dao.entity.DailyBarDO;
import com.heisenberg.quant.dao.mapper.DailyBarMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * 复权因子服务（东方财富版）。
 *
 * 东方财富接口不直接返回 adj_factor，而是通过对比不复权与后复权价格计算：
 *   adj_factor = 后复权收盘价 / 不复权收盘价
 *
 * 后复权价 = raw_price × (adj_factor / 最新日_adj_factor)
 * 前复权价 = raw_price × (adj_factor / 首日_adj_factor)
 */
@Service
public class AdjFactorService {

    private static final Logger log = LoggerFactory.getLogger(AdjFactorService.class);

    private final DailyBarMapper dailyBarMapper;
    private final EastMoneyClient client = new EastMoneyClient();

    public AdjFactorService(DailyBarMapper dailyBarMapper) {
        this.dailyBarMapper = dailyBarMapper;
    }

    /**
     * 拉取单只股票的复权因子并更新 t_daily_bar.adj_factor。
     *
     * 通过对比不复权(fqt=0)与后复权(fqt=2)价格计算复权因子。
     */
    public int syncAdjFactor(String symbol) {
        // 获取不复权数据（原始价格）
        List<List<String>> rawRows = client.fetchDailyBars(symbol, 1000, 0);
        // 获取后复权数据
        List<List<String>> adjRows = client.fetchDailyBars(symbol, 1000, 2);

        // 以后复权数据建立日期->价格的映射
        Map<String, BigDecimal> adjMap = new HashMap<>();
        for (List<String> r : adjRows) {
            if (r.size() < 6) continue;
            try {
                String date = r.get(0);
                BigDecimal adjClose = new BigDecimal(r.get(2)); // 收盘价在索引 2
                adjMap.put(date, adjClose);
            } catch (Exception ignored) {
            }
        }

        int count = 0;
        for (List<String> r : rawRows) {
            if (r.size() < 6) continue;
            try {
                String dateStr = r.get(0);
                BigDecimal rawClose = new BigDecimal(r.get(2));
                BigDecimal adjClose = adjMap.get(dateStr);

                if (adjClose == null || rawClose.compareTo(BigDecimal.ZERO) == 0) continue;

                // 复权因子 = 后复权价 / 原价
                BigDecimal adjFactor = adjClose.divide(rawClose, 6, RoundingMode.HALF_UP);

                LocalDate date = LocalDate.parse(dateStr);
                DailyBarDO exist = dailyBarMapper.selectOne(
                        new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<DailyBarDO>()
                                .eq(DailyBarDO::getSymbol, symbol)
                                .eq(DailyBarDO::getTradeDate, date));
                if (exist != null) {
                    exist.setAdjFactor(adjFactor);
                    dailyBarMapper.updateById(exist);
                    count++;
                }
            } catch (Exception e) {
                log.warn("[adj] 解析行失败 {}: {}", symbol, r);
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
}
