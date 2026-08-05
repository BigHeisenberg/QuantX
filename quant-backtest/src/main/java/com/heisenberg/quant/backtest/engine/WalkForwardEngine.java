package com.heisenberg.quant.backtest.engine;

import com.heisenberg.quant.common.event.EventBus;
import com.heisenberg.quant.domain.model.BacktestResult;
import com.heisenberg.quant.domain.model.DailyBar;
import com.heisenberg.quant.domain.model.StrategyConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Walk-Forward 滚动窗口过拟合检验引擎。
 * <p>
 * 流程：
 * 1. 把整个时间轴切成若干个"训练窗 + 验证窗"
 * 2. 每个训练窗内做参数随机搜索，按夏普选最优参数
 * 3. 用最优参数跑紧接的验证窗（OOS），记录 OOS 收益
 * 4. 汇总所有 OOS 窗口：平均年化、胜率、p 值
 * <p>
 * 过拟合判据：
 * - OOS 平均夏普 >> 0 且 IS/OOS 夏普比接近 1 → 稳健
 * - OOS 胜率 < 50% → 可能过拟合
 */
public class WalkForwardEngine {

    private static final Logger log = LoggerFactory.getLogger(WalkForwardEngine.class);

    private final ParameterSpace space;
    private final int trainDays;       // 训练窗长度（交易日）
    private final int testDays;        // 验证窗长度
    private final int stepDays;        // 滚动步长
    private final int samplesPerFold;  // 每个 fold 随机采样参数组数

    public WalkForwardEngine(ParameterSpace space, int trainDays, int testDays, int stepDays, int samplesPerFold) {
        this.space = space;
        this.trainDays = trainDays;
        this.testDays = testDays;
        this.stepDays = stepDays;
        this.samplesPerFold = samplesPerFold;
    }

    public static WalkForwardEngine defaults() {
        return new WalkForwardEngine(ParameterSpace.defaults(), 250, 60, 60, 30);
    }

    /**
     * 运行 walk-forward。
     *
     * @param symbol     单只股票（也可扩展到多股组合）
     * @param bars       完整日线（按时间升序）
     * @param baseConfig 基础策略配置（参数会被覆盖）
     * @return 含 OOS 指标的结果
     */
    public BacktestResult run(String symbol, List<DailyBar> bars, StrategyConfig baseConfig) {
        if (bars.size() < trainDays + testDays) {
            log.warn("[wf] 数据不足：{} < {} + {}", bars.size(), trainDays, testDays);
            return emptyResult(symbol, bars);
        }

        List<LocalDate> dates = bars.stream().map(DailyBar::getTradeDate).toList();
        List<Double> oosReturns = new ArrayList<>();
        List<Double> oosSharpes = new ArrayList<>();
        List<Double> isSharpes = new ArrayList<>();
        Random rnd = new Random(42);

        int folds = 0;
        for (int start = 0; start + trainDays + testDays <= bars.size(); start += stepDays) {
            int trainEnd = start + trainDays;
            int testEnd = Math.min(trainEnd + testDays, bars.size());

            List<DailyBar> trainBars = bars.subList(start, trainEnd);
            List<DailyBar> testBars = bars.subList(trainEnd, testEnd);
            List<LocalDate> trainDates = dates.subList(start, trainEnd);
            List<LocalDate> testDates = dates.subList(trainEnd, testEnd);

            // 训练：参数搜索
            double bestSharpe = Double.NEGATIVE_INFINITY;
            ParameterSpace.SampledParams bestParams = null;
            for (int s = 0; s < samplesPerFold; s++) {
                ParameterSpace.SampledParams p = space.sample(rnd);
                StrategyConfig cfg = cloneConfig(baseConfig, p);
                double sh = sharpeOf(trainBars, trainDates, cfg);
                if (sh > bestSharpe) {
                    bestSharpe = sh;
                    bestParams = p;
                }
            }
            isSharpes.add(bestSharpe);

            // 验证：用最优参数跑 OOS
            StrategyConfig cfg = cloneConfig(baseConfig, bestParams);
            double oosAnn = annualReturnOf(testBars, testDates, cfg);
            double oosShar = sharpeOf(testBars, testDates, cfg);
            oosReturns.add(oosAnn);
            oosSharpes.add(oosShar);
            folds++;

            log.info("[wf] fold {}: IS sharpe={:.3f}, OOS ann={:.3f}, params={}",
                    folds, bestSharpe, oosAnn, bestParams);
        }

        return buildResult(symbol, bars, oosReturns, oosSharpes, isSharpes, folds);
    }

