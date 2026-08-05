#!/usr/bin/env python3
"""
XGBoost 因子合成脚本 —— 由 Java MlFactorService 调用。

用法：
  python ml_factor_xgboost.py --train train.csv --pred pred.csv --output pred_out.csv

输入 CSV：
  train.csv：factor1,factor2,...,forward_return
  pred.csv：factor1,factor2,...

输出 CSV：
  pred_out.csv：symbol,ml_score
  importance.csv：feature,importance

依赖：xgboost, pandas, numpy
"""
import argparse
import json
import os
import sys

import numpy as np
import pandas as pd

try:
    import xgboost as xgb
    HAS_XGB = True
except ImportError:
    HAS_XGB = False
    print("xgboost 未安装，使用线性回归占位", file=sys.stderr)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--train", required=True)
    parser.add_argument("--pred", required=True)
    parser.add_argument("--output", required=True)
    parser.add_argument("--forward-days", type=int, default=5)
    args = parser.parse_args()

    # 1. 加载数据
    train = pd.read_csv(args.train)
    pred = pd.read_csv(args.pred)

    feature_cols = [c for c in train.columns if c not in ("forward_return", "symbol", "trade_date")]
    X_train = train[feature_cols].fillna(0)
    y_train = train["forward_return"]
    X_pred = pred[feature_cols].fillna(0)

    # 2. 训练
    if HAS_XGB:
        model = xgb.XGBRegressor(
            n_estimators=200, max_depth=4, learning_rate=0.05,
            subsample=0.8, colsample_bytree=0.8, reg_alpha=0.1, reg_lambda=1.0,
            random_state=42, verbosity=0
        )
        model.fit(X_train, y_train)
        predictions = model.predict(X_pred)
        # 因子重要性
        imp = model.feature_importances_
        importance = dict(zip(feature_cols, imp.tolist()))
    else:
        # 占位：简单线性组合
        weights = np.ones(len(feature_cols)) / len(feature_cols)
        predictions = X_pred.values @ weights
        importance = dict(zip(feature_cols, weights.tolist()))

    # 3. 输出预测
    out = pd.DataFrame({"symbol": pred.get("symbol", range(len(pred))), "ml_score": predictions})
    out.to_csv(args.output, index=False)

    # 4. 输出重要性
    imp_path = args.output.replace(".csv", "_importance.csv")
    pd.DataFrame({"feature": list(importance.keys()), "importance": list(importance.values())})\
        .sort_values("importance", ascending=False).to_csv(imp_path, index=False)

    print(json.dumps({"code": 0, "msg": "ok", "n_train": len(train), "n_pred": len(pred),
                      "top3": sorted(importance.items(), key=lambda x: -x[1])[:3]}))


if __name__ == "__main__":
    main()
