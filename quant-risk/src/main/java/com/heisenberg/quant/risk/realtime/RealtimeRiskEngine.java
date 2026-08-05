package com.heisenberg.quant.risk.realtime;

import lombok.Data;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.function.Consumer;

/**
 * 实时风控引擎。
 *
 * 三大能力：
 *  1. 熔断器（Circuit Breaker）：回撤 / 波动率 / 单日亏损触发暂停交易
 *  2. 异常检测（Anomaly Detection）：价格跳空 / 成交量突变
 *  3. 仓位限制（Position Limit）：单股 / 行业 / 总仓位上限
 */
@Component
public class RealtimeRiskEngine {

    private static final Logger log = LoggerFactory.getLogger(RealtimeRiskEngine.class);

    private final List<Consumer<RiskEvent>> listeners = new ArrayList<>();
    private final RiskConfig config;

    // 状态
    private BigDecimal dayStartEquity;
    private BigDecimal currentEquity;
    private BigDecimal peakEquity;
    private boolean tradingHalted = false;
    private LocalDateTime haltUntil;
    private final Map<String, BigDecimal> lastPrices = new HashMap<>();
    private final Map<String, Long> avgVolumes = new HashMap<>();
    private final Map<String, BigDecimal> positionWeights = new HashMap<>();
    private final Map<String, String> symbolIndustry = new HashMap<>();
    private final Map<String, BigDecimal> industryWeights = new HashMap<>();

    public RealtimeRiskEngine() {
        this.config = RiskConfig.defaults();
    }

    public RealtimeRiskEngine(RiskConfig config) {
        this.config = config;
    }

    public void addListener(Consumer<RiskEvent> listener) {
        listeners.add(listener);
    }

    /**
     * 初始化账户权益。
     */
    public void initEquity(BigDecimal equity) {
        this.dayStartEquity = equity;
        this.currentEquity = equity;
        this.peakEquity = equity;
    }

    /**
     * 更新价格，触发异常检测。
     */
    public void onPrice(String symbol, BigDecimal price, long volume) {
        // 价格跳空检测
        BigDecimal last = lastPrices.get(symbol);
        if (last != null && last.compareTo(BigDecimal.ZERO) > 0) {
            double change = price.subtract(last).abs().divide(last, 6, RoundingMode.HALF_UP).doubleValue();
            if (change > config.getMaxPriceJump()) {
                emit(RiskEvent.builder().symbol(symbol).level(RiskEvent.Level.WARNING)
                        .type(RiskEvent.Type.ANOMALY_PRICE_JUMP)
                        .message(String.format("价格跳空 %.2f%%", change * 100))
                        .value(BigDecimal.valueOf(change)).threshold(BigDecimal.valueOf(config.getMaxPriceJump()))
                        .time(LocalDateTime.now()).build());
            }
        }
        lastPrices.put(symbol, price);

        // 成交量异常检测
        Long avgVol = avgVolumes.get(symbol);
        if (avgVol != null && avgVol > 0) {
            double volRatio = (double) volume / avgVol;
            if (volRatio > config.getMaxVolumeSpike()) {
                emit(RiskEvent.builder().symbol(symbol).level(RiskEvent.Level.INFO)
                        .type(RiskEvent.Type.ANOMALY_VOLUME_SPIKE)
                        .message(String.format("成交量放大 %.1f 倍", volRatio))
                        .value(BigDecimal.valueOf(volRatio)).threshold(BigDecimal.valueOf(config.getMaxVolumeSpike()))
                        .time(LocalDateTime.now()).build());
            }
        }
        // 滚动平均成交量
        avgVolumes.put(symbol, avgVol == null ? volume : (avgVol * 9 + volume) / 10);
    }

    /**
     * 更新权益，触发熔断检测。
     */
    public void onEquity(BigDecimal equity) {
        this.currentEquity = equity;
        if (equity.compareTo(peakEquity) > 0) peakEquity = equity;

        // 回撤熔断
        if (peakEquity.compareTo(BigDecimal.ZERO) > 0) {
            double dd = peakEquity.subtract(equity).divide(peakEquity, 6, RoundingMode.HALF_UP).doubleValue();
            if (dd > config.getMaxDrawdown()) {
                haltTrading(RiskEvent.Level.CRITICAL, RiskEvent.Type.CIRCUIT_BREAKER_DRAWDOWN,
                        String.format("回撤 %.2f%% 触发熔断", dd * 100));
                return;
            }
        }

        // 单日亏损熔断
        if (dayStartEquity != null && dayStartEquity.compareTo(BigDecimal.ZERO) > 0) {
            double dayLoss = dayStartEquity.subtract(equity).divide(dayStartEquity, 6, RoundingMode.HALF_UP).doubleValue();
            if (dayLoss > config.getMaxDailyLoss()) {
                haltTrading(RiskEvent.Level.CRITICAL, RiskEvent.Type.CIRCUIT_BREAKER_LOSS,
                        String.format("单日亏损 %.2f%% 触发熔断", dayLoss * 100));
            }
        }
    }

