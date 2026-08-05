package com.heisenberg.quant.portfolio;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * {@link Account} 账户与持仓测试。
 */
class AccountTest {

    private Account account;

    @BeforeEach
    void setUp() {
        account = Account.of(BigDecimal.valueOf(1_000_000));
    }

    @Test
    @DisplayName("初始资金等于现金，持仓为空")
    void of_initialState() {
        assertThat(account.getCash()).isEqualByComparingTo(BigDecimal.valueOf(1_000_000));
        assertThat(account.getPositions()).isEmpty();
    }

    @Test
    @DisplayName("买入后现金减少、持仓增加")
    void applyBuy_cashDecreasesPositionIncreases() {
        BigDecimal price = BigDecimal.valueOf(100);
        int volume = 1000;
        BigDecimal cost = price.multiply(BigDecimal.valueOf(volume));
        BigDecimal commission = cost.multiply(BigDecimal.valueOf(0.00025));
        BigDecimal total = cost.add(commission);

        account.applyBuy("600519", volume, price, total);

        assertThat(account.getCash()).isEqualByComparingTo(BigDecimal.valueOf(1_000_000).subtract(total));
        assertThat(account.getPositions()).containsKey("600519");
        assertThat(account.getPositions().get("600519").getVolume()).isEqualTo(1000);
    }

    @Test
    @DisplayName("卖出后现金增加、持仓减少")
    void applySell_cashIncreasesPositionDecreases() {
        // 先买入
        BigDecimal price = BigDecimal.valueOf(100);
        account.applyBuy("600519", 1000, price, price.multiply(BigDecimal.valueOf(1000)));

        BigDecimal sellPrice = BigDecimal.valueOf(110);
        BigDecimal proceeds = sellPrice.multiply(BigDecimal.valueOf(500));
        BigDecimal commission = proceeds.multiply(BigDecimal.valueOf(0.00025));
        BigDecimal net = proceeds.subtract(commission);

        account.applySell("600519", 500, sellPrice, net);

        assertThat(account.getPositions().get("600519").getVolume()).isEqualTo(500);
    }

    @Test
    @DisplayName("清仓后持仓被移除")
    void applySell_fullPosition_removed() {
        BigDecimal price = BigDecimal.valueOf(100);
        account.applyBuy("600519", 1000, price, price.multiply(BigDecimal.valueOf(1000)));
        account.applySell("600519", 1000, price, price.multiply(BigDecimal.valueOf(1000)));

        assertThat(account.getPositions()).doesNotContainKey("600519");
    }

    @Test
    @DisplayName("equity = 现金 + 持仓市值")
    void equity_equalsCashPlusMarketValue() {
        BigDecimal price = BigDecimal.valueOf(100);
        account.applyBuy("600519", 1000, price, price.multiply(BigDecimal.valueOf(1000)));

        Map<String, BigDecimal> priceMap = new HashMap<>();
        priceMap.put("600519", BigDecimal.valueOf(120));

        BigDecimal equity = account.equity(priceMap);
        BigDecimal expected = account.getCash().add(BigDecimal.valueOf(120 * 1000));

        assertThat(equity).isEqualByComparingTo(expected);
    }

    @Test
    @DisplayName("多次买入后均价正确")
    void applyBuy_multipleAvgCostCorrect() {
        BigDecimal price1 = BigDecimal.valueOf(100);
        account.applyBuy("600519", 1000, price1, price1.multiply(BigDecimal.valueOf(1000)));

        BigDecimal price2 = BigDecimal.valueOf(120);
        account.applyBuy("600519", 1000, price2, price2.multiply(BigDecimal.valueOf(1000)));

        // 均价 = (100*1000 + 120*1000) / 2000 = 110
        BigDecimal avgCost = account.getPositions().get("600519").getAvgCost();
        assertThat(avgCost.doubleValue()).isCloseTo(110.0, org.assertj.core.data.Offset.offset(0.01));
    }

    @Test
    @DisplayName("positions 默认不为 null")
    void positions_defaultNotNull() {
        Account acc = Account.of(BigDecimal.valueOf(100));
        assertThat(acc.getPositions()).isNotNull();
    }
}
