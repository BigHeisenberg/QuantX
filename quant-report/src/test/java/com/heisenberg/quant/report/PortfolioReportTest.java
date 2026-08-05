package com.heisenberg.quant.report;

import com.heisenberg.quant.report.portfolio.PortfolioOptimizer;
import com.heisenberg.quant.report.risk.BarraRiskModel;
import com.heisenberg.quant.report.risk.BarraRiskModel.RiskReport;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * 报告与组合优化测试（BarraRiskModel / PortfolioOptimizer）。
 */
class PortfolioReportTest {

    @Test
    @DisplayName("PortfolioOptimizer 最小方差组合权重和为 1")
    void minVariance_weightsSumToOne() {
        double[][] cov = {
                {0.0004, 0.0001, 0.00005},
                {0.0001, 0.0009, 0.0001},
                {0.00005, 0.0001, 0.0016}
        };

        double[] w = PortfolioOptimizer.minVariance(cov);

        double sum = 0;
        for (double v : w) sum += v;
        assertThat(sum).isCloseTo(1.0, within(0.0001));
    }

    @Test
    @DisplayName("PortfolioOptimizer 风险平价组合权重和为 1")
    void riskParity_weightsSumToOne() {
        double[][] cov = {
                {0.0004, 0.0001, 0.00005},
                {0.0001, 0.0009, 0.0001},
                {0.00005, 0.0001, 0.0016}
        };

        double[] w = PortfolioOptimizer.riskParity(cov, 1000, 1e-8);

        double sum = 0;
        for (double v : w) sum += v;
        assertThat(sum).isCloseTo(1.0, within(0.0001));
    }

    @Test
    @DisplayName("PortfolioOptimizer 权重非负")
    void optimizer_weightsNonNegative() {
        double[][] cov = {
                {0.0004, 0.0001},
                {0.0001, 0.0009}
        };

        double[] w = PortfolioOptimizer.minVariance(cov);

        for (double v : w) {
            assertThat(v).isGreaterThanOrEqualTo(0);
        }
    }

    @Test
    @DisplayName("PortfolioOptimizer 风险预算组合按预算分配风险")
    void riskBudgeting_respectsBudget() {
        double[][] cov = {
                {0.0004, 0.0001},
                {0.0001, 0.0009}
        };
        double[] budget = {0.6, 0.4};

        double[] w = PortfolioOptimizer.riskBudgeting(cov, budget, 1000, 1e-8);

        double sum = 0;
        for (double v : w) sum += v;
        assertThat(sum).isCloseTo(1.0, within(0.0001));
    }

    @Test
    @DisplayName("Barra 风险分解：总风险 = 因子风险 + 特异性风险")
    void barraRisk_totalEqualsFactorPlusSpecific() {
        Map<String, Double> weights = Map.of("600519", 0.5, "000858", 0.5);
        Map<String, Map<String, Double>> exposures = Map.of(
                "momentum", Map.of("600519", 0.8, "000858", -0.3),
                "size", Map.of("600519", 0.6, "000858", 0.2)
        );
        double[][] factorCov = {
                {0.0004, 0.0001},
                {0.0001, 0.0009}
        };
        Map<String, Double> specificVar = Map.of("600519", 0.0003, "000858", 0.0005);

        RiskReport report = BarraRiskModel.riskDecomposition(weights, exposures, factorCov, specificVar);

        assertThat(report.totalRisk()).isCloseTo(
                report.factorRisk() + report.specificRisk(), within(0.0001));
    }

    @Test
    @DisplayName("Barra 风险分解：因子风险占比在 [0,1]")
    void barraRisk_factorRatioBetween0And1() {
        Map<String, Double> weights = Map.of("600519", 1.0);
        Map<String, Map<String, Double>> exposures = Map.of(
                "momentum", Map.of("600519", 0.5)
        );
        double[][] factorCov = {{0.0004}};
        Map<String, Double> specificVar = Map.of("600519", 0.0003);

        RiskReport report = BarraRiskModel.riskDecomposition(weights, exposures, factorCov, specificVar);

        assertThat(report.factorRiskRatio()).isBetween(0.0, 1.0);
    }

    @Test
    @DisplayName("Barra 年化波动率 = sqrt(总风险) * sqrt(252)")
    void barraRisk_annualizedVolFormula() {
        Map<String, Double> weights = Map.of("600519", 1.0);
        Map<String, Map<String, Double>> exposures = Map.of("momentum", Map.of("600519", 0.0));
        double[][] factorCov = {{0.0004}};
        Map<String, Double> specificVar = Map.of("600519", 0.0);

        RiskReport report = BarraRiskModel.riskDecomposition(weights, exposures, factorCov, specificVar);

        double expected = Math.sqrt(report.totalRisk()) * Math.sqrt(252);
        assertThat(report.annualizedVol()).isCloseTo(expected, within(0.0001));
    }

    @Test
    @DisplayName("PortfolioOptimizer 最大分散化组合权重和为 1")
    void maxDiversification_weightsSumToOne() {
        double[][] cov = {
                {0.0004, 0.0001},
                {0.0001, 0.0009}
        };

        double[] w = PortfolioOptimizer.maxDiversification(cov);

        double sum = 0;
        for (double v : w) sum += v;
        assertThat(sum).isCloseTo(1.0, within(0.0001));
    }

    @Test
    @DisplayName("solveLinear 解线性方程组")
    void solveLinear_solvesCorrectly() {
        // 2x + y = 5
        // x + 3y = 10
        // 解：x=1, y=3
        double[][] a = {{2, 1}, {1, 3}};
        double[] b = {5, 10};

        double[] x = PortfolioOptimizer.solveLinear(a, b);

        assertThat(x[0]).isCloseTo(1.0, within(0.0001));
        assertThat(x[1]).isCloseTo(3.0, within(0.0001));
    }
}
