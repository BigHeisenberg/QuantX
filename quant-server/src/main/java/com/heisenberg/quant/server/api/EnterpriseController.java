package com.heisenberg.quant.server.api;

import com.heisenberg.quant.report.compliance.ComplianceAudit;
import com.heisenberg.quant.report.compliance.ComplianceService;
import com.heisenberg.quant.report.compliance.TradeReport;
import com.heisenberg.quant.report.mobile.MobileAlert;
import com.heisenberg.quant.report.mobile.MobileMonitorService;
import com.heisenberg.quant.strategy.store.StrategyStore;
import com.heisenberg.quant.strategy.store.StrategyVersion;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * 监管报送 / 策略商店 / 移动端 API。
 */
@RestController
@RequestMapping("/api")
public class EnterpriseController {

    @Autowired
    private ComplianceService complianceService;

    @Autowired
    private StrategyStore strategyStore;

    @Autowired
    private MobileMonitorService mobileMonitor;

    // ---------- 监管报送 ----------

    /**
     * 生成交易报告（演示）。
     * POST /api/compliance/report?period=DAILY&start=2024-01-01&end=2024-12-31
     */
    @PostMapping("/compliance/report")
    public TradeReport report(@RequestParam TradeReport.Period period,
                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                              @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        // 演示：用空记录（生产环境从 t_bt_order 加载）
        return complianceService.generateTradeReport(period, start, end, List.of());
    }

    /**
     * 合规审计。
     * POST /api/compliance/audit
     */
    @PostMapping("/compliance/audit")
    public ComplianceAudit audit() {
        // 演示：用空记录（生产环境从 t_bt_order 加载）
        return complianceService.audit(List.of(), Map.of());
    }

    // ---------- 策略商店 ----------

    /**
     * 创建策略版本。
     * POST /api/strategies/create?name=多因子&version=1.0&desc=xxx&author=heisenberg
     */
    @PostMapping("/strategies/create")
    public Map<String, Object> createStrategy(@RequestParam String name,
                                              @RequestParam String version,
                                              @RequestParam String desc,
                                              @RequestParam String author) {
        StrategyVersion sv = strategyStore.create(name, version, desc, author, Map.of());
        return Map.of("code", 0, "strategyId", sv.getStrategyId());
    }

    /**
     * 更新回测结果。
     * POST /api/strategies/backtest?id=xxx&sharpe=1.5&return=0.2&drawdown=0.1&period=2020-2024
     */
    @PostMapping("/strategies/backtest")
    public Map<String, Object> updateBacktest(@RequestParam String id,
                                              @RequestParam double sharpe,
                                              @RequestParam double ret,
                                              @RequestParam double drawdown,
                                              @RequestParam String period) {
        strategyStore.updateBacktest(id, sharpe, ret, drawdown, period);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 部署策略。
     * POST /api/strategies/deploy?id=xxx
     */
    @PostMapping("/strategies/deploy")
    public Map<String, Object> deploy(@RequestParam String id) {
        strategyStore.deploy(id);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 策略列表。
     * GET /api/strategies
     */
    @GetMapping("/strategies")
    public List<StrategyVersion> strategies() {
        return strategyStore.listAll();
    }

    /**
     * 策略对比。
     * POST /api/strategies/compare
     * body: ["id1","id2","id3"]
     */
    @PostMapping("/strategies/compare")
    public Map<String, Object> compare(@RequestBody List<String> ids) {
        return strategyStore.compare(ids.toArray(new String[0]));
    }

    /**
     * 推荐策略。
     * GET /api/strategies/recommend?topN=5
     */
    @GetMapping("/strategies/recommend")
    public List<StrategyVersion> recommend(@RequestParam(defaultValue = "5") int topN) {
        return strategyStore.recommend(topN);
    }

    // ---------- 移动端 ----------

    /**
     * 注册推送目标。
     * POST /api/mobile/register?target=user-token
     */
    @PostMapping("/mobile/register")
    public Map<String, Object> register(@RequestParam String target) {
        mobileMonitor.registerTarget(target);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 发送告警。
     * POST /api/mobile/alert?channel=PUSH&priority=HIGH&title=xxx&content=xxx&symbol=600519
     */
    @PostMapping("/mobile/alert")
    public Map<String, Object> alert(@RequestParam MobileAlert.Channel channel,
                                     @RequestParam MobileAlert.Priority priority,
                                     @RequestParam String title,
                                     @RequestParam String content,
                                     @RequestParam String symbol) {
        MobileAlert a = mobileMonitor.sendAlert(channel, priority, title, content, symbol);
        return Map.of("code", 0, "alertId", a == null ? "" : a.getAlertId());
    }

    /**
     * 发送紧急告警。
     * POST /api/mobile/urgent?title=xxx&content=xxx&symbol=600519
     */
    @PostMapping("/mobile/urgent")
    public Map<String, Object> urgent(@RequestParam String title,
                                      @RequestParam String content,
                                      @RequestParam String symbol) {
        mobileMonitor.sendUrgent(title, content, symbol);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 确认告警。
     * POST /api/mobile/ack?alertId=xxx
     */
    @PostMapping("/mobile/ack")
    public Map<String, Object> ack(@RequestParam String alertId) {
        mobileMonitor.acknowledge(alertId);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 未确认告警列表。
     * GET /api/mobile/alerts
     */
    @GetMapping("/mobile/alerts")
    public List<MobileAlert> alerts() {
        return mobileMonitor.listUnacknowledged();
    }

    /**
     * 静默标的。
     * POST /api/mobile/mute?symbol=600519
     */
    @PostMapping("/mobile/mute")
    public Map<String, Object> mute(@RequestParam String symbol) {
        mobileMonitor.mute(symbol);
        return Map.of("code", 0, "message", "ok");
    }
}
