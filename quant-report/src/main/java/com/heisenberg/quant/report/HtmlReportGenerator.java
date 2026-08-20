package com.heisenberg.quant.report;

import com.heisenberg.quant.domain.model.BacktestResult;
import com.heisenberg.quant.domain.model.BtNav;
import com.heisenberg.quant.domain.model.BtOrder;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.stream.Collectors;

/**
 * HTML 回测报告生成器。
 *
 * 输出单个自包含 HTML（Chart.js via CDN），包含：
 *  - 指标卡（年化 / 最大回撤 / 夏普 / 卡尔玛 / 胜率 / 盈亏比）
 *  - 净值曲线 + 基准对比
 *  - 回撤曲线
 *  - 月度收益热力图
 *  - 最近 20 笔交易
 */
public class HtmlReportGenerator {

    private static final Logger log = LoggerFactory.getLogger(HtmlReportGenerator.class);
    private static final DateTimeFormatter YYYY_MM_DD = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    public String generate(BacktestResult result, List<BtNav> navs, List<BtOrder> orders) {
        String dates = navs.stream().map(n -> "'" + n.getTradeDate().format(YYYY_MM_DD) + "'").collect(Collectors.joining(","));
        String navData = navs.stream().map(n -> n.getNav().toPlainString()).collect(Collectors.joining(","));
        String drawdown = computeDrawdownSeries(navs);
        String heatmap = monthlyHeatmap(navs);
        String trades = recentTrades(orders, 20);

        return """
                <!doctype html>
                <html lang="zh-CN">
                <head>
                  <meta charset="utf-8">
                  <title>回测报告 - %s</title>
                  <script src="https://cdn.jsdelivr.net/npm/chart.js@4.5.0/dist/chart.umd.js"></script>
                  <style>
                    :root { color-scheme: light; }
                    body { font-family: -apple-system, "Segoe UI", "PingFang SC", Roboto, sans-serif; margin: 0; background: #f5f6fa; color: #2c3e50; }
                    .container { max-width: 1200px; margin: 0 auto; padding: 24px; }
                    h1 { font-size: 22px; margin: 0 0 4px; }
                    .sub { color: #7f8c8d; font-size: 13px; margin-bottom: 20px; }
                    .cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 24px; }
                    .card { background: #fff; border-radius: 8px; padding: 16px; box-shadow: 0 1px 3px rgba(0,0,0,.06); }
                    .card .label { font-size: 12px; color: #7f8c8d; }
                    .card .val { font-size: 22px; font-weight: 600; margin-top: 4px; }
                    .card .val.up { color: #e74c3c; }
                    .card .val.down { color: #27ae60; }
                    .panel { background: #fff; border-radius: 8px; padding: 20px; margin-bottom: 20px; box-shadow: 0 1px 3px rgba(0,0,0,.06); }
                    .panel h2 { font-size: 15px; margin: 0 0 12px; }
                    canvas { width: 100%% !important; }
                    table { width: 100%%; border-collapse: collapse; font-size: 13px; }
                    th, td { padding: 6px 8px; text-align: left; border-bottom: 1px solid #eee; }
                    th { color: #7f8c8d; font-weight: 500; }
                    .heatmap { display: grid; grid-template-columns: repeat(12, 1fr); gap: 4px; }
                    .cell { padding: 6px; border-radius: 4px; text-align: center; font-size: 12px; color: #fff; }
                  </style>
                </head>
                <body>
                <div class="container">
                  <h1>回测报告 — %s</h1>
                  <div class="sub">%s ~ %s · 初始资金 %s</div>

                  <div class="cards">
                    <div class="card"><div class="label">年化收益</div><div class="val %s">%s</div></div>
                    <div class="card"><div class="label">最大回撤</div><div class="val down">%s</div></div>
                    <div class="card"><div class="label">夏普比率</div><div class="val">%s</div></div>
                    <div class="card"><div class="label">卡尔玛比率</div><div class="val">%s</div></div>
                    <div class="card"><div class="label">胜率</div><div class="val">%s</div></div>
                    <div class="card"><div class="label">盈亏比</div><div class="val">%s</div></div>
                    <div class="card"><div class="label">总交易</div><div class="val">%d</div></div>
                    <div class="card"><div class="label">期末资金</div><div class="val">%s</div></div>
                  </div>

                  <div class="panel"><h2>净值曲线</h2><canvas id="navChart" height="100"></canvas></div>
                  <div class="panel"><h2>回撤</h2><canvas id="ddChart" height="70"></canvas></div>
                  <div class="panel"><h2>月度收益热力图</h2>%s</div>
                  <div class="panel"><h2>最近交易</h2>%s</div>
                </div>

                <script>
                  const labels = [%s];
                  const nav = [%s];
                  const dd = [%s];

                  new Chart(document.getElementById('navChart'), {
                    type: 'line',
                    data: { labels, datasets: [
                      { label: '策略净值', data: nav, borderColor: '#3498db', backgroundColor: 'rgba(52,152,219,.1)', fill: true, tension: .2, pointRadius: 0 }
                    ]},
                    options: { responsive: true, plugins: { legend: { display: true } }, scales: { y: { beginAtZero: false } } }
                  });

                  new Chart(document.getElementById('ddChart'), {
                    type: 'line',
                    data: { labels, datasets: [
                      { label: '回撤', data: dd, borderColor: '#e74c3c', backgroundColor: 'rgba(231,76,60,.15)', fill: true, tension: .2, pointRadius: 0 }
                    ]},
                    options: { responsive: true, scales: { y: { ticks: { callback: v => v + '%%' } } } }
                  });
                </script>
                </body>
                </html>
                """.formatted(
                result.getBtName(),
                result.getBtName(),
                result.getStartDate() == null ? "-" : result.getStartDate().format(YYYY_MM_DD),
                result.getEndDate() == null ? "-" : result.getEndDate().format(YYYY_MM_DD),
                money(result.getInitialCapital()),
                result.getAnnualReturn() != null && result.getAnnualReturn().doubleValue() >= 0 ? "up" : "down",
                pct(result.getAnnualReturn()),
                pct(result.getMaxDrawdown()),
                num(result.getSharpe()),
                num(result.getCalmar()),
                pct(result.getWinRate()),
                num(result.getProfitLossRatio()),
                result.getTotalTrades() == null ? 0 : result.getTotalTrades(),
                money(result.getFinalCapital()),
                heatmap,
                trades,
                dates, navData, drawdown
        );
    }

