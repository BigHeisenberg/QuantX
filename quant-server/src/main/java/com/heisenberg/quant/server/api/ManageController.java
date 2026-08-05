package com.heisenberg.quant.server.api;

import com.heisenberg.quant.factor.registry.FactorRegistry;
import com.heisenberg.quant.portfolio.account.MultiAccountManager;
import com.heisenberg.quant.portfolio.account.TradingAccount;
import com.heisenberg.quant.report.dashboard.DashboardGenerator;
import com.heisenberg.quant.risk.realtime.RealtimeRiskEngine;
import com.heisenberg.quant.risk.realtime.RiskEvent;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.util.*;

/**
 * 风控 / Dashboard / 多账户 API。
 */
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
    @PostMapping("/risk/init")
    public Map<String, Object> initRisk(@RequestParam double equity) {
        riskEngine.initEquity(BigDecimal.valueOf(equity));
        return Map.of("code", 0, "message", "ok");
    }

    /**
     * 推送价格，触发异常检测。
     * POST /api/manage/risk/price?symbol=600519&price=100&volume=1000
     */
    @PostMapping("/risk/price")
    public Map<String, Object> onPrice(@RequestParam String symbol,
                                       @RequestParam double price,
                                       @RequestParam long volume) {
        riskEngine.onPrice(symbol, BigDecimal.valueOf(price), volume);
        return Map.of("code", 0, "halted", riskEngine.isTradingHalted());
    }

    /**
     * 推送权益，触发熔断检测。
     * POST /api/manage/risk/equity?equity=950000
     */
    @PostMapping("/risk/equity")
    public Map<String, Object> onEquity(@RequestParam double equity) {
        riskEngine.onEquity(BigDecimal.valueOf(equity));
        return Map.of("code", 0, "halted", riskEngine.isTradingHalted());
    }

    /**
     * 下单前仓位检查。
     * POST /api/manage/risk/check?symbol=600519&weight=0.08&industry=白酒
     */
    @PostMapping("/risk/check")
    public Map<String, Object> check(@RequestParam String symbol,
                                     @RequestParam double weight,
                                     @RequestParam(required = false) String industry) {
        boolean ok = riskEngine.checkPositionLimit(symbol, BigDecimal.valueOf(weight), industry);
        return Map.of("code", 0, "pass", ok, "halted", riskEngine.isTradingHalted());
    }

    /**
     * 交易熔断状态。
     * GET /api/manage/risk/status
     */
    @GetMapping("/risk/status")
    public Map<String, Object> riskStatus() {
        return Map.of("code", 0, "halted", riskEngine.isTradingHalted());
    }

    // ---------- Dashboard ----------

    /**
     * 生成因子可视化 Dashboard。
     * POST /api/manage/dashboard/generate
     */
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
    @PostMapping("/accounts/create")
    public Map<String, Object> createAccount(@RequestParam String name,
                                             @RequestParam TradingAccount.Type type,
                                             @RequestParam double initialCapital,
                                             @RequestParam(defaultValue = "0.10") double maxSingleWeight,
                                             @RequestParam(defaultValue = "0.05") double maxDrawdown,
                                             @RequestParam(defaultValue = "8") int maxPositions) {
        TradingAccount acc = accountManager.createAccount(name, type,
                BigDecimal.valueOf(initialCapital), maxSingleWeight, maxDrawdown, maxPositions);
        return Map.of("code", 0, "accountId", acc.getAccountId());
    }

    /**
     * 账户列表。
     * GET /api/manage/accounts
     */
    @GetMapping("/accounts")
    public List<TradingAccount> accounts() {
        return accountManager.listAll();
    }

    /**
     * 账户汇总。
     * GET /api/manage/accounts/summary
     */
    @GetMapping("/accounts/summary")
    public MultiAccountManager.AccountSummary summary() {
        return accountManager.summarize();
    }

    /**
     * 账户详情。
     * GET /api/manage/accounts/{id}
     */
    @GetMapping("/accounts/{id}")
    public Map<String, Object> detail(@PathVariable String id) {
        return accountManager.detail(id);
    }

    /**
     * 资金分配（等权）。
     * POST /api/manage/accounts/allocate?totalAmount=5000000
     */
    @PostMapping("/accounts/allocate")
    public Map<String, Object> allocate(@RequestParam double totalAmount) {
        Map<String, BigDecimal> alloc = accountManager.allocateEqual(BigDecimal.valueOf(totalAmount));
        return Map.of("code", 0, "allocation", alloc);
    }
}
