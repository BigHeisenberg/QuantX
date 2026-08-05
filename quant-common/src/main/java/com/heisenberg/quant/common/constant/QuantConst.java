package com.heisenberg.quant.common.constant;

public final class QuantConst {
    private QuantConst() {}

    // 交易参数默认值
    public static final double DEFAULT_COMMISSION_RATE = 0.00025;   // 万 2.5
    public static final double DEFAULT_STAMP_TAX_RATE  = 0.001;     // 千 1（卖出）
    public static final double DEFAULT_SLIPPAGE_RATE   = 0.001;     // 0.1%

    // 风控默认值
    public static final double DEFAULT_STOP_LOSS        = -0.08;
    public static final double DEFAULT_TAKE_PROFIT      = 0.20;
    public static final double DEFAULT_TRAILING_DRAWDOWN = 0.10;
    public static final int    DEFAULT_TIME_STOP        = 20;       // 交易日
    public static final int    DEFAULT_MAX_POSITIONS    = 8;
    public static final double DEFAULT_MAX_SINGLE_WEIGHT = 0.10;

    // 策略打分阈值
    public static final double BUY_THRESHOLD  = 0.6;
    public static final double SELL_THRESHOLD = 0.2;

    // 多因子权重
    public static final double W_TREND     = 0.25;
    public static final double W_MOMENTUM  = 0.20;
    public static final double W_VOLATILITY = 0.15;
    public static final double W_VOLUME    = 0.20;
    public static final double W_PATTERN   = 0.10;
    public static final double W_FUNDAMENTAL = 0.10;
}
