package com.heisenberg.quant.server.api;

import com.heisenberg.quant.data.service.AdjFactorService;
import com.heisenberg.quant.data.service.DataBatchService;
import com.heisenberg.quant.data.service.UniverseService;
import com.heisenberg.quant.strategy.signal.FactorSignalService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Map;

/**
 * 数据 / 标的池 / 因子 / 信号 API。
 */
@Tag(name = "数据管理", description = "标的池同步、行情数据、因子信号")
@RestController
@RequestMapping("/api/data")
public class DataController {

    @Autowired
    private UniverseService universeService;

    @Autowired
    private DataBatchService dataBatchService;

    @Autowired
    private FactorSignalService factorSignalService;

    @Autowired
    private AdjFactorService adjFactorService;

    /** 健康检查。*/
    @Operation(summary = "健康检查")
    @GetMapping("/ping")
    public String ping() {
        return "quant-data alive " + LocalDate.now();
    }

    /**
     * 同步股票基础信息。
     * POST /api/data/sync-stock-basic
     */
    @Operation(summary = "同步 A 股基础信息")
    @PostMapping("/sync-stock-basic")
    public Map<String, Object> syncStockBasic() {
        int n = universeService.syncStockBasic();
        return Map.of("code", 0, "message", "ok", "count", n);
    }

    /**
     * 同步指数成分股。
     * POST /api/data/sync-index?indexCode=hs300&tsCode=399300.SZ
     */
    @Operation(summary = "同步指数成分股")
    @PostMapping("/sync-index")
    public Map<String, Object> syncIndex(
            @Parameter(description = "指数代码") @RequestParam String indexCode,
            @Parameter(description = "指数代码（如 399300.SZ）") @RequestParam String tsCode) {
        int n = universeService.syncIndexWeight(indexCode, tsCode);
        return Map.of("code", 0, "message", "ok", "count", n);
    }

    /**
     * 批量拉取日线。
     * POST /api/data/batch?indexCode=hs300&start=2020-01-01&end=2024-12-31
     */
    @Operation(summary = "批量拉取日线")
    @PostMapping("/batch")
    public Map<String, Object> batch(
            @Parameter(description = "指数代码") @RequestParam(defaultValue = "hs300") String indexCode,
            @Parameter(description = "开始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @Parameter(description = "结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        int n = dataBatchService.batchFetch(indexCode, start, end);
        return Map.of("code", 0, "message", "ok", "count", n);
    }

    /**
     * 拉取最近 N 日日线。
     * POST /api/data/batch-recent?indexCode=hs300&recentDays=60
     */
    @Operation(summary = "拉取最近 N 日日线")
    @PostMapping("/batch-recent")
    public Map<String, Object> batchRecent(
            @Parameter(description = "指数代码") @RequestParam(defaultValue = "hs300") String indexCode,
            @Parameter(description = "最近天数") @RequestParam(defaultValue = "60") int recentDays) {
        int n = dataBatchService.batchFetchRecent(indexCode, recentDays);
        return Map.of("code", 0, "message", "ok", "count", n);
    }

    /**
     * 跑因子 + 信号。
     * POST /api/data/factor-signal?indexCode=hs300&end=2024-12-31
     */
    @Operation(summary = "跑因子 + 信号")
    @PostMapping("/factor-signal")
    public Map<String, Object> factorSignal(
            @Parameter(description = "指数代码") @RequestParam(defaultValue = "hs300") String indexCode,
            @Parameter(description = "截止日期") @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        if (end == null) end = LocalDate.now();
        int n = factorSignalService.run(indexCode, end);
        return Map.of("code", 0, "message", "ok", "signalCount", n);
    }

    /**
     * 同步复权因子。
     * POST /api/data/sync-adj?symbol=600519
     */
    @Operation(summary = "同步复权因子")
    @PostMapping("/sync-adj")
    public Map<String, Object> syncAdj(
            @Parameter(description = "股票代码") @RequestParam String symbol) {
        int n = adjFactorService.syncAdjFactor(symbol);
        return Map.of("code", 0, "message", "ok", "count", n);
    }
}
