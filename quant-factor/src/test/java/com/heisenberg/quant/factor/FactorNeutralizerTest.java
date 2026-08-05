package com.heisenberg.quant.factor;

import com.heisenberg.quant.domain.model.FactorRow;
import com.heisenberg.quant.factor.engine.FactorNeutralizer;
import com.heisenberg.quant.factor.engine.FactorNeutralizer.Context;
import com.heisenberg.quant.factor.engine.FactorNeutralizer.Mode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * {@link FactorNeutralizer} 因子中性化测试。
 *
 * <p>覆盖 NONE / INDUSTRY / CAP / BOTH 四种模式，以及小行业（< 3 只股）的边界处理。
 */
class FactorNeutralizerTest {

    private static final LocalDate DATE = LocalDate.of(2024, 6, 15);

    @Test
    @DisplayName("NONE 模式：原样返回，不做任何修改")
    void neutralize_noneMode_returnsOriginalValues() {
        List<FactorRow> rows = industryRows();
        Context ctx = context(industryMap(), capMap());

        List<FactorRow> result = FactorNeutralizer.neutralize(rows, ctx, Mode.NONE);

        assertThat(result).isSameAs(rows);
        // NONE 模式原样返回：index 0 为 BANK0，rsi6 = 40.0
        assertThat(result.get(0).getRsi6()).isEqualByComparingTo("40.0");
    }

    @Test
    @DisplayName("null 模式或行数 < 5：原样返回")
    void neutralize_nullModeOrTooFewRows_returnsOriginal() {
        List<FactorRow> rows = industryRows();
        Context ctx = context(industryMap(), capMap());

        assertThat(FactorNeutralizer.neutralize(rows, ctx, null)).isEqualTo(rows);

        List<FactorRow> tiny = rows.subList(0, 3);
        assertThat(FactorNeutralizer.neutralize(tiny, ctx, Mode.INDUSTRY)).isSameAs(tiny);
    }

    @Test
    @DisplayName("INDUSTRY 模式：行业内 z-score 去均值，均值近似为 0")
    void neutralize_industryMode_demeanWithinIndustry() {
        List<FactorRow> rows = industryRows();
        Context ctx = context(industryMap(), capMap());

        List<FactorRow> result = FactorNeutralizer.neutralize(rows, ctx, Mode.INDUSTRY);

        // 银行行业 3 只股 rsi6 = 40/50/60 → z-score 后均值为 0
        double sum = 0;
        int count = 0;
        for (FactorRow r : result) {
            if ("BANK".equals(industryMap().get(r.getSymbol())) && r.getRsi6() != null) {
                sum += r.getRsi6().doubleValue();
                count++;
            }
        }
        assertThat(count).isEqualTo(3);
        assertThat(sum / count).isCloseTo(0.0, within(0.01));
    }

    @Test
    @DisplayName("INDUSTRY 模式：行业内 z-score 标准差近似为 1")
    void neutralize_industryMode_unitVarianceWithinIndustry() {
        List<FactorRow> rows = industryRows();
        Context ctx = context(industryMap(), capMap());

        List<FactorRow> result = FactorNeutralizer.neutralize(rows, ctx, Mode.INDUSTRY);

        // 银行 40/50/60 → z = -1, 0, 1 → 样本标准差 = 1
        List<Double> bankZ = new ArrayList<>();
        for (FactorRow r : result) {
            if ("BANK".equals(industryMap().get(r.getSymbol())) && r.getRsi6() != null) {
                bankZ.add(r.getRsi6().doubleValue());
            }
        }
        double mean = bankZ.stream().mapToDouble(d -> d).average().orElse(0);
        double var = bankZ.stream().mapToDouble(d -> (d - mean) * (d - mean)).sum() / (bankZ.size() - 1);
        assertThat(Math.sqrt(var)).isCloseTo(1.0, within(0.01));
    }

    @Test
    @DisplayName("INDUSTRY 模式：小行业（< 3 只股）不做处理，保留原值")
    void neutralize_industryMode_smallIndustry_unchanged() {
        List<FactorRow> rows = industryRows();
        Context ctx = context(industryMap(), capMap());

        List<FactorRow> result = FactorNeutralizer.neutralize(rows, ctx, Mode.INDUSTRY);

        // TECH 行业只有 2 只股（< 3），应保留原值
        FactorRow tech0 = result.stream().filter(r -> "TECH0".equals(r.getSymbol())).findFirst().orElseThrow();
        assertThat(tech0.getRsi6()).isEqualByComparingTo("70.0");
    }

    @Test
    @DisplayName("CAP 模式：回归掉市值暴露，残差与市值无关")
    void neutralize_capMode_regressesOutCapExposure() {
        Map<String, BigDecimal> caps = linearCapMap();
        List<FactorRow> rows = capRows(caps);
        Context ctx = context(industryMap(), caps);

        List<FactorRow> result = FactorNeutralizer.neutralize(rows, ctx, Mode.CAP);

        // 因子值与市值完全线性相关时，残差应近似为 0
        for (FactorRow r : result) {
            if (r.getRsi6() != null) {
                assertThat(r.getRsi6().doubleValue()).isCloseTo(0.0, within(0.01));
            }
        }
    }

    @Test
    @DisplayName("CAP 模式：市值为 null 或 <= 0 的股票保留原值")
    void neutralize_capMode_missingCapPreservesValue() {
        List<FactorRow> rows = industryRows();
        Map<String, BigDecimal> caps = new HashMap<>(capMap());
        caps.put("BANK0", null); // 无市值数据
        Context ctx = context(industryMap(), caps);

        List<FactorRow> result = FactorNeutralizer.neutralize(rows, ctx, Mode.CAP);

        FactorRow bank0 = result.stream().filter(r -> "BANK0".equals(r.getSymbol())).findFirst().orElseThrow();
        // 该股市值缺失，无法回归，保留原值
        assertThat(bank0.getRsi6()).isEqualByComparingTo("40.0");
    }

