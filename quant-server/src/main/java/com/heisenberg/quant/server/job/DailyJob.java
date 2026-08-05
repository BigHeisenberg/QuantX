package com.heisenberg.quant.server.job;

import com.heisenberg.quant.data.service.DataBatchService;
import com.heisenberg.quant.data.service.UniverseService;
import com.heisenberg.quant.strategy.signal.FactorSignalService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/**
 * 日终定时任务：
 *  - 15:30 拉最近 60 日日线（增量）
 *  - 15:45 跑因子 + 信号
 *
 * 注：实际生产建议用交易日历判断，这里简化用 MON-FRI。
 */
@Component
public class DailyJob {

    private static final Logger log = LoggerFactory.getLogger(DailyJob.class);

    @Autowired
    private DataBatchService dataBatchService;

    @Autowired
    private FactorSignalService factorSignalService;

    @Value("${strategy.universe:hs300}")
    private String universe;

    /**
     * 交易日 15:30 拉增量日线。
     */
    @Scheduled(cron = "0 30 15 * * MON-FRI")
    public void fetchRecent() {
        log.info("[job] 日终拉数启动 {}", LocalDate.now());
        int n = dataBatchService.batchFetchRecent(universe, 60);
        log.info("[job] 日终拉数完成，写入 {} 条", n);
    }

    /**
     * 交易日 15:45 跑因子 + 信号。
     */
    @Scheduled(cron = "0 45 15 * * MON-FRI")
    public void runFactorSignal() {
        log.info("[job] 因子信号启动 {}", LocalDate.now());
        int n = factorSignalService.run(universe, LocalDate.now());
        log.info("[job] 因子信号完成，生成 {} 条信号", n);
    }
}
