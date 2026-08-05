package com.heisenberg.quant.report.mobile;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 移动端监控服务。
 *
 * 职责：
 *  - APP 推送（极光 / 个推 / Firebase）
 *  - 告警历史管理
 *  - 告警确认 / 静默
 */
@Service
public class MobileMonitorService {

    private static final Logger log = LoggerFactory.getLogger(MobileMonitorService.class);

    private final Map<String, MobileAlert> alerts = new ConcurrentHashMap<>();
    private final Set<String> mutedSymbols = ConcurrentHashMap.newKeySet();
    private final List<String> pushTargets = new java.util.concurrent.CopyOnWriteArrayList<>();

    /**
     * 注册推送目标（用户 token / 手机号 / 邮箱）。
     */
    public void registerTarget(String target) {
        pushTargets.add(target);
    }

    /**
     * 发送告警。
     */
    public MobileAlert sendAlert(MobileAlert.Channel channel, MobileAlert.Priority priority,
                                 String title, String content, String symbol) {
        if (mutedSymbols.contains(symbol)) {
            log.debug("[mobile] 标的 {} 已静默，跳过告警", symbol);
            return null;
        }
        MobileAlert alert = MobileAlert.builder()
                .alertId("ALT-" + System.currentTimeMillis())
                .channel(channel).priority(priority)
                .title(title).content(content)
                .targetUser(pushTargets.isEmpty() ? "admin" : pushTargets.get(0))
                .time(LocalDateTime.now())
                .acknowledged(false)
                .symbol(symbol)
                .build();
        alerts.put(alert.getAlertId(), alert);

        // 推送（生产环境接入极光 / 个推 / Firebase）
        doPush(alert);
        return alert;
    }

    /**
     * 发送紧急告警（全通道）。
     */
    public void sendUrgent(String title, String content, String symbol) {
        for (MobileAlert.Channel c : MobileAlert.Channel.values()) {
            sendAlert(c, MobileAlert.Priority.URGENT, title, content, symbol);
        }
    }

    /**
     * 确认告警。
     */
    public void acknowledge(String alertId) {
        MobileAlert a = alerts.get(alertId);
        if (a != null) a.setAcknowledged(true);
    }

    /**
     * 静默标的（不再告警）。
     */
    public void mute(String symbol) {
        mutedSymbols.add(symbol);
    }

    public void unmute(String symbol) {
        mutedSymbols.remove(symbol);
    }

    public List<MobileAlert> listUnacknowledged() {
        return alerts.values().stream()
                .filter(a -> !a.isAcknowledged())
                .sorted(Comparator.comparing(MobileAlert::getTime).reversed())
                .collect(Collectors.toList());
    }

    public List<MobileAlert> listByPriority(MobileAlert.Priority priority) {
        return alerts.values().stream()
                .filter(a -> a.getPriority() == priority)
                .sorted(Comparator.comparing(MobileAlert::getTime).reversed())
                .collect(Collectors.toList());
    }

    /**
     * 推送实现（占位，生产环境接入真实 SDK）。
     */
    private void doPush(MobileAlert alert) {
        log.info("[mobile] 推送 [{}] {} → {}", alert.getPriority(), alert.getTitle(), alert.getContent());
        // 生产环境：
        //   JPushClient.push(alert.getTargetUser(), alert.getTitle(), alert.getContent());
        // 或 Firebase: FirebaseMessaging.getInstance().send(message);
    }
}