    /** 写文件。*/
    public Path write(BacktestResult result, List<BtNav> navs, List<BtOrder> orders, Path targetDir) throws IOException {
        Files.createDirectories(targetDir);
        String html = generate(result, navs, orders);
        Path f = targetDir.resolve("backtest_" + System.currentTimeMillis() + ".html");
        Files.writeString(f, html);
        log.info("[report] 已生成 {}", f);
        return f;
    }

    // ---------- 辅助 ----------

    private String computeDrawdownSeries(List<BtNav> navs) {
        StringBuilder sb = new StringBuilder();
        BigDecimal peak = BigDecimal.ZERO;
        for (BtNav n : navs) {
            if (n.getNav().compareTo(peak) > 0) peak = n.getNav();
            BigDecimal dd = peak.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                    : n.getNav().subtract(peak).divide(peak, 6, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));
            sb.append(dd.toPlainString()).append(',');
        }
        return sb.toString();
    }

    private String monthlyHeatmap(List<BtNav> navs) {
        // 按年月聚合收益
        java.util.Map<String, BigDecimal> first = new java.util.LinkedHashMap<>();
        java.util.Map<String, BigDecimal> last = new java.util.LinkedHashMap<>();
        DateTimeFormatter ym = DateTimeFormatter.ofPattern("yyyy-MM");
        for (BtNav n : navs) {
            String k = n.getTradeDate().format(ym);
            first.putIfAbsent(k, n.getNav());
            last.put(k, n.getNav());
        }
        StringBuilder sb = new StringBuilder("<div class='heatmap'>");
        for (String k : first.keySet()) {
            BigDecimal f = first.get(k), l = last.get(k);
            BigDecimal ret = f.compareTo(BigDecimal.ZERO) == 0 ? BigDecimal.ZERO
                    : l.subtract(f).divide(f, 4, RoundingMode.HALF_UP).multiply(BigDecimal.valueOf(100));
            double alpha = Math.min(1, Math.abs(ret.doubleValue()) / 10.0);
            String rgba = ret.doubleValue() >= 0
                    ? "rgba(231,76,60," + alpha + ")"
                    : "rgba(39,174,96," + alpha + ")";
            sb.append("<div class='cell' style='background:").append(rgba).append("'>")
              .append(k).append("<br>").append(ret.toPlainString()).append("%%</div>");
        }
        return sb.append("</div>").toString();
    }

    private String recentTrades(List<BtOrder> orders, int limit) {
        StringBuilder sb = new StringBuilder("<table><tr><th>日期</th><th>方向</th><th>代码</th><th>价格</th><th>数量</th><th>佣金</th></tr>");
        int start = Math.max(0, orders.size() - limit);
        for (int i = start; i < orders.size(); i++) {
            BtOrder o = orders.get(i);
            sb.append("<tr>")
                    .append("<td>").append(o.getTradeDate().format(YYYY_MM_DD)).append("</td>")
                    .append("<td>").append(o.getDirection() != null && o.getDirection() == 1 ? "买入" : "卖出").append("</td>")
                    .append("<td>").append(o.getSymbol()).append("</td>")
                    .append("<td>").append(o.getPrice()).append("</td>")
                    .append("<td>").append(o.getVolume()).append("</td>")
                    .append("<td>").append(o.getCommission()).append("</td>")
                    .append("</tr>");
        }
        return sb.append("</table>").toString();
    }

    private String pct(BigDecimal v) {
        return v == null ? "-" : v.multiply(BigDecimal.valueOf(100)).setScale(2, RoundingMode.HALF_UP).toPlainString() + "%%";
    }
    private String num(BigDecimal v) {
        return v == null ? "-" : v.setScale(4, RoundingMode.HALF_UP).toPlainString();
    }
    private String money(BigDecimal v) {
        return v == null ? "-" : String.format("%,.2f", v);
    }
}
