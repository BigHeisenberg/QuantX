package com.heisenberg.quant.report;

import com.heisenberg.quant.domain.model.BtNav;
import com.heisenberg.quant.domain.model.BtOrder;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/**
 * {@link ReportMetrics} 回测指标计算测试。
 */
class ReportMetricsTest {

    @Test
    @DisplayName("夏普比率：恒定正收益应得正夏普")
    void sharpe_constantPositiveReturns_positiveSharpe() {
        List<BtNav> navs = new ArrayList<>();
        LocalDate date = LocalDate.of(2024, 1, 1);
        // 每日净值增长 0.1%
        for (int i = 0; i < 100; i++) {
            navs.add(BtNav.builder()
                    .tradeDate(date.plusDays(i))
                    .nav(BigDecimal.valueOf(1.0 + i * 0.001))
                    .build());
        }

        double sharpe = ReportMetrics.sharpe(navs, 0.03);

        assertThat(sharpe).isPositive();
    }

    @Test
    @DisplayName("夏普比率：净值不变时夏普为 0")
    void sharpe_flatNav_zeroSharpe() {
        List<BtNav> navs = new ArrayList<>();
        LocalDate date = LocalDate.of(2024, 1, 1);
        for (int i = 0; i < 50; i++) {
            navs.add(BtNav.builder()
                    .tradeDate(date.plusDays(i))
                    .nav(BigDecimal.valueOf(1.0))
                    .build());
        }

        double sharpe = ReportMetrics.sharpe(navs, 0.03);

        assertThat(sharpe).isZero();
    }

    @Test
    @DisplayName("夏普比率：空输入返回 0")
    void sharpe_emptyInput_returnsZero() {
        assertThat(ReportMetrics.sharpe(new ArrayList<>(), 0.03)).isZero();
        assertThat(ReportMetrics.sharpe(null, 0.03)).isZero();
    }

    @Test
    @DisplayName("卡尔玛比率：年化收益 / 最大回撤")
    void calmar_ratioFormula() {
        double calmar = ReportMetrics.calmar(0.20, 0.10);
        assertThat(calmar).isCloseTo(2.0, within(0.0001));
    }

    @Test
    @DisplayName("卡尔玛比率：回撤为 0 时返回 0")
    void calmar_zeroDrawdown_returnsZero() {
        assertThat(ReportMetrics.calmar(0.20, 0.0)).isZero();
    }

    @Test
    @DisplayName("胜率：盈利交易占比")
    void winRate_calculatesCorrectly() {
        List<BtOrder> orders = new ArrayList<>();
        // 3 对买卖：2 赚 1 亏
        orders.add(BtOrder.builder().direction(1).price(BigDecimal.valueOf(100)).build());
        orders.add(BtOrder.builder().direction(-1).price(BigDecimal.valueOf(110)).build()); // 赚
        orders.add(BtOrder.builder().direction(1).price(BigDecimal.valueOf(100)).build());
        orders.add(BtOrder.builder().direction(-1).price(BigDecimal.valueOf(105)).build()); // 赚
        orders.add(BtOrder.builder().direction(1).price(BigDecimal.valueOf(100)).build());
        orders.add(BtOrder.builder().direction(-1).price(BigDecimal.valueOf(90)).build());  // 亏

        double winRate = ReportMetrics.winRate(orders);

        assertThat(winRate).isCloseTo(2.0 / 3.0, within(0.0001));
    }

    @Test
    @DisplayName("胜率：空订单返回 0")
    void winRate_emptyOrders_returnsZero() {
        assertThat(ReportMetrics.winRate(new ArrayList<>())).isZero();
    }

    @Test
    @DisplayName("夏普比率：负收益应得负夏普")
    void sharpe_negativeReturns_negativeSharpe() {
        List<BtNav> navs = new ArrayList<>();
        LocalDate date = LocalDate.of(2024, 1, 1);
        for (int i = 0; i < 100; i++) {
            navs.add(BtNav.builder()
                    .tradeDate(date.plusDays(i))
                    .nav(BigDecimal.valueOf(1.0 - i * 0.001))
                    .build());
        }

        double sharpe = ReportMetrics.sharpe(navs, 0.03);

        assertThat(sharpe).isNegative();
    }
}