    @Test
    @DisplayName("BOTH 模式：先行业中性化，再市值回归")
    void neutralize_bothMode_thenIndustryThenCap() {
        List<FactorRow> rows = industryRows();
        Context ctx = context(industryMap(), capMap());

        List<FactorRow> result = FactorNeutralizer.neutralize(rows, ctx, Mode.BOTH);

        // 输出行数一致，且每行都经过处理（非 null）
        assertThat(result).hasSize(rows.size());
        for (FactorRow r : result) {
            assertThat(r.getRsi6()).isNotNull();
        }
    }

    @Test
    @DisplayName("BOTH 模式：行业中性化后行业内均值为 0（等市值使市值回归为 no-op）")
    void neutralize_bothMode_industryDemeanStillHolds() {
        List<FactorRow> rows = industryRows();
        // 所有股市值相等 → log(市值) 为常数 → OLS 分母为 0 → 回归系数 [0,0]，
        // 市值回归步骤为 no-op，从而隔离出纯行业中性化效果。
        Map<String, BigDecimal> equalCaps = new HashMap<>();
        for (String sym : industryMap().keySet()) {
            equalCaps.put(sym, bd("100"));
        }
        Context ctx = context(industryMap(), equalCaps);

        List<FactorRow> result = FactorNeutralizer.neutralize(rows, ctx, Mode.BOTH);

        // 银行行业 3 只股 rsi6 = 40/50/60 → z-score 后均值 = 0
        double sum = 0;
        int count = 0;
        for (FactorRow r : result) {
            if ("BANK".equals(industryMap().get(r.getSymbol())) && r.getRsi6() != null) {
                sum += r.getRsi6().doubleValue();
                count++;
            }
        }
        assertThat(count).isEqualTo(3);
        assertThat(sum / count).isCloseTo(0.0, within(0.01));
    }

    // -------------------------------------------------------------------
    // 测试数据构造
    // -------------------------------------------------------------------

    /**
     * 构造 7 只股票的因子行：
     *  - BANK 行业 3 只（BANK0/BANK1/BANK2），rsi6 = 40/50/60
     *  - TECH 行业 2 只（TECH0/TECH1），rsi6 = 70/80（小行业）
     *  - FOOD 行业 2 只（FOOD0/FOOD1），rsi6 = 20/30（小行业）
     */
    private List<FactorRow> industryRows() {
        List<FactorRow> rows = new ArrayList<>();
        rows.add(row("BANK0", 40));
        rows.add(row("BANK1", 50));
        rows.add(row("BANK2", 60));
        rows.add(row("TECH0", 70));
        rows.add(row("TECH1", 80));
        rows.add(row("FOOD0", 20));
        rows.add(row("FOOD1", 30));
        return rows;
    }

    private Map<String, String> industryMap() {
        Map<String, String> m = new HashMap<>();
        m.put("BANK0", "BANK");
        m.put("BANK1", "BANK");
        m.put("BANK2", "BANK");
        m.put("TECH0", "TECH");
        m.put("TECH1", "TECH");
        m.put("FOOD0", "FOOD");
        m.put("FOOD1", "FOOD");
        return m;
    }

    private Map<String, BigDecimal> capMap() {
        Map<String, BigDecimal> m = new HashMap<>();
        m.put("BANK0", bd("500"));
        m.put("BANK1", bd("1000"));
        m.put("BANK2", bd("2000"));
        m.put("TECH0", bd("300"));
        m.put("TECH1", bd("600"));
        m.put("FOOD0", bd("150"));
        m.put("FOOD1", bd("250"));
        return m;
    }

    /**
     * 构造 5 只股票，因子值 rsi6 与市值完全线性相关（rsi6 = 0.02 * cap），
     * 用于验证 CAP 模式回归后残差为 0。
     */
    private List<FactorRow> capRows(Map<String, BigDecimal> caps) {
        List<FactorRow> rows = new ArrayList<>();
        for (Map.Entry<String, BigDecimal> e : caps.entrySet()) {
            double cap = e.getValue().doubleValue();
            // 因子值 = 10 * log(市值)，与回归自变量完全线性 → 残差为 0
            rows.add(row(e.getKey(), 10.0 * Math.log(cap)));
        }
        return rows;
    }

    /**
     * 5 只股票，市值 100/200/300/400/500，因子与市值完全线性相关。
     */
    private Map<String, BigDecimal> linearCapMap() {
        Map<String, BigDecimal> m = new LinkedHashMap<>();
        String[] syms = {"S0", "S1", "S2", "S3", "S4"};
        double[] caps = {100, 200, 300, 400, 500};
        for (int i = 0; i < syms.length; i++) {
            m.put(syms[i], bd(String.valueOf(caps[i])));
        }
        return m;
    }

    private Context context(Map<String, String> industryMap, Map<String, BigDecimal> capMap) {
        return new Context(industryMap, capMap);
    }

    private FactorRow row(String symbol, double rsi6) {
        return FactorRow.builder()
                .symbol(symbol)
                .tradeDate(DATE)
                .close(BigDecimal.TEN)
                .rsi6(bd(rsi6))
                .build();
    }

    private BigDecimal bd(double v) {
        return BigDecimal.valueOf(v);
    }

    private BigDecimal bd(String v) {
        return new BigDecimal(v);
    }
}
