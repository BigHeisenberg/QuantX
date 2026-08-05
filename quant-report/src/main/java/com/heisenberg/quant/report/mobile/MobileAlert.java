package com.heisenberg.quant.report.mobile;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 移动端告警消息。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class MobileAlert {

    public enum Channel {
        PUSH,       // APP 推送
        SMS,        // 短信
        WECHAT,     // 微信
        EMAIL       // 邮件
    }

    public enum Priority {
        LOW, NORMAL, HIGH, URGENT
    }

    private String alertId;
    private Channel channel;
    private Priority priority;
    private String title;
    private String content;
    private String targetUser;
    private LocalDateTime time;
    private boolean acknowledged;

    // 上下文
    private String symbol;
    private String extraData;
}
