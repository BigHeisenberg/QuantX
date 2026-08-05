package com.heisenberg.quant.backtest.engine;

import com.heisenberg.quant.common.event.EventBus;
import com.heisenberg.quant.domain.model.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/**
 * 蒙特卡洛过拟合检验。
 *
 * 1. 随机路径检验：对每日收益率做 1000 次 Bootstrap 重采样，
 *    构建"随机交易"收益分布，计算策略真实收益在分布中的 p 值。
 * 2. 参数稳健性：核心参数 ±20% 扰动，观察收益是否显著退化。
 */
public class MonteCarloValidator {

    private static final Logger log = LoggerFactory.getLogger(MonteCarloValidator.class);

    private final int paths;           // 随机路径数
    private final double perturbRange; // 参数扰动幅度（如 0.2 = ±20%）

    public MonteCarloValidator(int paths, double perturbRange) {
        this.paths = paths;
        this.perturbRange = perturbRange;
    }

    public static MonteCarloValidator defaults() {
        return new MonteCarloValidator(1000, 0.2);
    }

    /**
     * 运行蒙特卡洛检验。
     *
     * @param bars   完整日线
     * @param dates  交易日序列
     * @param config 策略配置
     * @return       三项指标：均值 / 95% 置信区间 / p 值
     */
    public McResult validate(List<DailyBar> bars, List<LocalDate> dates, StrategyConfig config) {
        if (bars == null || bars.isEmpty()) {
            return new McResult(0, 0, 0, 1, 0);
        }
        // 策略真实年化
        double strategyAnn = annualReturnOf(bars, dates, config);

        // 1. 提取日收益率
        double[] dailyReturns = dailyReturns(bars);
        if (dailyReturns.length == 0) {
            return new McResult(0, 0, 0, 1, 0);
        }

        // 2. Bootstrap 重采样
        Random rnd = new Random(7);
        double[] pathReturns = new double[paths];
        for (int p = 0; p < paths; p++) {
            double equity = 1.0;
            for (int i = 0; i < dailyReturns.length; i++) {
                equity *= 1 + dailyReturns[rnd.nextInt(dailyReturns.length)];
            }
            double years = dailyReturns.length / 252.0;
            pathReturns[p] = years > 0 ? Math.pow(equity, 1.0 / years) - 1 : 0;
        }
        Arrays.sort(pathReturns);

        double mean = Arrays.stream(pathReturns).average().orElse(0);
        double low = pathReturns[(int) (paths * 0.025)];
        double high = pathReturns[(int) (paths * 0.975)];

        // p 值：策略收益 > 随机路径的比例
        long better = Arrays.stream(pathReturns).filter(v -> strategyAnn > v).count();
        double pValue = (double) better / paths;

        // 3. 参数稳健性
        double robustAvg = paramRobustness(bars, dates, config);

        log.info("[mc] strategy={:.3f}, mc mean={:.3f}, 95%CI=[{:.3f},{:.3f}], p={:.3f}, robustness={:.3f}",
                strategyAnn, mean, low, high, pValue, robustAvg);

        return new McResult(mean, low, high, pValue, robustAvg);
    }

    /** 参数稳健性：核心参数 ±20% 扰动后平均年化。*/
    private double paramRobustness(List<DailyBar> bars, List<LocalDate> dates, StrategyConfig base) {
        double baseBuy = com.heisenberg.quant.common.constant.QuantConst.BUY_THRESHOLD;
        double baseStop = base.getStopLoss();
        double[] buyPerturb = {baseBuy * (1 - perturbRange), baseBuy * (1 + perturbRange)};
        double[] stopPerturb = {baseStop * (1 - perturbRange), baseStop * (1 + perturbRange)};

        double sum = 0;
        int n = 0;
        for (double b : buyPerturb) {
            for (double s : stopPerturb) {
                StrategyConfig cfg = cloneWith(base, b, s);
                sum += annualReturnOf(bars, dates, cfg);
                n++;
            }
        }
        return n == 0 ? 0 : sum / n;
    }

    private StrategyConfig cloneWith(StrategyConfig base, double buyThreshold, double stopLoss) {
        StrategyConfig cfg = StrategyConfig.defaults();
        cfg.setInitialCapital(base.getInitialCapital());
        cfg.setBuyThreshold(buyThreshold);
        cfg.setStopLoss(stopLoss);
        return cfg;
    }

    private double annualReturnOf(List<DailyBar> bars, List<LocalDate> dates, StrategyConfig cfg) {
        BacktestEngine engine = new BacktestEngine(cfg, dates, Map.of(bars.get(0).getSymbol(), bars), noopBus());
        BacktestResult r = engine.run();
        return r.getAnnualReturn() == null ? 0 : r.getAnnualReturn().doubleValue();
    }

    private double[] dailyReturns(List<DailyBar> bars) {
        double[] r = new double[bars.size() - 1];
        for (int i = 1; i < bars.size(); i++) {
            double prev = bars.get(i - 1).close();
            double cur = bars.get(i).close();
            r[i - 1] = prev == 0 ? 0 : (cur - prev) / prev;
        }
        return r;
    }

    private EventBus noopBus() {
        return new EventBus() {
            @Override public void register(Object listener) {}
            @Override public void post(com.heisenberg.quant.common.event.Event event) {}
        };
    }

    public record McResult(double mean, double confLow, double confHigh, double pValue, double robustnessReturn) {}
}
