package com.heisenberg.quant.server.api;

import com.heisenberg.quant.data.crossmarket.CrossMarketService;
import com.heisenberg.quant.data.crossmarket.CrossMarketSymbol;
import com.heisenberg.quant.factor.sentiment.NewsEvent;
import com.heisenberg.quant.factor.sentiment.SentimentService;
import com.heisenberg.quant.strategy.advisor.InvestorProfile;
import com.heisenberg.quant.strategy.advisor.RoboAdvisorService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 智能投顾 / 舆情分析 / 跨市场 API。
 */
@Tag(name = "智能投顾与舆情", description = "智能投顾、舆情分析、跨市场行情")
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
    @Operation(summary = "风险测评", description = "根据测评得分评估投资者风险等级与推荐资产配置")
    @PostMapping("/advisor/assess")
    public Map<String, Object> assess(@Parameter(description = "风险测评得分（0-100）") @RequestParam int score) {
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
    @Operation(summary = "推荐资产配置金额", description = "根据风险等级推荐各类资产的配置金额")
    @PostMapping("/advisor/allocate")
    public Map<String, Object> allocate(@Parameter(description = "风险测评得分") @RequestParam int score, @Parameter(description = "可投资总金额") @RequestParam double totalAmount) {
        InvestorProfile profile = InvestorProfile.builder().score(score)
                .riskLevel(InvestorProfile.RiskLevel.BALANCED).build();
        Map<String, BigDecimal> amounts = roboAdvisor.recommendAllocationAmount(profile, BigDecimal.valueOf(totalAmount));
        return Map.of("code", 0, "data", amounts);
    }

    /**
     * 再平衡检测。
     * POST /api/extension/advisor/rebalance?threshold=0.05
     */
    @Operation(summary = "再平衡检测", description = "检测当前配置是否偏离目标，返回再平衡调整建议")
    @PostMapping("/advisor/rebalance")
    public Map<String, Object> rebalance(@Parameter(description = "偏离阈值，超过则触发再平衡") @RequestParam double threshold) {
        Map<String, Double> current = Map.of("stock", 0.65, "bond", 0.25, "money_fund", 0.10);
        Map<String, Double> target = Map.of("stock", 0.60, "bond", 0.30, "money_fund", 0.10);
        Map<String, Double> adj = roboAdvisor.rebalance(current, target, threshold);
        return Map.of("code", 0, "data", Map.of("adjustments", adj, "shouldRebalance", !adj.isEmpty()));
    }

    /**
     * 定投计划。
     * POST /api/extension/advisor/dca?monthlyAmount=5000&months=12
     */
    @Operation(summary = "定投计划", description = "生成定期定额投资计划")
    @PostMapping("/advisor/dca")
    public Map<String, Object> dca(@Parameter(description = "每月定投金额") @RequestParam double monthlyAmount, @Parameter(description = "定投月数") @RequestParam int months) {
        Map<String, Double> weights = Map.of("stock", 0.60, "bond", 0.30, "money_fund", 0.10);
        List<Map<String, BigDecimal>> plan = roboAdvisor.dcaPlan(BigDecimal.valueOf(monthlyAmount), weights, months);
        return Map.of("code", 0, "data", plan);
    }

    // ---------- 舆情分析 ----------

    /**
     * 新闻情感分析。
     * POST /api/extension/sentiment/analyze?symbol=600519&title=公司业绩超预期&source=东财
     */
    @Operation(summary = "新闻情感分析", description = "对新闻标题进行情感分析，返回情感得分与事件类型")
    @PostMapping("/sentiment/analyze")
    public NewsEvent analyze(@Parameter(description = "标的代码") @RequestParam String symbol,
                             @Parameter(description = "新闻标题") @RequestParam String title,
                             @Parameter(description = "信息来源") @RequestParam String source) {
        return sentimentService.analyze(symbol, title, source);
    }

    /**
     * 情感因子。
     * GET /api/extension/sentiment/factor?symbol=600519&days=30
     */
    @Operation(summary = "情感因子", description = "获取指定标的在时间窗口内的情感因子值")
    @GetMapping("/sentiment/factor")
    public Map<String, Object> sentimentFactor(@Parameter(description = "标的代码") @RequestParam String symbol, @Parameter(description = "回看天数") @RequestParam(defaultValue = "30") int days) {
        double factor = sentimentService.sentimentFactor(symbol, days);
        String signal = sentimentService.eventSignal(symbol);
        return Map.of("code", 0, "data", Map.of("sentimentFactor", factor, "signal", signal));
    }

    /**
     * 事件驱动信号。
     * GET /api/extension/sentiment/signal?symbol=600519
     */
    @Operation(summary = "事件驱动信号", description = "获取指定标的的事件驱动交易信号")
    @GetMapping("/sentiment/signal")
    public Map<String, Object> signal(@Parameter(description = "标的代码") @RequestParam String symbol) {
        return Map.of("code", 0, "data", Map.of("signal", sentimentService.eventSignal(symbol)));
    }

    // ---------- 跨市场 ----------

    /**
     * 汇率转换。
     * POST /api/extension/fx/convert?amount=1000&from=USD&to=CNY
     */
    @Operation(summary = "汇率转换", description = "将指定金额从源币种转换为目标币种")
    @PostMapping("/fx/convert")
    public Map<String, Object> convert(@Parameter(description = "待转换金额") @RequestParam double amount,
                                       @Parameter(description = "源币种") @RequestParam CrossMarketSymbol.Currency from,
                                       @Parameter(description = "目标币种") @RequestParam CrossMarketSymbol.Currency to) {
        BigDecimal result = crossMarketService.convert(BigDecimal.valueOf(amount), from, to);
        return Map.of("code", 0, "data", result);
    }

    /**
     * 汇率对冲。
     * POST /api/extension/fx/hedge?exposure=100000&currency=USD&hedgeRatio=0.8
     */
    @Operation(summary = "汇率对冲", description = "计算外汇风险敞口的对冲金额")
    @PostMapping("/fx/hedge")
    public Map<String, Object> hedge(@Parameter(description = "外汇风险敞口") @RequestParam double exposure,
                                     @Parameter(description = "敞口币种") @RequestParam CrossMarketSymbol.Currency currency,
                                     @Parameter(description = "对冲比例") @RequestParam double hedgeRatio) {
        BigDecimal hedge = crossMarketService.hedgeAmount(BigDecimal.valueOf(exposure), currency, hedgeRatio);
        return Map.of("code", 0, "data", Map.of("hedgeAmountCNY", hedge));
    }

    /**
     * 跨市场资产列表。
     * GET /api/extension/crossmarket/symbols
     */
    @Operation(summary = "跨市场资产列表", description = "获取所有可用的跨市场资产列表")
    @GetMapping("/crossmarket/symbols")
    public List<CrossMarketSymbol> symbols() {
        return crossMarketService.listAvailable();
    }

    /**
     * 跨市场相关性。
     * GET /api/extension/crossmarket/correlation?a=SH&b=HK
     */
    @Operation(summary = "跨市场相关性", description = "计算两个市场之间的相关性")
    @GetMapping("/crossmarket/correlation")
    public Map<String, Object> correlation(@Parameter(description = "市场 A，如 SH / HK / US") @RequestParam CrossMarketSymbol.Market a, @Parameter(description = "市场 B") @RequestParam CrossMarketSymbol.Market b) {
        return Map.of("code", 0, "data", Map.of("correlation", crossMarketService.crossMarketCorrelation(a, b)));
    }
}
