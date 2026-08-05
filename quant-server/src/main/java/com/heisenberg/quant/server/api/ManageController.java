package com.heisenberg.quant.server.api;

import com.heisenberg.quant.factor.registry.FactorRegistry;
import com.heisenberg.quant.portfolio.account.MultiAccountManager;
import com.heisenberg.quant.portfolio.account.TradingAccount;
import com.heisenberg.quant.report.dashboard.DashboardGenerator;
import com.heisenberg.quant.risk.realtime.RealtimeRiskEngine;
import com.heisenberg.quant.risk.realtime.RiskEvent;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.*;

/**
 * 风控 / Dashboard / 多账户 API。
 */
@Tag(name = "风控与账户管理", description = "实时风控、因子可视化 Dashboard、多账户管理")
@RestController
@RequestMapping("/api/manage")
public class ManageController {

    @Autowired
    private RealtimeRiskEngine riskEngine;

    @Autowired
    private DashboardGenerator dashboardGenerator;

    @Autowired
    private MultiAccountManager accountManager;

    @Value("${quant.report-dir:./reports}")
    private String reportDir;

    // ---------- 实时风控 ----------

    /**
     * 初始化账户权益。
     * POST /api/manage/risk/init?equity=1000000
     */
    @Operation(summary = "初始化账户权益", description = "初始化实时风控引擎的账户权益基准")
    @PostMapping("/risk/init")
    public Map<String, Object> initRisk(@Parameter(description = "初始权益金额") @RequestParam double equity) {
        riskEngine.initEquity(BigDecimal.valueOf(equity));
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 推送价格，触发异常检测。
     * POST /api/manage/risk/price?symbol=600519&price=100&volume=1000
     */
    @Operation(summary = "推送价格", description = "推送实时价格，触发价格异常检测")
    @PostMapping("/risk/price")
    public Map<String, Object> onPrice(@Parameter(description = "标的代码") @RequestParam String symbol,
                                       @Parameter(description = "当前价格") @RequestParam double price,
                                       @Parameter(description = "成交量") @RequestParam long volume) {
        riskEngine.onPrice(symbol, BigDecimal.valueOf(price), volume);
        return Map.of("code", 0, "halted", riskEngine.isTradingHalted());
    }

    /**
     * 推送权益，触发熔断检测。
     * POST /api/manage/risk/equity?equity=950000
     */
    @Operation(summary = "推送权益", description = "推送当前权益，触发熔断检测")
    @PostMapping("/risk/equity")
    public Map<String, Object> onEquity(@Parameter(description = "当前权益金额") @RequestParam double equity) {
        riskEngine.onEquity(BigDecimal.valueOf(equity));
        return Map.of("code", 0, "halted", riskEngine.isTradingHalted());
    }

    /**
     * 下单前仓位检查。
     * POST /api/manage/risk/check?symbol=600519&weight=0.08&industry=白酒
     */
    @Operation(summary = "下单前仓位检查", description = "下单前校验单标的仓位与行业集中度是否超限")
    @PostMapping("/risk/check")
    public Map<String, Object> check(@Parameter(description = "标的代码") @RequestParam String symbol,
                                     @Parameter(description = "计划持仓权重") @RequestParam double weight,
                                     @Parameter(description = "所属行业") @RequestParam(required = false) String industry) {
        boolean ok = riskEngine.checkPositionLimit(symbol, BigDecimal.valueOf(weight), industry);
        return Map.of("code", 0, "pass", ok, "halted", riskEngine.isTradingHalted());
    }

    /**
     * 交易熔断状态。
     * GET /api/manage/risk/status
     */
    @Operation(summary = "交易熔断状态", description = "查询当前交易是否处于熔断状态")
    @GetMapping("/risk/status")
    public Map<String, Object> riskStatus() {
        return Map.of("code", 0, "halted", riskEngine.isTradingHalted());
    }

    // ---------- Dashboard ----------

    /**
     * 生成因子可视化 Dashboard。
     * POST /api/manage/dashboard/generate
     */
    @Operation(summary = "生成 Dashboard", description = "生成因子可视化 Dashboard 报表")
    @PostMapping("/dashboard/generate")
    public Map<String, Object> generateDashboard() throws Exception {
        Path p = dashboardGenerator.generate(Path.of(reportDir));
        return Map.of("code", 0, "dashboard", p.toAbsolutePath().toString());
    }

    // ---------- 多账户管理 ----------

    /**
     * 创建账户。
     * POST /api/manage/accounts/create?name=模拟盘1&type=MOCK&initialCapital=1000000
     */
    @Operation(summary = "创建账户", description = "创建新的交易账户（实盘或模拟盘）")
    @PostMapping("/accounts/create")
    public Map<String, Object> createAccount(@Parameter(description = "账户名称") @RequestParam String name,
                                             @Parameter(description = "账户类型：MOCK 或 LIVE") @RequestParam TradingAccount.Type type,
                                             @Parameter(description = "初始资金") @RequestParam double initialCapital,
                                             @Parameter(description = "单标的最大权重") @RequestParam(defaultValue = "0.10") double maxSingleWeight,
                                             @Parameter(description = "最大回撤限制") @RequestParam(defaultValue = "0.05") double maxDrawdown,
                                             @Parameter(description = "最大持仓数") @RequestParam(defaultValue = "8") int maxPositions) {
        TradingAccount acc = accountManager.createAccount(name, type,
                BigDecimal.valueOf(initialCapital), maxSingleWeight, maxDrawdown, maxPositions);
        return Map.of("code", 0, "accountId", acc.getAccountId());
    }

    /**
     * 账户列表。
     * GET /api/manage/accounts
     */
    @Operation(summary = "账户列表", description = "查询所有交易账户")
    @GetMapping("/accounts")
    public List<TradingAccount> accounts() {
        return accountManager.listAll();
    }

    /**
     * 账户汇总。
     * GET /api/manage/accounts/summary
     */
    @Operation(summary = "账户汇总", description = "查询多账户整体汇总信息")
    @GetMapping("/accounts/summary")
    public MultiAccountManager.AccountSummary summary() {
        return accountManager.summarize();
    }

    /**
     * 账户详情。
     * GET /api/manage/accounts/{id}
     */
    @Operation(summary = "账户详情", description = "查询指定账户的详细信息")
    @GetMapping("/accounts/{id}")
    public Map<String, Object> detail(@Parameter(description = "账户 ID") @PathVariable String id) {
        return accountManager.detail(id);
    }

    /**
     * 资金分配（等权）。
     * POST /api/manage/accounts/allocate?totalAmount=5000000
     */
    @Operation(summary = "等权资金分配", description = "将总资金按等权方式分配到各账户")
    @PostMapping("/accounts/allocate")
    public Map<String, Object> allocate(@Parameter(description = "待分配总金额") @RequestParam double totalAmount) {
        Map<String, BigDecimal> alloc = accountManager.allocateEqual(BigDecimal.valueOf(totalAmount));
        return Map.of("code", 0, "allocation", alloc);
    }
}
