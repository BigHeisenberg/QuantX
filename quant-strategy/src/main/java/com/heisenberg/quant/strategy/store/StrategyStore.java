package com.heisenberg.quant.strategy.store;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 策略商店服务。
 *
 * 职责：
 *  - 策略版本管理（创建 / 更新 / 部署 / 下线）
 *  - 回测对比（多策略横向比较）
 *  - 策略推荐（按夏普 / 收益排序）
 */
@Service
public class StrategyStore {

    private static final Logger log = LoggerFactory.getLogger(StrategyStore.class);

    private final Map<String, List<StrategyVersion>> strategies = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 创建策略版本。
     */
    public StrategyVersion create(String name, String version, String description,
                                  String author, Map<String, Object> parameters) {
        String id = UUID.randomUUID().toString().substring(0, 8);
        StrategyVersion sv = StrategyVersion.builder()
                .strategyId(id).name(name).version(version)
                .description(description).status(StrategyVersion.Status.DRAFT)
                .author(author).parameters(parameters)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now())
                .build();
        strategies.computeIfAbsent(name, k -> new ArrayList<>()).add(sv);
        log.info("[store] 创建策略 {} v{}", name, version);
        return sv;
    }

    /**
     * 更新回测结果。
     */
    public void updateBacktest(String strategyId, double sharpe, double ret, double drawdown, String period) {
        for (List<StrategyVersion> list : strategies.values()) {
            for (StrategyVersion sv : list) {
                if (sv.getStrategyId().equals(strategyId)) {
                    sv.setBacktestSharpe(sharpe);
                    sv.setBacktestReturn(ret);
                    sv.setBacktestDrawdown(drawdown);
                    sv.setBacktestPeriod(period);
                    sv.setStatus(StrategyVersion.Status.VALIDATED);
                    sv.setUpdatedAt(LocalDateTime.now());
                    return;
                }
            }
        }
    }

    /**
     * 部署策略。
     */
    public void deploy(String strategyId) {
        for (List<StrategyVersion> list : strategies.values()) {
            for (StrategyVersion sv : list) {
                if (sv.getStrategyId().equals(strategyId)) {
                    // 同策略旧版本下线
                    list.forEach(v -> v.setStatus(StrategyVersion.Status.DEPRECATED));
                    sv.setStatus(StrategyVersion.Status.DEPLOYED);
                    sv.setUpdatedAt(LocalDateTime.now());
                    log.info("[store] 部署策略 {}", sv.getFullName());
                    return;
                }
            }
        }
    }

    public List<StrategyVersion> listAll() {
        return strategies.values().stream().flatMap(List::stream).collect(Collectors.toList());
    }

    public List<StrategyVersion> listDeployed() {
        return listAll().stream()
                .filter(s -> s.getStatus() == StrategyVersion.Status.DEPLOYED)
                .collect(Collectors.toList());
    }

    /**
     * 多策略回测对比。
     */
    public Map<String, Object> compare(String... strategyIds) {
        List<StrategyVersion> selected = listAll().stream()
                .filter(s -> Arrays.asList(strategyIds).contains(s.getStrategyId()))
                .collect(Collectors.toList());

        List<Map<String, Object>> rows = new ArrayList<>();
        for (StrategyVersion sv : selected) {
            rows.add(Map.of(
                    "id", sv.getStrategyId(),
                    "name", sv.getFullName(),
                    "sharpe", sv.getBacktestSharpe(),
                    "return", sv.getBacktestReturn(),
                    "drawdown", sv.getBacktestDrawdown()
            ));
        }
        rows.sort((a, b) -> Double.compare((double) b.get("sharpe"), (double) a.get("sharpe")));
        return Map.of("code", 0, "comparison", rows);
    }

    /**
     * 推荐策略（按夏普降序）。
     */
    public List<StrategyVersion> recommend(int topN) {
        return listAll().stream()
                .filter(s -> s.getStatus() == StrategyVersion.Status.VALIDATED
                        || s.getStatus() == StrategyVersion.Status.DEPLOYED)
                .sorted(Comparator.comparingDouble(StrategyVersion::getBacktestSharpe).reversed())
                .limit(topN)
                .collect(Collectors.toList());
    }
}
