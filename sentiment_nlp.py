#!/usr/bin/env python3
"""
新闻情感分析脚本 —— 由 Java SentimentService 调用。

用法：
  python sentiment_nlp.py --text "公司业绩超预期增长 50%"

输出 JSON：{"score": 0.8, "sentiment": "VERY_POSITIVE"}

依赖：transformers（可选，未安装时用关键词打分）
"""
import argparse
import json
import sys

# 可选：BERT 情感模型
try:
    from transformers import pipeline
    nlp = pipeline("sentiment-analysis", model="uer/roberta-base-finetuned-chinanews-chinese")
    HAS_BERT = True
except Exception:
    HAS_BERT = False


def keyword_score(text: str) -> float:
    """关键词打分（未安装 transformers 时的回退）。"""
    pos = ["利好", "增长", "超预期", "创新高", "分红", "增持", "突破", "大涨", "盈利"]
    neg = ["利空", "下滑", "不及预期", "违规", "减持", "退市", "大跌", "调查", "亏损"]
    score = 0
    for p in pos:
        if p in text:
            score += 0.2
    for n in neg:
        if n in text:
            score -= 0.2
    return max(-1.0, min(1.0, score))


def bert_score(text: str) -> float:
    """BERT 情感打分。"""
    try:
        result = nlp(text[:512])[0]
        label = result["label"]
        conf = result["score"]
        if label == "positive":
            return conf
        elif label == "negative":
            return -conf
        return 0
    except Exception:
        return keyword_score(text)


def score_to_sentiment(score: float) -> str:
    if score > 0.6:
        return "VERY_POSITIVE"
    if score > 0.2:
        return "POSITIVE"
    if score > -0.2:
        return "NEUTRAL"
    if score > -0.6:
        return "NEGATIVE"
    return "VERY_NEGATIVE"


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--text", required=True)
    args = parser.parse_args()

    score = bert_score(args.text) if HAS_BERT else keyword_score(args.text)
    result = {"score": round(score, 4), "sentiment": score_to_sentiment(score), "model": "bert" if HAS_BERT else "keyword"}
    print(json.dumps(result, ensure_ascii=False))


if __name__ == "__main__":
    main()
