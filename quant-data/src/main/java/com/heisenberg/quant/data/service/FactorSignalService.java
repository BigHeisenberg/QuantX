package com.heisenberg.quant.data.service;

import com.heisenberg.quant.dao.entity.StockDO;
import com.heisenberg.quant.dao.mapper.StockMapper;
import com.heisenberg.quant.domain.model.DailyBar;
import com.heisenberg.quant.domain.model.FactorRow;
import com.heisenberg.quant.domain.model.Signal;
import com.heisenberg.quant.factor.engine.FactorEngine;
import com.heisenberg.quant.factor.engine.FactorPersistenceService;
import com.heisenberg.quant.strategy.signal.MultiFactorStrategy;
import com.heisenberg.quant.strategy.signal.SignalPersistenceService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 因子 + 信号一条龙：对标的池每只股票，
 * 拉历史日线 → 算因子 → 打分 → 写 t_factor / t_signal。
 */
@Service
public class FactorSignalService {

    private static final Logger log = LoggerFactory.getLogger(FactorSignalService.class);

    private final StockMapper stockMapper;
    private final MarketDataService marketDataService;
    private final FactorPersistenceService factorPersistence;
    private final SignalPersistenceService signalPersistence;
    private final MultiFactorStrategy strategy = MultiFactorStrategy.defaults();

    /** 计算因子所需历史长度（交易日）。*/
    private static final int HISTORY_DAYS = 300;

    public FactorSignalService(StockMapper stockMapper,
                               MarketDataService marketDataService,
                               FactorPersistenceService factorPersistence,
                               SignalPersistenceService signalPersistence) {
        this.stockMapper = stockMapper;
        this.marketDataService = marketDataService;
        this.factorPersistence = factorPersistence;
        this.signalPersistence = signalPersistence;
    }

    /**
     * 对指定指数成分股跑因子 + 信号。
     * @param indexCode 指数代码
     * @param end       截止日期（通常 = 今日）
     * @return 生成信号条数
     */
    public int run(String indexCode, LocalDate end) {
        List<StockDO> stocks = "all".equals(indexCode)
                ? stockMapper.selectList(new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<StockDO>()
                        .eq(StockDO::getStatus, 1))
                : stockMapper.selectByIndex(indexCode);

        LocalDate start = end.minusDays(HISTORY_DAYS * 2L);
        int factorCount = 0, signalCount = 0;

        for (StockDO s : stocks) {
            try {
                List<DailyBar> bars = marketDataService.fetchDailyBars(s.getSymbol(), start, end);
                if (bars.size() < 60) continue; // 数据不足跳过
                List<FactorRow> rows = FactorEngine.compute(bars);
                factorCount += factorPersistence.save(rows);

                // 仅对最新一天生成信号
                FactorRow latest = rows.get(rows.size() - 1);
                List<Signal> signals = strategy.generate(List.of(latest));
                signalCount += signalPersistence.save(signals);
            } catch (Exception e) {
                log.warn("[factor-signal] {} 处理失败: {}", s.getSymbol(), e.getMessage());
            }
        }
        log.info("[factor-signal] {} 完成，因子 {} 条，信号 {} 条", indexCode, factorCount, signalCount);
        return signalCount;
    }
}
