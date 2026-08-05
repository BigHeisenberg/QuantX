package com.heisenberg.quant.report;

import com.heisenberg.quant.domain.model.BtNav;
import com.heisenberg.quant.domain.model.BtOrder;
import org.apache.commons.math3.stat.descriptive.DescriptiveStatistics;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

/**
 * 回测报告指标：夏普 / 卡尔玛 / 胜率 / 盈亏比。
 */
public final class ReportMetrics {

    private ReportMetrics() {}

    /** 夏普比率（年化，无风险利率默认 3%）。*/
    public static double sharpe(List<BtNav> navs, double riskFreeRate) {
        if (navs == null || navs.size() < 2) return 0;
        double[] returns = new double[navs.size() - 1];
        for (int i = 1; i < navs.size(); i++) {
            double prev = navs.get(i - 1).getNav().doubleValue();
            double cur = navs.get(i).getNav().doubleValue();
            returns[i - 1] = prev == 0 ? 0 : (cur - prev) / prev;
        }
        DescriptiveStatistics ds = new DescriptiveStatistics(returns);
        double mean = ds.getMean();
        double std = ds.getStandardDeviation();
        if (std == 0) return 0;
        double dailyRf = riskFreeRate / 252;
        return (mean - dailyRf) / std * Math.sqrt(252);
    }

    /** 卡尔玛比率 = 年化收益 / 最大回撤。*/
    public static double calmar(double annualReturn, double maxDrawdown) {
        return maxDrawdown == 0 ? 0 : annualReturn / maxDrawdown;
    }

    /** 胜率。*/
    public static double winRate(List<BtOrder> orders) {
        int win = 0, total = 0;
        // 简化：配对相邻买卖
        for (int i = 0; i + 1 < orders.size(); i += 2) {
            BtOrder buy = orders.get(i);
            BtOrder sell = orders.get(i + 1);
            if (sell.getPrice().compareTo(buy.getPrice()) > 0) win++;
            total++;
        }
        return total == 0 ? 0 : (double) win / total;
    }
}
