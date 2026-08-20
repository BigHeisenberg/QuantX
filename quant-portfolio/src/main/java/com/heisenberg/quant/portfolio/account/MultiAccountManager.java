package com.heisenberg.quant.portfolio.account;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 多账户管理器。
 *
 * 职责：
 *  - 账户 CRUD
 *  - 资金分配（按比例 / 等权 / 自定义）
 *  - 账户间隔离（持仓 / 风控独立）
 *  - 汇总视图（总资产 / 总盈亏 / 账户分布）
 */
@Service
public class MultiAccountManager {

    private static final Logger log = LoggerFactory.getLogger(MultiAccountManager.class);

    private final Map<String, TradingAccount> accounts = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * 创建账户。
     */
    public TradingAccount createAccount(String name, TradingAccount.Type type,
                                        BigDecimal initialCapital, double maxSingleWeight,
                                        double maxDrawdown, int maxPositions) {
        String id = "ACC-" + System.currentTimeMillis();
        TradingAccount acc = TradingAccount.builder()
                .accountId(id).name(name).type(type).status(TradingAccount.Status.ACTIVE)
                .cash(initialCapital).initialCapital(initialCapital).totalAsset(initialCapital)
                .maxSingleWeight(maxSingleWeight).maxDrawdown(maxDrawdown).maxPositions(maxPositions)
                .createdAt(LocalDateTime.now()).updatedAt(LocalDateTime.now())
                .positions(new ArrayList<>()).build();
        accounts.put(id, acc);
        log.info("[account] 创建账户 {} ({}) 资金 {}", name, type, initialCapital);
        return acc;
    }

    public Optional<TradingAccount> get(String accountId) {
        return Optional.ofNullable(accounts.get(accountId));
    }

    public List<TradingAccount> listAll() {
        return List.copyOf(accounts.values());
    }

    public List<TradingAccount> listActive() {
        return accounts.values().stream()
                .filter(a -> a.getStatus() == TradingAccount.Status.ACTIVE).toList();
    }

    /**
     * 资金分配：按比例分配给各账户。
     *
     * @param totalAmount  总资金
     * @param ratios       各账户分配比例（和为 1）
     * @return 分配结果 Map<accountId, amount>
     */
    public Map<String, BigDecimal> allocate(BigDecimal totalAmount, Map<String, Double> ratios) {
        Map<String, BigDecimal> allocation = new LinkedHashMap<>();
        for (Map.Entry<String, Double> e : ratios.entrySet()) {
            BigDecimal amount = totalAmount.multiply(BigDecimal.valueOf(e.getValue()))
                    .setScale(2, RoundingMode.HALF_UP);
            allocation.put(e.getKey(), amount);
            TradingAccount acc = accounts.get(e.getKey());
            if (acc != null) {
                acc.setCash(acc.getCash().add(amount));
                acc.setInitialCapital(acc.getInitialCapital().add(amount));
                acc.setUpdatedAt(LocalDateTime.now());
            }
        }
        log.info("[account] 资金分配 {}", allocation);
        return allocation;
    }

    /**
     * 等权资金分配。
     */
    public Map<String, BigDecimal> allocateEqual(BigDecimal totalAmount) {
        List<String> ids = new ArrayList<>(accounts.keySet());
        if (ids.isEmpty()) return Map.of();
        double ratio = 1.0 / ids.size();
        Map<String, Double> ratios = new LinkedHashMap<>();
        for (String id : ids) ratios.put(id, ratio);
        return allocate(totalAmount, ratios);
    }

    /**
     * 更新持仓。
     */
    public void updatePosition(String accountId, String symbol, int volume,
                               BigDecimal avgCost, BigDecimal currentPrice, String industry) {
        TradingAccount acc = accounts.get(accountId);
        if (acc == null) return;
        List<TradingAccount.AccountPosition> positions = acc.getPositions();
        Optional<TradingAccount.AccountPosition> existing = positions.stream()
                .filter(p -> p.getSymbol().equals(symbol)).findFirst();
        if (existing.isPresent()) {
            TradingAccount.AccountPosition p = existing.get();
            p.setVolume(volume);
            p.setAvgCost(avgCost);
            p.setCurrentPrice(currentPrice);
        } else {
            positions.add(TradingAccount.AccountPosition.builder()
                    .symbol(symbol).volume(volume).avgCost(avgCost)
                    .currentPrice(currentPrice).industry(industry).build());
        }
        acc.setUpdatedAt(LocalDateTime.now());
    }

    /**
     * 汇总视图。
     */
    public AccountSummary summarize() {
        BigDecimal totalAsset = BigDecimal.ZERO;
        BigDecimal totalInitial = BigDecimal.ZERO;
        BigDecimal totalPnl = BigDecimal.ZERO;
        Map<String, BigDecimal> assetByAccount = new LinkedHashMap<>();
        Map<String, BigDecimal> assetByType = new LinkedHashMap<>();

        for (TradingAccount acc : accounts.values()) {
            double mv = acc.totalMarketValue();
            BigDecimal asset = acc.getCash().add(BigDecimal.valueOf(mv));
            totalAsset = totalAsset.add(asset);
            totalInitial = totalInitial.add(acc.getInitialCapital());
            totalPnl = totalPnl.add(BigDecimal.valueOf(acc.totalPnl()));
            assetByAccount.put(acc.getName(), asset);
            assetByType.merge(acc.getType().name(), asset, BigDecimal::add);
        }

        return AccountSummary.builder()
                .totalAccounts(accounts.size())
                .activeAccounts(listActive().size())
                .totalAsset(totalAsset)
                .totalInitialCapital(totalInitial)
                .totalPnl(totalPnl)
                .assetByAccount(assetByAccount)
                .assetByType(assetByType)
                .build();
    }

    /**
     * 账户详情（含持仓）。
     */
    public Map<String, Object> detail(String accountId) {
        TradingAccount acc = accounts.get(accountId);
        if (acc == null) return Map.of();
        return Map.of(
                "accountId", acc.getAccountId(),
                "name", acc.getName(),
                "type", acc.getType(),
                "cash", acc.getCash(),
                "totalAsset", acc.getCash().add(BigDecimal.valueOf(acc.totalMarketValue())),
                "totalPnl", acc.totalPnl(),
                "positions", acc.getPositions()
        );
    }

    // ---------- 汇总 DTO ----------

    @lombok.Data
    @lombok.Builder
    public static class AccountSummary {
        private int totalAccounts;
        private int activeAccounts;
        private BigDecimal totalAsset;
        private BigDecimal totalInitialCapital;
        private BigDecimal totalPnl;
        private Map<String, BigDecimal> assetByAccount;
        private Map<String, BigDecimal> assetByType;
    }
}
