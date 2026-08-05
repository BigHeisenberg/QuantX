package com.heisenberg.quant.backtest;

import com.heisenberg.quant.backtest.engine.BacktestEngine;
import com.heisenberg.quant.backtest.engine.MonteCarloValidator;
import com.heisenberg.quant.backtest.engine.WalkForwardEngine;
import com.heisenberg.quant.common.event.EventBus;
import com.heisenberg.quant.domain.model.BacktestResult;
import com.heisenberg.quant.domain.model.DailyBar;
import com.heisenberg.quant.domain.model.StrategyConfig;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 回测引擎测试（BacktestEngine / WalkForwardEngine / MonteCarloValidator）。
 */
class BacktestEngineTest {

    private static final String SYMBOL = "600519";

    @Test
    @DisplayName("BacktestEngine 运行后返回净值序列")
    void backtestEngine_producesNavSeries() {
        List<LocalDate> dates = generateDates(100);
        Map<String, List<DailyBar>> data = new HashMap<>();
        data.put(SYMBOL, generateBars(100));

        StrategyConfig config = StrategyConfig.defaults();
        BacktestEngine engine = new BacktestEngine(config, dates, data, noopBus());

        BacktestResult result = engine.run();

        assertThat(result.getFinalCapital()).isNotNull();
        // 净值序列 = 交易日数 + 1（循环结束后额外记录一次最后一日净值）
        assertThat(engine.getNavs()).hasSize(101);
    }

    @Test
    @DisplayName("BacktestEngine 运行成功并产生结果")
    void backtestEngine_runsSuccessfully() {
        List<LocalDate> dates = generateDates(100);
        Map<String, List<DailyBar>> data = new HashMap<>();
        data.put(SYMBOL, generateTrendingBars(100, 0.02));

        StrategyConfig config = StrategyConfig.defaults();
        BacktestEngine engine = new BacktestEngine(config, dates, data, noopBus());

        BacktestResult result = engine.run();

        // 验证引擎正常运行并产生结果
        assertThat(result).isNotNull();
        assertThat(result.getFinalCapital()).isNotNull();
        assertThat(result.getInitialCapital()).isEqualByComparingTo(BigDecimal.valueOf(1_000_000));
    }

    @Test
    @DisplayName("MonteCarloValidator 空输入返回零值")
    void monteCarlo_emptyInput_returnsZero() {
        MonteCarloValidator validator = MonteCarloValidator.defaults();
        MonteCarloValidator.McResult result = validator.validate(
                new ArrayList<>(), new ArrayList<>(), StrategyConfig.defaults());

        assertThat(result.mean()).isZero();
        assertThat(result.pValue()).isEqualTo(1.0);
    }

    @Test
    @DisplayName("MonteCarloValidator 返回有效 p 值 [0,1]")
    void monteCarlo_returnsValidPValue() {
        MonteCarloValidator validator = MonteCarloValidator.defaults();
        List<DailyBar> bars = generateBars(250);
        List<LocalDate> dates = generateDates(250);

        MonteCarloValidator.McResult result = validator.validate(bars, dates, StrategyConfig.defaults());

        assertThat(result.pValue()).isBetween(0.0, 1.0);
        assertThat(result.confLow()).isLessThanOrEqualTo(result.confHigh());
    }

    @Test
    @DisplayName("WalkForwardEngine 数据不足返回空结果")
    void walkForward_insufficientData_returnsEmptyResult() {
        WalkForwardEngine engine = WalkForwardEngine.defaults();
        List<DailyBar> bars = generateBars(50); // 远小于 250 + 60

        BacktestResult result = engine.run(SYMBOL, bars, StrategyConfig.defaults());

        assertThat(result.getBtName()).contains("nodata");
    }

    @Test
    @DisplayName("WalkForwardEngine 正常数据返回 OOS 指标")
    void walkForward_validData_returnsOosMetrics() {
        WalkForwardEngine engine = WalkForwardEngine.defaults();
        List<DailyBar> bars = generateBars(600);

        BacktestResult result = engine.run(SYMBOL, bars, StrategyConfig.defaults());

        assertThat(result.getWalkForwardWindows()).isGreaterThan(0);
        assertThat(result.getOosWinRate()).isNotNull();
    }

    // -------------------------------------------------------------------
    // 测试数据构造
    // -------------------------------------------------------------------

    private List<DailyBar> generateBars(int n) {
        return generateTrendingBars(n, 0.0);
    }

    private List<DailyBar> generateTrendingBars(int n, double drift) {
        List<DailyBar> bars = new ArrayList<>(n);
        Random rng = new Random(42L);
        double close = 100.0;
        LocalDate date = LocalDate.of(2020, 1, 2);
        for (int i = 0; i < n; i++) {
            double open = close;
            close = close * (1 + drift + rng.nextGaussian() * 0.02);
            double high = Math.max(open, close) * (1 + rng.nextDouble() * 0.01);
            double low = Math.min(open, close) * (1 - rng.nextDouble() * 0.01);
            bars.add(DailyBar.builder()
                    .symbol(SYMBOL)
                    .tradeDate(date)
                    .open(round(open))
                    .high(round(high))
                    .low(round(low))
                    .close(round(close))
                    .volume(1_000_000L + rng.nextInt(500_000))
                    .build());
            date = nextWeekday(date);
        }
        return bars;
    }

    private List<LocalDate> generateDates(int n) {
        List<LocalDate> dates = new ArrayList<>(n);
        LocalDate d = LocalDate.of(2020, 1, 2);
        for (int i = 0; i < n; i++) {
            dates.add(d);
            d = nextWeekday(d);
        }
        return dates;
    }

    private LocalDate nextWeekday(LocalDate date) {
        LocalDate d = date.plusDays(1);
        while (d.getDayOfWeek().getValue() > 5) {
            d = d.plusDays(1);
        }
        return d;
    }

    private BigDecimal round(double v) {
        return BigDecimal.valueOf(v).setScale(4, RoundingMode.HALF_UP);
    }

    private EventBus noopBus() {
        return new EventBus() {
            @Override public void register(Object listener) {}
            @Override public void post(com.heisenberg.quant.common.event.Event event) {}
        };
    }
}
