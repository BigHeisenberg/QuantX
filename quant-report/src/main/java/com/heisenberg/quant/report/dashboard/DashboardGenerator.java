package com.heisenberg.quant.report.dashboard;

import com.heisenberg.quant.factor.registry.FactorMetadata;
import com.heisenberg.quant.factor.registry.FactorRegistry;
import com.heisenberg.quant.report.FactorAnalysis;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/**
 * 因子可视化 Dashboard 生成器。
 *
 * 输出单个自包含 HTML（Chart.js），包含：
 *  - 因子注册表总览（健康评分 / 状态 / 类别）
 *  - IC 排名柱状图
 *  - 因子类别分布饼图
 *  - IR vs 相关性散点图（气泡大小 = 健康评分）
 *  - 因子详情表
 */
@Service
public class DashboardGenerator {

    private final FactorRegistry factorRegistry;

    public DashboardGenerator(FactorRegistry factorRegistry) {
        this.factorRegistry = factorRegistry;
    }

    public Path generate(Path targetDir) throws IOException {
        Files.createDirectories(targetDir);
        List<FactorMetadata> factors = factorRegistry.listAll();

        String names = factors.stream().map(f -> "'" + f.getDisplayName() + "'").reduce((a, b) -> a + "," + b).orElse("");
        String healthScores = factors.stream().map(f -> String.valueOf(f.getHealthScore())).reduce((a, b) -> a + "," + b).orElse("");
        String icMeans = factors.stream().map(f -> String.format("%.4f", f.getLastIcMean())).reduce((a, b) -> a + "," + b).orElse("");
        String irs = factors.stream().map(f -> String.format("%.4f", f.getLastIr())).reduce((a, b) -> a + "," + b).orElse("");
        String correlations = factors.stream().map(f -> String.format("%.4f", f.getMaxCorrelation())).reduce((a, b) -> a + "," + b).orElse("");
        String categories = factors.stream().map(f -> "'" + f.getCategory() + "'").reduce((a, b) -> a + "," + b).orElse("");

        String html = String.format("""
                <!doctype html>
                <html lang="zh-CN">
                <head>
                  <meta charset="utf-8">
                  <title>因子可视化 Dashboard</title>
                  <script src="https://cdn.jsdelivr.net/npm/chart.js@4.5.0/dist/chart.umd.js"></script>
                  <style>
                    :root { color-scheme: light; }
                    body { font-family: -apple-system, "Segoe UI", "PingFang SC", Roboto, sans-serif; margin: 0; background: #f5f6fa; color: #2c3e50; }
                    .container { max-width: 1400px; margin: 0 auto; padding: 24px; }
                    h1 { font-size: 24px; margin: 0 0 20px; }
                    .cards { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; margin-bottom: 24px; }
                    .card { background: #fff; border-radius: 8px; padding: 18px; box-shadow: 0 1px 3px rgba(0,0,0,.06); }
                    .card .label { font-size: 12px; color: #7f8c8d; }
                    .card .val { font-size: 26px; font-weight: 600; margin-top: 4px; }
                    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; margin-bottom: 20px; }
                    .panel { background: #fff; border-radius: 8px; padding: 20px; box-shadow: 0 1px 3px rgba(0,0,0,.06); }
                    .panel h2 { font-size: 15px; margin: 0 0 12px; }
                    canvas { width: 100%% !important; }
                    table { width: 100%%; border-collapse: collapse; font-size: 13px; margin-top: 12px; }
                    th, td { padding: 8px; text-align: left; border-bottom: 1px solid #eee; }
                    th { color: #7f8c8d; font-weight: 500; }
                    .badge { padding: 2px 8px; border-radius: 10px; font-size: 11px; color: #fff; }
                    .badge-active { background: #27ae60; }
                    .badge-experimental { background: #f39c12; }
                    .badge-deprecated { background: #95a5a6; }
                    .health-high { color: #27ae60; font-weight: 600; }
                    .health-mid { color: #f39c12; font-weight: 600; }
                    .health-low { color: #e74c3c; font-weight: 600; }
                  </style>
                </head>
                <body>
                <div class="container">
                  <h1>因子可视化 Dashboard</h1>
                  <div class="cards">
                    <div class="card"><div class="label">注册因子数</div><div class="val">%d</div></div>
                    <div class="card"><div class="label">活跃因子</div><div class="val">%d</div></div>
                    <div class="card"><div class="label">平均健康评分</div><div class="val">%d</div></div>
                    <div class="card"><div class="label">平均 IR</div><div class="val">%.3f</div></div>
                  </div>
                  <div class="grid">
                    <div class="panel"><h2>因子健康评分</h2><canvas id="healthChart" height="120"></canvas></div>
                    <div class="panel"><h2>IC 均值排名</h2><canvas id="icChart" height="120"></canvas></div>
                    <div class="panel"><h2>因子类别分布</h2><canvas id="catChart" height="120"></canvas></div>
                    <div class="panel"><h2>IR vs 相关性</h2><canvas id="scatterChart" height="120"></canvas></div>
                  </div>
                  <div class="panel"><h2>因子详情</h2>%s</div>
                </div>
                <script>
                  const names = [%s];
                  const health = [%s];
                  const ic = [%s];
                  const ir = [%s];
                  const corr = [%s];
                  const cats = [%s];

                  new Chart(document.getElementById('healthChart'), {
                    type: 'bar',
                    data: { labels: names, datasets: [{ label: '健康评分', data: health,
                      backgroundColor: health.map(v => v >= 70 ? '#27ae60' : v >= 50 ? '#f39c12' : '#e74c3c') }] },
                    options: { responsive: true, scales: { y: { beginAtZero: true, max: 100 } } }
                  });

                  new Chart(document.getElementById('icChart'), {
                    type: 'bar',
                    data: { labels: names, datasets: [{ label: 'IC 均值', data: ic,
                      backgroundColor: '#3498db' }] },
                    options: { responsive: true, indexAxis: 'y' }
                  });

                  const catCounts = {};
                  cats.forEach(c => catCounts[c] = (catCounts[c] || 0) + 1);
                  new Chart(document.getElementById('catChart'), {
                    type: 'doughnut',
                    data: { labels: Object.keys(catCounts),
                      datasets: [{ data: Object.values(catCounts),
                        backgroundColor: ['#3498db','#e74c3c','#27ae60','#f39c12','#9b59b6','#1abc9c','#e67e22','#34495e'] }] },
                    options: { responsive: true }
                  });

                  new Chart(document.getElementById('scatterChart'), {
                    type: 'bubble',
                    data: { datasets: [{
                      label: '因子',
                      data: names.map((n, i) => ({ x: corr[i], y: ir[i], r: Math.max(5, health[i] / 10) })),
                      backgroundColor: 'rgba(52,152,219,0.6)'
                    }] },
                    options: { responsive: true,
                      scales: { x: { title: { display: true, text: '最大相关系数' } },
                               y: { title: { display: true, text: 'IR' } } } }
                  });
                </script>
                </body>
                </html>
                """,
                factors.size(),
                factorRegistry.listActive().size(),
                (int) factors.stream().mapToInt(FactorMetadata::healthScore).average().orElse(0),
                factors.stream().mapToDouble(FactorMetadata::getLastIr).average().orElse(0),
                buildTable(factors),
                names, healthScores, icMeans, irs, correlations, categories
        );

        Path f = targetDir.resolve("dashboard_" + System.currentTimeMillis() + ".html");
        Files.writeString(f, html);
        return f;
    }

    private String buildTable(List<FactorMetadata> factors) {
        StringBuilder sb = new StringBuilder("<table><tr><th>因子</th><th>类别</th><th>状态</th><th>IC</th><th>IR</th><th>t</th><th>健康</th></tr>");
        for (FactorMetadata f : factors) {
            String badgeClass = f.getStatus() == FactorMetadata.Status.ACTIVE ? "badge-active"
                    : f.getStatus() == FactorMetadata.Status.EXPERIMENTAL ? "badge-experimental" : "badge-deprecated";
            String healthClass = f.getHealthScore() >= 70 ? "health-high" : f.getHealthScore() >= 50 ? "health-mid" : "health-low";
            sb.append(String.format("<tr><td>%s</td><td>%s</td><td><span class='badge %s'>%s</span></td><td>%.4f</td><td>%.4f</td><td>%.2f</td><td class='%s'>%d</td></tr>",
                    f.getDisplayName(), f.getCategory(), badgeClass, f.getStatus(),
                    f.getLastIcMean(), f.getLastIr(), f.getLastTStat(), healthClass, f.getHealthScore()));
        }
        return sb.append("</table>").toString();
    }
}
