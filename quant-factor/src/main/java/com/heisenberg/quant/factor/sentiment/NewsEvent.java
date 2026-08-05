package com.heisenberg.quant.factor.sentiment;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * 新闻事件。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NewsEvent {

    public enum Sentiment {
        VERY_POSITIVE, POSITIVE, NEUTRAL, NEGATIVE, VERY_NEGATIVE
    }

    public enum Category {
        EARNINGS,        // 财报
        POLICY,          // 政策
        MERGER,          // 并购
        EXECUTIVE,       // 高管变动
        INDUSTRY,        // 行业
        MACRO,           // 宏观
        RUMOR            // 传闻
    }

    private String newsId;
    private String symbol;
    private String title;
    private String source;
    private LocalDateTime time;
    private Sentiment sentiment;
    private double sentimentScore;  // -1 到 1
    private Category category;
    private double relevance;       // 相关性（0-1）
}
