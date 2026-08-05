package com.heisenberg.quant.server.api;

import com.heisenberg.quant.data.crossmarket.CrossMarketService;
import com.heisenberg.quant.data.crossmarket.CrossMarketSymbol;
import com.heisenberg.quant.factor.sentiment.NewsEvent;
import com.heisenberg.quant.factor.sentiment.SentimentService;
import com.heisenberg.quant.strategy.advisor.InvestorProfile;
import com.heisenberg.quant.strategy.advisor.RoboAdvisorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 智能投顾 / 舆情分析 / 跨市场 API。
 */
@RestController
@RequestMapping("/api/extension")
public class ExtensionController {

    @Autowired
    private RoboAdvisorService roboAdvisor;

    @Autowired
    private SentimentService sentimentService;

    @Autowired
    private CrossMarketService crossMarketService;

    // ---------- 智能投顾 ----------

    /**
     * 风险测评。
     * POST /api/extension/advisor/assess?score=55
     */
    @PostMapping("/advisor/assess")
    public Map<String, Object> assess(@RequestParam int score) {
        InvestorProfile profile = InvestorProfile.builder()
                .score(score)
                .maxAcceptableDrawdown(0.05 + (100 - score) * 0.002)
                .targetReturn(0.03 + score * 0.002)
                .build();
        // 简化：根据分数推断风险等级
        InvestorProfile.RiskLevel level = score < 20 ? InvestorProfile.RiskLevel.CONSERVATIVE
                : score < 40 ? InvestorProfile.RiskLevel.MODERATELY_CONSERVATIVE
                : score < 60 ? InvestorProfile.RiskLevel.BALANCED
                : score < 80 ? InvestorProfile.RiskLevel.MODERATELY_AGGRESSIVE
                : InvestorProfile.RiskLevel.AGGRESSIVE;
        profile.setRiskLevel(level);
        Map<String, Double> allocation = roboAdvisor.recommendAllocation(profile);
        return Map.of("code", 0, "data", Map.of("riskLevel", level, "allocation", allocation));
    }

    /**
     * 推荐资产配置金额。
     * POST /api/extension/advisor/allocate?score=55&totalAmount=1000000
     */
    @PostMapping("/advisor/allocate")
    public Map<String, Object> allocate(@RequestParam int score, @RequestParam double totalAmount) {
        InvestorProfile profile = InvestorProfile.builder().score(score)
                .riskLevel(InvestorProfile.RiskLevel.BALANCED).build();
        Map<String, BigDecimal> amounts = roboAdvisor.recommendAllocationAmount(profile, BigDecimal.valueOf(totalAmount));
        return Map.of("code", 0, "data", amounts);
    }

    /**
     * 再平衡检测。
     * POST /api/extension/advisor/rebalance?threshold=0.05
     */
    @PostMapping("/advisor/rebalance")
    public Map<String, Object> rebalance(@RequestParam double threshold) {
        Map<String, Double> current = Map.of("stock", 0.65, "bond", 0.25, "money_fund", 0.10);
        Map<String, Double> target = Map.of("stock", 0.60, "bond", 0.30, "money_fund", 0.10);
        Map<String, Double> adj = roboAdvisor.rebalance(current, target, threshold);
        return Map.of("code", 0, "data", Map.of("adjustments", adj, "shouldRebalance", !adj.isEmpty()));
    }

    /**
     * 定投计划。
     * POST /api/extension/advisor/dca?monthlyAmount=5000&months=12
     */
    @PostMapping("/advisor/dca")
    public Map<String, Object> dca(@RequestParam double monthlyAmount, @RequestParam int months) {
        Map<String, Double> weights = Map.of("stock", 0.60, "bond", 0.30, "money_fund", 0.10);
        List<Map<String, BigDecimal>> plan = roboAdvisor.dcaPlan(BigDecimal.valueOf(monthlyAmount), weights, months);
        return Map.of("code", 0, "data", plan);
    }

    // ---------- 舆情分析 ----------

    /**
     * 新闻情感分析。
     * POST /api/extension/sentiment/analyze?symbol=600519&title=公司业绩超预期&source=东财
     */
    @PostMapping("/sentiment/analyze")
    public NewsEvent analyze(@RequestParam String symbol,
                             @RequestParam String title,
                             @RequestParam String source) {
        return sentimentService.analyze(symbol, title, source);
    }

    /**
     * 情感因子。
     * GET /api/extension/sentiment/factor?symbol=600519&days=30
     */
    @GetMapping("/sentiment/factor")
    public Map<String, Object> sentimentFactor(@RequestParam String symbol, @RequestParam(defaultValue = "30") int days) {
        double factor = sentimentService.sentimentFactor(symbol, days);
        String signal = sentimentService.eventSignal(symbol);
        return Map.of("code", 0, "data", Map.of("sentimentFactor", factor, "signal", signal));
    }

    /**
     * 事件驱动信号。
     * GET /api/extension/sentiment/signal?symbol=600519
     */
    @GetMapping("/sentiment/signal")
    public Map<String, Object> signal(@RequestParam String symbol) {
        return Map.of("code", 0, "data", Map.of("signal", sentimentService.eventSignal(symbol)));
    }

    // ---------- 跨市场 ----------

    /**
     * 汇率转换。
     * POST /api/extension/fx/convert?amount=1000&from=USD&to=CNY
     */
    @PostMapping("/fx/convert")
    public Map<String, Object> convert(@RequestParam double amount,
                                       @RequestParam CrossMarketSymbol.Currency from,
                                       @RequestParam CrossMarketSymbol.Currency to) {
        BigDecimal result = crossMarketService.convert(BigDecimal.valueOf(amount), from, to);
        return Map.of("code", 0, "data", result);
    }

    /**
     * 汇率对冲。
     * POST /api/extension/fx/hedge?exposure=100000&currency=USD&hedgeRatio=0.8
     */
    @PostMapping("/fx/hedge")
    public Map<String, Object> hedge(@RequestParam double exposure,
                                     @RequestParam CrossMarketSymbol.Currency currency,
                                     @RequestParam double hedgeRatio) {
        BigDecimal hedge = crossMarketService.hedgeAmount(BigDecimal.valueOf(exposure), currency, hedgeRatio);
        return Map.of("code", 0, "data", Map.of("hedgeAmountCNY", hedge));
    }

    /**
     * 跨市场资产列表。
     * GET /api/extension/crossmarket/symbols
     */
    @GetMapping("/crossmarket/symbols")
    public List<CrossMarketSymbol> symbols() {
        return crossMarketService.listAvailable();
    }

    /**
     * 跨市场相关性。
     * GET /api/extension/crossmarket/correlation?a=SH&b=HK
     */
    @GetMapping("/crossmarket/correlation")
    public Map<String, Object> correlation(@RequestParam CrossMarketSymbol.Market a, @RequestParam CrossMarketSymbol.Market b) {
        return Map.of("code", 0, "data", Map.of("correlation", crossMarketService.crossMarketCorrelation(a, b)));
    }
}