    // ---------- 计算辅助 ----------

    private double sharpeOf(List<DailyBar> bars, List<LocalDate> dates, StrategyConfig cfg) {
        BacktestEngine engine = new BacktestEngine(cfg, dates, Map.of(bars.get(0).getSymbol(), bars), noopBus());
        BacktestResult r = engine.run();
        return r.getSharpe() == null ? 0 : r.getSharpe().doubleValue();
    }

    private double annualReturnOf(List<DailyBar> bars, List<LocalDate> dates, StrategyConfig cfg) {
        BacktestEngine engine = new BacktestEngine(cfg, dates, Map.of(bars.get(0).getSymbol(), bars), noopBus());
        BacktestResult r = engine.run();
        return r.getAnnualReturn() == null ? 0 : r.getAnnualReturn().doubleValue();
    }

    private StrategyConfig cloneConfig(StrategyConfig base, ParameterSpace.SampledParams p) {
        StrategyConfig cfg = StrategyConfig.defaults();
        cfg.setUniverse(base.getUniverse());
        cfg.setRebalance(base.getRebalance());
        cfg.setMaxSingleWeight(base.getMaxSingleWeight());
        cfg.setTakeProfit(base.getTakeProfit());
        cfg.setTrailingDrawdown(base.getTrailingDrawdown());
        cfg.setTimeStop(base.getTimeStop());
        cfg.setCommissionRate(base.getCommissionRate());
        cfg.setStampTaxRate(base.getStampTaxRate());
        cfg.setSlippageRate(base.getSlippageRate());
        cfg.setInitialCapital(base.getInitialCapital());
        cfg.setMaxPositions(p.maxPositions());
        cfg.setStopLoss(p.stopLoss());
        // 阈值通过 QuantConst 无法直接覆盖，这里暂用 cfg 默认值；
        // 生产环境可扩展 StrategyConfig 增加 buyThreshold / sellThreshold 字段。
        return cfg;
    }

    private BacktestResult buildResult(String symbol, List<DailyBar> bars,
                                       List<Double> oosReturns, List<Double> oosSharpes,
                                       List<Double> isSharpes, int folds) {
        double oosAvg = oosReturns.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        double oosSharpeAvg = oosSharpes.stream().mapToDouble(Double::doubleValue).average().orElse(0);
        long winCount = oosReturns.stream().filter(r -> r > 0).count();
        double winRate = folds == 0 ? 0 : (double) winCount / folds;

        // 简单 p 值：OOS 收益 > 0 的比例是否显著 > 0.5（二项检验近似）
        double pValue = folds == 0 ? 1 : binomialPValue(folds, (int) winCount, 0.5);

        BacktestResult r = new BacktestResult();
        r.setBtName(symbol + "_walkforward");
        r.setStartDate(bars.get(0).getTradeDate());
        r.setEndDate(bars.get(bars.size() - 1).getTradeDate());
        r.setOosAnnualReturn(round(oosAvg));
        r.setOosSharpe(round(oosSharpeAvg));
        r.setOosWinRate(round(winRate));
        r.setWalkForwardWindows(folds);
        r.setMcPValue(round(pValue));
        return r;
    }

    private BacktestResult emptyResult(String symbol, List<DailyBar> bars) {
        BacktestResult r = new BacktestResult();
        r.setBtName(symbol + "_walkforward_nodata");
        if (!bars.isEmpty()) {
            r.setStartDate(bars.get(0).getTradeDate());
            r.setEndDate(bars.get(bars.size() - 1).getTradeDate());
        }
        return r;
    }

    /**
     * 二项检验 p 值（近似正态）。
     */
    private double binomialPValue(int n, int k, double p) {
        if (n == 0) return 1;
        double mean = n * p;
        double std = Math.sqrt(n * p * (1 - p));
        if (std == 0) return 1;
        double z = (k - mean) / std;
        // 单侧 p 值：P(Z > z)，用近似公式
        return 1 - normalCdf(z);
    }

    private double normalCdf(double x) {
        return 0.5 * (1 + erf(x / Math.sqrt(2)));
    }

    /**
     * 误差函数近似。
     */
    private double erf(double x) {
        double t = 1.0 / (1.0 + 0.3275911 * Math.abs(x));
        double y = 1.0 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-x * x);
        return Math.signum(x) * y;
    }

    private BigDecimal round(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP);
    }

    private EventBus noopBus() {
        return new EventBus() {
            @Override
            public void register(Object listener) {
            }

            @Override
            public void post(com.heisenberg.quant.common.event.Event event) {
            }
        };
    }
}
