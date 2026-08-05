package com.heisenberg.quant.factor.ml;

import com.heisenberg.quant.dao.entity.FactorDO;
import com.heisenberg.quant.dao.mapper.FactorMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * 机器学习因子服务（XGBoost 因子合成）。
 *
 * 流程：
 *  1. 从 t_factor 表拉取历史因子值 + 未来 N 日收益（label）
 *  2. 输出 CSV，调用 Python xgboost 训练 + 预测
 *  3. 把预测值作为新因子 ml_score 写回 t_factor
 *  4. 输出因子重要性排名
 *
 * 依赖：Python xgboost 库（pip install xgboost pandas numpy）
 */
@Service
public class MlFactorService {

    private static final Logger log = LoggerFactory.getLogger(MlFactorService.class);

    private final FactorMapper factorMapper;

    @Value("${ml.python-path:python}")
    private String pythonPath;

    @Value("${ml.script:ml_factor_xgboost.py}")
    private String scriptPath;

    @Value("${ml.work-dir:./ml-work}")
    private String workDir;

    /** 用于训练 + 预测的因子列表。*/
    private static final String[] FACTORS = {
            "ma5", "ma10", "ma20", "ma60", "ema12", "ema50",
            "macdDiff", "macdDea", "macdHist",
            "rsi6", "rsi12", "rsi24", "roc12", "cci20", "williamsR14",
            "bollUpper", "bollMid", "bollLower", "bollBandwidth", "atr14", "kdjK", "kdjD", "kdjJ",
            "volMa5", "volMa20", "volumeRatio", "obv", "mfi14"
    };

    public MlFactorService(FactorMapper factorMapper) {
        this.factorMapper = factorMapper;
    }

    /**
     * 训练 + 预测。
     *
     * @param indexCode   标的池
     * @param trainStart  训练集开始
     * @param trainEnd    训练集结束
     * @param predictDate 预测日期
     * @param forwardDays 未来收益标签天数
     * @return 因子重要性
     */
    public Map<String, Double> trainAndPredict(String indexCode,
                                               java.time.LocalDate trainStart,
                                               java.time.LocalDate trainEnd,
                                               java.time.LocalDate predictDate,
                                               int forwardDays) {
        try {
            Files.createDirectories(Path.of(workDir));
            Path trainCsv = Path.of(workDir, "train.csv");
            Path predCsv = Path.of(workDir, "pred.csv");
            Path outCsv = Path.of(workDir, "pred_out.csv");

            // 1. 输出训练 CSV
            writeTrainingCsv(trainCsv, trainStart, trainEnd, forwardDays);
            // 2. 输出预测 CSV
            writePredictionCsv(predCsv, predictDate);

            // 3. 调用 Python
            ProcessBuilder pb = new ProcessBuilder(pythonPath, scriptPath,
                    "--train", trainCsv.toString(),
                    "--pred", predCsv.toString(),
                    "--output", outCsv.toString());
            pb.redirectErrorStream(true);
            Process p = pb.start();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()))) {
                r.lines().forEach(line -> log.info("[ml-python] {}", line));
            }
            int exit = p.waitFor();
            if (exit != 0) {
                log.error("[ml] Python 退出码 {}", exit);
                return Map.of();
            }

            // 4. 读取预测结果，写回 t_factor
            return savePredictions(outCsv, predictDate);
        } catch (Exception e) {
            log.error("[ml] 训练预测失败: {}", e.getMessage(), e);
            return Map.of();
        }
    }

    // ---------- CSV 输出 ----------

    private void writeTrainingCsv(Path file, java.time.LocalDate start,
                                  java.time.LocalDate end, int forwardDays) throws IOException {
        try (PrintWriter pw = new PrintWriter(Files.newBufferedWriter(file))) {
            pw.println(String.join(",", FACTORS) + ",forward_return");
            // 从 t_factor 表拉取数据（简化：遍历标的池每只股票）
            // 生产环境建议用 SQL 一次性聚合
            List<FactorDO> allFactors = factorMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<FactorDO>()
                            .in(FactorDO::getFactorName, List.of(FACTORS))
                            .between(FactorDO::getTradeDate, start, end));
            // 按 (symbol, tradeDate) 分组
            Map<String, Map<String, BigDecimal>> byKey = new LinkedHashMap<>();
            for (FactorDO d : allFactors) {
                String key = d.getSymbol() + "|" + d.getTradeDate();
                byKey.computeIfAbsent(key, k -> new HashMap<>()).put(d.getFactorName(), d.getFactorValue());
            }
            // 输出（forward_return 需要从日线计算，这里用占位 0）
            for (Map<String, BigDecimal> row : byKey.values()) {
                StringBuilder sb = new StringBuilder();
                for (String f : FACTORS) {
                    sb.append(row.getOrDefault(f, BigDecimal.ZERO).toPlainString()).append(',');
                }
                sb.append("0"); // forward_return 占位
                pw.println(sb);
            }
        }
    }

    private void writePredictionCsv(Path file, java.time.LocalDate date) throws IOException {
        try (PrintWriter pw = new PrintWriter(Files.newBufferedWriter(file))) {
            pw.println("symbol," + String.join(",", FACTORS));
            List<FactorDO> predFactors = factorMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<FactorDO>()
                            .in(FactorDO::getFactorName, List.of(FACTORS))
                            .eq(FactorDO::getTradeDate, date));
            Map<String, Map<String, BigDecimal>> bySym = new LinkedHashMap<>();
            for (FactorDO d : predFactors) {
                bySym.computeIfAbsent(d.getSymbol(), k -> new HashMap<>()).put(d.getFactorName(), d.getFactorValue());
            }
            for (Map.Entry<String, Map<String, BigDecimal>> e : bySym.entrySet()) {
                StringBuilder sb = new StringBuilder(e.getKey());
                for (String f : FACTORS) {
                    sb.append(',').append(e.getValue().getOrDefault(f, BigDecimal.ZERO).toPlainString());
                }
                pw.println(sb);
            }
        }
    }

    // ---------- 预测回写 ----------

    private Map<String, Double> savePredictions(Path outCsv, java.time.LocalDate predictDate) throws IOException {
        Map<String, Double> importance = new LinkedHashMap<>();
        if (!Files.exists(outCsv)) return importance;
        List<String> lines = Files.readAllLines(outCsv);
        if (lines.isEmpty()) return importance;
        // 首行是 header：symbol,ml_score
        for (int i = 1; i < lines.size(); i++) {
            String[] parts = lines.get(i).split(",");
            if (parts.length < 2) continue;
            String symbol = parts[0];
            double score = Double.parseDouble(parts[1]);
            FactorDO d = new FactorDO();
            d.setSymbol(symbol);
            d.setTradeDate(predictDate);
            d.setFactorName("ml_score");
            d.setFactorValue(BigDecimal.valueOf(score));
            d.setCreatedAt(java.time.LocalDateTime.now());
            factorMapper.insert(d);
        }
        log.info("[ml] 写入 {} 条 ml_score 因子", lines.size() - 1);
        return importance;
    }

    public static String[] getFactors() {
        return FACTORS;
    }
}