    /**
     * 下单前检查仓位限制。
     */
    public boolean checkPositionLimit(String symbol, BigDecimal weight, String industry) {
        // 单股限制
        if (weight.compareTo(BigDecimal.valueOf(config.getMaxSingleWeight())) > 0) {
            emit(RiskEvent.builder().symbol(symbol).level(RiskEvent.Level.WARNING)
                    .type(RiskEvent.Type.POSITION_LIMIT)
                    .message(String.format("单股权重 %.2f%% 超限", weight.doubleValue() * 100))
                    .value(weight).threshold(BigDecimal.valueOf(config.getMaxSingleWeight()))
                    .time(LocalDateTime.now()).build());
            return false;
        }
        // 行业限制
        if (industry != null) {
            BigDecimal indWeight = industryWeights.getOrDefault(industry, BigDecimal.ZERO);
            if (indWeight.add(weight).compareTo(BigDecimal.valueOf(config.getMaxIndustryWeight())) > 0) {
                emit(RiskEvent.builder().symbol(symbol).level(RiskEvent.Level.WARNING)
                        .type(RiskEvent.Type.POSITION_LIMIT)
                        .message(String.format("行业 %s 权重超限", industry))
                        .value(indWeight.add(weight)).threshold(BigDecimal.valueOf(config.getMaxIndustryWeight()))
                        .time(LocalDateTime.now()).build());
                return false;
            }
        }
        return true;
    }

    /**
     * 更新持仓权重。
     */
    public void updatePosition(String symbol, BigDecimal weight, String industry) {
        positionWeights.put(symbol, weight);
        if (industry != null) {
            BigDecimal sum = BigDecimal.ZERO;
            for (Map.Entry<String, String> e : symbolIndustry.entrySet()) {
                if (industry.equals(e.getValue())) {
                    sum = sum.add(positionWeights.getOrDefault(e.getKey(), BigDecimal.ZERO));
                }
            }
            industryWeights.put(industry, sum);
        }
    }

    public void registerSymbol(String symbol, String industry) {
        symbolIndustry.put(symbol, industry);
    }

    // ---------- 内部 ----------

    private void haltTrading(RiskEvent.Level level, RiskEvent.Type type, String message) {
        tradingHalted = true;
        haltUntil = LocalDateTime.now().plusMinutes(config.getHaltMinutes());
        emit(RiskEvent.builder().level(level).type(type).message(message)
                .time(LocalDateTime.now()).build());
        log.warn("[risk] 交易熔断: {}", message);
    }

    private void emit(RiskEvent event) {
        for (Consumer<RiskEvent> l : listeners) {
            try { l.accept(event); } catch (Exception e) { log.warn("风控监听异常", e); }
        }
    }

    public boolean isTradingHalted() {
        if (tradingHalted && haltUntil != null && LocalDateTime.now().isAfter(haltUntil)) {
            tradingHalted = false; // 自动恢复
        }
        return tradingHalted;
    }

    // ---------- 配置 ----------

    @Data
    @Builder
    public static class RiskConfig {
        private double maxDrawdown;       // 最大回撤熔断（0.05 = 5%）
        private double maxDailyLoss;       // 单日亏损熔断
        private double maxPriceJump;       // 价格跳空阈值
        private double maxVolumeSpike;     // 成交量放大倍数
        private double maxSingleWeight;    // 单股上限
        private double maxIndustryWeight;  // 行业上限
        private int haltMinutes;           // 熔断暂停分钟

        public static RiskConfig defaults() {
            return RiskConfig.builder()
                    .maxDrawdown(0.05)
                    .maxDailyLoss(0.03)
                    .maxPriceJump(0.10)
                    .maxVolumeSpike(5.0)
                    .maxSingleWeight(0.10)
                    .maxIndustryWeight(0.30)
                    .haltMinutes(30)
                    .build();
        }
    }
}
