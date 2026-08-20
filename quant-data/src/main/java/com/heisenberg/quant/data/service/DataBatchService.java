package com.heisenberg.quant.data.service;

import com.heisenberg.quant.dao.entity.StockDO;
import com.heisenberg.quant.dao.mapper.StockMapper;
import com.heisenberg.quant.domain.model.DailyBar;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * 全市场日线批量拉取。
 *
 * 限流策略：免费用户约 5 次/分钟，这里默认每只股票请求间隔 1.5s。
 * 支持按指数成分股筛选标的池；失败自动跳过并记录。
 */
@Service
public class DataBatchService {

    private static final Logger log = LoggerFactory.getLogger(DataBatchService.class);

    private final StockMapper stockMapper;
    private final MarketDataService marketDataService;

    /** 请求间隔毫秒（默认 2000ms，东方财富限流 QPS <= 2）。*/
    @Value("${eastmoney.request-interval-ms:2000}")
    private long intervalMs;

    public DataBatchService(StockMapper stockMapper, MarketDataService marketDataService) {
        this.stockMapper = stockMapper;
        this.marketDataService = marketDataService;
    }

    /**
     * 批量拉取标的池日线。
     * @param indexCode  指数代码（hs300 / zz500 / zz1000 / all）
     * @param start      开始日期
     * @param end        结束日期
     * @return 写入总条数
     */
    public int batchFetch(String indexCode, LocalDate start, LocalDate end) {
        List<StockDO> stocks = "all".equals(indexCode)
                ? stockMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StockDO>()
                        .eq(StockDO::getStatus, 1))
                : stockMapper.selectByIndex(indexCode);

        if (stocks == null || stocks.isEmpty()) {
            log.warn("[batch] 标的池为空：{}", indexCode);
            return 0;
        }
        log.info("[batch] 开始拉取 {} 只股票，区间 {} ~ {}, 预计耗时约 {}s",
                stocks.size(), start, end, stocks.size() * intervalMs / 1000);

        int total = 0, fail = 0;
        for (int i = 0; i < stocks.size(); i++) {
            StockDO s = stocks.get(i);
            try {
                total += marketDataService.fetchAndSave(s.getSymbol(), start, end);
                if ((i + 1) % 10 == 0 || i == stocks.size() - 1) {
                    log.info("[batch] 进度 {}/{}", i + 1, stocks.size());
                }
                sleep(intervalMs);
            } catch (Exception e) {
                fail++;
                log.warn("[batch] {} 拉取失败: {}", s.getSymbol(), e.getMessage());
                sleep(intervalMs * 2L);
            }
        }
        log.info("[batch] 完成，写入 {} 条，失败 {} 只", total, fail);
        return total;
    }

    /**
     * 拉取最近 N 个交易日的全市场日线（用于日终增量更新）。
     */
    public int batchFetchRecent(String indexCode, int recentDays) {
        LocalDate end = LocalDate.now();
        // 多取一些天数确保覆盖 N 个交易日（含周末节假日）
        LocalDate start = end.minusDays(recentDays * 2L + 30);
        return batchFetch(indexCode, start, end);
    }

    private void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
