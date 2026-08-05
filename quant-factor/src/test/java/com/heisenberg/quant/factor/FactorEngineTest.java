package com.heisenberg.quant.factor;

import com.heisenberg.quant.domain.model.DailyBar;
import com.heisenberg.quant.domain.model.FactorRow;
import com.heisenberg.quant.factor.engine.FactorEngine;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * {@link FactorEngine} 因子计算引擎测试。
 *
 * <p>构造 250+ 个交易日的模拟日线，验证 MA / MACD / RSI / BOLL / KDJ 等指标
 * 的计算正确性、输出长度一致性，以及数据不足时前 N 行返回 null 的约定。
 */
class FactorEngineTest {

    private static final String SYMBOL = "000001.SZ";
    private static final LocalDate START_DATE = LocalDate.of(2023, 1, 3);

    @Test
    @DisplayName("compute() 输出列表长度与输入一致")
    void compute_returnsListWithSameSizeAsInput() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);

        assertThat(rows).hasSize(bars.size());
    }

    @Test
    @DisplayName("compute() 空输入返回空列表")
    void compute_emptyInput_returnsEmptyList() {
        List<FactorRow> rows = FactorEngine.compute(new ArrayList<>());

        assertThat(rows).isEmpty();
    }

    @Test
    @DisplayName("compute() 输出行保留 symbol 与 tradeDate")
    void compute_preservesSymbolAndTradeDate() {
        List<DailyBar> bars = generateBars(30);

        List<FactorRow> rows = FactorEngine.compute(bars);

        for (int i = 0; i < rows.size(); i++) {
            FactorRow row = rows.get(i);
            assertThat(row.getSymbol()).isEqualTo(SYMBOL);
            assertThat(row.getTradeDate()).isEqualTo(bars.get(i).getTradeDate());
        }
    }

    @Test
    @DisplayName("compute() MA5 从首个数据点起就有值（TA-Lib 计算部分平均）")
    void compute_ma5_hasValueFromStart() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);

        // TA-Lib 的 SMA 从首个数据点就开始计算部分平均值
        assertThat(rows.get(0).getMa5()).isNotNull();
        assertThat(rows.get(4).getMa5()).isNotNull();
    }

    @Test
    @DisplayName("compute() 成熟行主要趋势指标均非空")
    void compute_matureRows_haveAllIndicatorsPopulated() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);
        FactorRow last = rows.get(rows.size() - 1);

        // 趋势类指标在最后一应有值
        assertThat(last.getMa5()).isNotNull();
        assertThat(last.getMa20()).isNotNull();
        assertThat(last.getMa60()).isNotNull();
        assertThat(last.getEma12()).isNotNull();
        assertThat(last.getEma50()).isNotNull();
        assertThat(last.getMacdDiff()).isNotNull();
        assertThat(last.getMacdDea()).isNotNull();
        assertThat(last.getMacdHist()).isNotNull();
        // 动量
        assertThat(last.getRsi6()).isNotNull();
        assertThat(last.getRsi12()).isNotNull();
        assertThat(last.getRoc12()).isNotNull();
        assertThat(last.getCci20()).isNotNull();
        assertThat(last.getWilliamsR14()).isNotNull();
        // 波动
        assertThat(last.getBollUpper()).isNotNull();
        assertThat(last.getBollMid()).isNotNull();
        assertThat(last.getBollLower()).isNotNull();
        assertThat(last.getAtr14()).isNotNull();
        assertThat(last.getKdjK()).isNotNull();
        assertThat(last.getKdjD()).isNotNull();
        assertThat(last.getKdjJ()).isNotNull();
    }

    @Test
    @DisplayName("compute() RSI 取值落在 [0, 100]")
    void compute_rsi_withinZeroAndHundred() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);

        for (FactorRow row : rows) {
            if (row.getRsi6() != null) {
                assertThat(row.getRsi6().doubleValue()).isBetween(0.0, 100.0);
            }
            if (row.getRsi12() != null) {
                assertThat(row.getRsi12().doubleValue()).isBetween(0.0, 100.0);
            }
        }
    }

    @Test
    @DisplayName("compute() 布林带满足 upper >= mid >= lower")
    void compute_boll_respectsUpperGteMidGteLower() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);

        for (FactorRow row : rows) {
            if (row.getBollUpper() != null && row.getBollMid() != null && row.getBollLower() != null) {
                double upper = row.getBollUpper().doubleValue();
                double mid = row.getBollMid().doubleValue();
                double lower = row.getBollLower().doubleValue();
                assertThat(upper).isGreaterThanOrEqualTo(mid);
                assertThat(mid).isGreaterThanOrEqualTo(lower);
            }
        }
    }

    @Test
    @DisplayName("compute() 带宽 = (upper - lower) / mid")
    void compute_bandwidth_equalsFormula() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);
        // 找第一个 bandwidth 非空的行
        FactorRow row = rows.stream()
                .filter(r -> r.getBollBandwidth() != null)
                .findFirst()
                .orElseThrow();

        double upper = row.getBollUpper().doubleValue();
        double mid = row.getBollMid().doubleValue();
        double lower = row.getBollLower().doubleValue();
        double expected = (upper - lower) / mid;

        assertThat(row.getBollBandwidth().doubleValue()).isCloseTo(expected, within(0.0001));
    }

    @Test
    @DisplayName("compute() 量比 = 当日量 / 20 日均量")
    void compute_volumeRatio_equalsFormula() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);
        // 找第一个 volumeRatio 非空的行（TA-Lib 从早期就有值）
        int rowIdx = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).getVolumeRatio() != null) {
                rowIdx = i;
                break;
            }
        }
        assertThat(rowIdx).isGreaterThanOrEqualTo(0);

        FactorRow row = rows.get(rowIdx);
        double volume = bars.get(rowIdx).getVolume().doubleValue();
        double volMa20 = row.getVolMa20().doubleValue();
        double expected = volume / volMa20;

        assertThat(row.getVolumeRatio().doubleValue()).isCloseTo(expected, within(0.0001));
    }

    @Test
    @DisplayName("compute() MACD hist = diff - dea")
    void compute_macdHist_equalsDiffMinusDea() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);
        FactorRow last = rows.get(rows.size() - 1);

        double diff = last.getMacdDiff().doubleValue();
        double dea = last.getMacdDea().doubleValue();

        assertThat(last.getMacdHist().doubleValue()).isCloseTo(diff - dea, within(0.0001));
    }

    @Test
    @DisplayName("compute() KDJ J = 3K - 2D")
    void compute_kdjJ_equals3Kminus2D() {
        List<DailyBar> bars = generateBars(250);

        List<FactorRow> rows = FactorEngine.compute(bars);
        FactorRow last = rows.get(rows.size() - 1);

        double k = last.getKdjK().doubleValue();
        double d = last.getKdjD().doubleValue();

        assertThat(last.getKdjJ().doubleValue()).isCloseTo(3 * k - 2 * d, within(0.0001));
    }

    // -------------------------------------------------------------------
    // 测试数据构造
    // -------------------------------------------------------------------

    /**
     * 生成 n 个交易日的模拟日线（随机游走，固定种子保证可重复）。
     */
    private List<DailyBar> generateBars(int n) {
        List<DailyBar> bars = new ArrayList<>(n);
        Random rng = new Random(42L);
        double close = 100.0;
        LocalDate date = START_DATE;
        for (int i = 0; i < n; i++) {
            double open = close;
            close = close * (1 + rng.nextGaussian() * 0.02);
            double high = Math.max(open, close) * (1 + rng.nextDouble() * 0.01);
            double low = Math.min(open, close) * (1 - rng.nextDouble() * 0.01);
            long volume = 1_000_000L + rng.nextInt(500_000);
            bars.add(DailyBar.builder()
                    .symbol(SYMBOL)
                    .tradeDate(date)
                    .open(round(open))
                    .high(round(high))
                    .low(round(low))
                    .close(round(close))
                    .volume(volume)
                    .build());
            date = nextWeekday(date);
        }
        return bars;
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
}
