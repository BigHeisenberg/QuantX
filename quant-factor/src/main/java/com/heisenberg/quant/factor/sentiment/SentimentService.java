package com.heisenberg.quant.factor.sentiment;

import com.heisenberg.quant.factor.sentiment.NewsEvent.Sentiment;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;

/**
 * 舆情分析服务。
 *
 * 核心能力：
 *  1. 新闻情感打分（调用 Python NLP 模型）
 *  2. 情感因子计算（滚动窗口情感均值 / 情感动量）
 *  3. 事件驱动策略（重大利好 / 利空事件触发交易信号）
 */
@Service
public class SentimentService {

    @Value("${sentiment.python-path:python}")
    private String pythonPath;

    @Value("${sentiment.script:sentiment_nlp.py}")
    private String scriptPath;

    private final List<NewsEvent> newsBuffer = new ArrayList<>();

    /**
     * 分析单条新闻情感（调用 Python NLP）。
     */
    public NewsEvent analyze(String symbol, String title, String source) {
        // 简化：用关键词打分（生产环境调用 Python BERT / LLM）
        double score = keywordScore(title);
        Sentiment sentiment = scoreToSentiment(score);
        NewsEvent event = NewsEvent.builder()
                .newsId("NEWS-" + System.currentTimeMillis())
                .symbol(symbol).title(title).source(source)
                .time(LocalDateTime.now())
                .sentiment(sentiment).sentimentScore(score)
                .relevance(1.0)
                .build();
        newsBuffer.add(event);
        return event;
    }

    /**
     * 计算情感因子（滚动窗口）。
     *
     * @param symbol  标的
     * @param days    窗口天数
     * @return 情感因子值（-1 到 1）
     */
    public double sentimentFactor(String symbol, int days) {
        LocalDateTime cutoff = LocalDateTime.now().minusDays(days);
        return newsBuffer.stream()
                .filter(n -> n.getSymbol().equals(symbol) && n.getTime().isAfter(cutoff))
                .mapToDouble(NewsEvent::getSentimentScore)
                .average().orElse(0);
    }

    /**
     * 情感动量（近期情感变化趋势）。
     */
    public double sentimentMomentum(String symbol, int recentDays, int olderDays) {
        double recent = sentimentFactor(symbol, recentDays);
        double older = sentimentFactor(symbol, olderDays);
        return recent - older;
    }

    /**
     * 事件驱动信号。
     */
    public String eventSignal(String symbol) {
        double sf = sentimentFactor(symbol, 5);
        if (sf > 0.5) return "STRONG_BUY";
        if (sf > 0.2) return "BUY";
        if (sf < -0.5) return "STRONG_SELL";
        if (sf < -0.2) return "SELL";
        return "HOLD";
    }

    /**
     * 关键词打分（简化版，生产环境用 NLP）。
     */
    private double keywordScore(String title) {
        String t = title.toLowerCase();
        double score = 0;
        String[] pos = {"利好", "增长", "超预期", "创新高", "分红", "增持", "突破", "大涨", "利好"};
        String[] neg = {"利空", "下滑", "不及预期", "违规", "减持", "退市", "大跌", "调查", "亏损"};
        for (String p : pos) if (t.contains(p)) score += 0.2;
        for (String n : neg) if (t.contains(n)) score -= 0.2;
        return Math.max(-1, Math.min(1, score));
    }

    private Sentiment scoreToSentiment(double score) {
        if (score > 0.6) return Sentiment.VERY_POSITIVE;
        if (score > 0.2) return Sentiment.POSITIVE;
        if (score > -0.2) return Sentiment.NEUTRAL;
        if (score > -0.6) return Sentiment.NEGATIVE;
        return Sentiment.VERY_NEGATIVE;
    }
}
