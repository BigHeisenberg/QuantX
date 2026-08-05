package com.heisenberg.quant.server.api;

import com.heisenberg.quant.report.compliance.ComplianceAudit;
import com.heisenberg.quant.report.compliance.ComplianceService;
import com.heisenberg.quant.report.compliance.TradeReport;
import com.heisenberg.quant.report.mobile.MobileAlert;
import com.heisenberg.quant.report.mobile.MobileMonitorService;
import com.heisenberg.quant.strategy.store.StrategyStore;
import com.heisenberg.quant.strategy.store.StrategyVersion;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/**
 * 监管报送 / 策略商店 / 移动端 API。
 */
@Tag(name = "合规与策略商店", description = "监管报送、合规审计、策略商店、移动端告警")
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
    @Operation(summary = "生成交易报告", description = "按周期生成交易报告，用于监管报送")
    @PostMapping("/compliance/report")
    public TradeReport report(@Parameter(description = "报告周期：DAILY / WEEKLY / MONTHLY") @RequestParam TradeReport.Period period,
                              @Parameter(description = "起始日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
                              @Parameter(description = "结束日期") @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        // 演示：用空记录（生产环境从 t_bt_order 加载）
        return complianceService.generateTradeReport(period, start, end, List.of());
    }

    /**
     * 合规审计。
     * POST /api/compliance/audit
     */
    @Operation(summary = "合规审计", description = "执行合规审计，返回审计结果")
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
    @Operation(summary = "创建策略版本", description = "在策略商店中创建新的策略版本")
    @PostMapping("/strategies/create")
    public Map<String, Object> createStrategy(@Parameter(description = "策略名称") @RequestParam String name,
                                              @Parameter(description = "版本号，如 1.0") @RequestParam String version,
                                              @Parameter(description = "策略描述") @RequestParam String desc,
                                              @Parameter(description = "作者") @RequestParam String author) {
        StrategyVersion sv = strategyStore.create(name, version, desc, author, Map.of());
        return Map.of("code", 0, "strategyId", sv.getStrategyId());
    }

    /**
     * 更新回测结果。
     * POST /api/strategies/backtest?id=xxx&sharpe=1.5&return=0.2&drawdown=0.1&period=2020-2024
     */
    @Operation(summary = "更新回测结果", description = "更新策略的回测绩效指标")
    @PostMapping("/strategies/backtest")
    public Map<String, Object> updateBacktest(@Parameter(description = "策略 ID") @RequestParam String id,
                                              @Parameter(description = "夏普比率") @RequestParam double sharpe,
                                              @Parameter(description = "累计收益") @RequestParam double ret,
                                              @Parameter(description = "最大回撤") @RequestParam double drawdown,
                                              @Parameter(description = "回测区间") @RequestParam String period) {
        strategyStore.updateBacktest(id, sharpe, ret, drawdown, period);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 部署策略。
     * POST /api/strategies/deploy?id=xxx
     */
    @Operation(summary = "部署策略", description = "将策略部署上线")
    @PostMapping("/strategies/deploy")
    public Map<String, Object> deploy(@Parameter(description = "策略 ID") @RequestParam String id) {
        strategyStore.deploy(id);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 策略列表。
     * GET /api/strategies
     */
    @Operation(summary = "策略列表", description = "查询策略商店中的所有策略")
    @GetMapping("/strategies")
    public List<StrategyVersion> strategies() {
        return strategyStore.listAll();
    }

    /**
     * 策略对比。
     * POST /api/strategies/compare
     * body: ["id1","id2","id3"]
     */
    @Operation(summary = "策略对比", description = "对比多个策略的绩效指标")
    @PostMapping("/strategies/compare")
    public Map<String, Object> compare(@io.swagger.v3.oas.annotations.parameters.RequestBody(description = "待对比的策略 ID 列表") @RequestBody List<String> ids) {
        return strategyStore.compare(ids.toArray(new String[0]));
    }

    /**
     * 推荐策略。
     * GET /api/strategies/recommend?topN=5
     */
    @Operation(summary = "推荐策略", description = "按综合评分推荐 TOP N 个策略")
    @GetMapping("/strategies/recommend")
    public List<StrategyVersion> recommend(@Parameter(description = "推荐数量") @RequestParam(defaultValue = "5") int topN) {
        return strategyStore.recommend(topN);
    }

    // ---------- 移动端 ----------

    /**
     * 注册推送目标。
     * POST /api/mobile/register?target=user-token
     */
    @Operation(summary = "注册推送目标", description = "注册移动端推送目标 Token")
    @PostMapping("/mobile/register")
    public Map<String, Object> register(@Parameter(description = "推送目标 Token") @RequestParam String target) {
        mobileMonitor.registerTarget(target);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 发送告警。
     * POST /api/mobile/alert?channel=PUSH&priority=HIGH&title=xxx&content=xxx&symbol=600519
     */
    @Operation(summary = "发送告警", description = "通过指定渠道发送告警通知")
    @PostMapping("/mobile/alert")
    public Map<String, Object> alert(@Parameter(description = "推送渠道") @RequestParam MobileAlert.Channel channel,
                                     @Parameter(description = "优先级：LOW / MEDIUM / HIGH / CRITICAL") @RequestParam MobileAlert.Priority priority,
                                     @Parameter(description = "告警标题") @RequestParam String title,
                                     @Parameter(description = "告警内容") @RequestParam String content,
                                     @Parameter(description = "关联标的代码") @RequestParam String symbol) {
        MobileAlert a = mobileMonitor.sendAlert(channel, priority, title, content, symbol);
        return Map.of("code", 0, "alertId", a == null ? "" : a.getAlertId());
    }

    /**
     * 发送紧急告警。
     * POST /api/mobile/urgent?title=xxx&content=xxx&symbol=600519
     */
    @Operation(summary = "发送紧急告警", description = "发送最高优先级的紧急告警")
    @PostMapping("/mobile/urgent")
    public Map<String, Object> urgent(@Parameter(description = "告警标题") @RequestParam String title,
                                      @Parameter(description = "告警内容") @RequestParam String content,
                                      @Parameter(description = "关联标的代码") @RequestParam String symbol) {
        mobileMonitor.sendUrgent(title, content, symbol);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 确认告警。
     * POST /api/mobile/ack?alertId=xxx
     */
    @Operation(summary = "确认告警", description = "确认已处理指定告警")
    @PostMapping("/mobile/ack")
    public Map<String, Object> ack(@Parameter(description = "告警 ID") @RequestParam String alertId) {
        mobileMonitor.acknowledge(alertId);
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 未确认告警列表。
     * GET /api/mobile/alerts
     */
    @Operation(summary = "未确认告警列表", description = "查询所有未确认的告警")
    @GetMapping("/mobile/alerts")
    public List<MobileAlert> alerts() {
        return mobileMonitor.listUnacknowledged();
    }

    /**
     * 静默标的。
     * POST /api/mobile/mute?symbol=600519
     */
    @Operation(summary = "静默标的", description = "对指定标的静默告警推送")
    @PostMapping("/mobile/mute")
    public Map<String, Object> mute(@Parameter(description = "标的代码") @RequestParam String symbol) {
        mobileMonitor.mute(symbol);
        return Map.of("code", 0, "message", "ok");
    }
}
