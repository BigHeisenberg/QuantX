package com.heisenberg.quant.backtest.accelerator;

/**
 * 回测加速引擎（C++ JNI 实现）。
 *
 * 核心思路：把回测最内层的"逐 Bar 遍历 + 净值计算"用 C++ 实现，
 * 通过 JNI 调用，比纯 Java 快 5-10 倍（尤其全市场 5000 只股票 × 10 年）。
 *
 * 使用方式：
 *   1. 编译 native 库：cd accelerator && ./build.sh（Linux）或 build.bat（Windows）
 *   2. 启动 JVM 时指定 -Djava.library.path=./accelerator
 *   3. 调用 BacktestAccelerator.run()
 *
 * 若 native 库未加载，自动降级为纯 Java 实现。
 */
public class BacktestAccelerator {

    private static final boolean NATIVE_LOADED;

    static {
        boolean loaded = false;
        try {
            System.loadLibrary("backtest_accel");
            loaded = true;
        } catch (UnsatisfiedLinkError e) {
            System.out.println("[accel] native 库未加载，使用 Java 回退: " + e.getMessage());
        }
        NATIVE_LOADED = loaded;
    }

    /**
     * 运行加速回测。
     *
     * @param closeMatrix  收盘价矩阵 [股票数][交易日数]
     * @param signalMatrix 信号矩阵   [股票数][交易日数]  1=买 -1=卖 0=持有
     * @param initialCapital 初始资金
     * @param commissionRate 佣金率
     * @param slippageRate   滑点率
     * @return 净值序列（长度 = 交易日数）
     */
    public static double[] run(double[][] closeMatrix, int[][] signalMatrix,
                               double initialCapital, double commissionRate, double slippageRate) {
        if (NATIVE_LOADED) {
            return nativeRun(closeMatrix, signalMatrix, initialCapital, commissionRate, slippageRate);
        }
        return javaRun(closeMatrix, signalMatrix, initialCapital, commissionRate, slippageRate);
    }

    // ---------- JNI native 方法 ----------
    private static native double[] nativeRun(double[][] closeMatrix, int[][] signalMatrix,
                                             double initialCapital, double commissionRate, double slippageRate);

    // ---------- Java 回退 ----------
    static double[] javaRun(double[][] closeMatrix, int[][] signalMatrix,
                            double initialCapital, double commissionRate, double slippageRate) {
        int stocks = closeMatrix.length;
        int days = closeMatrix[0].length;
        double[] nav = new double[days];
        double cash = initialCapital;
        int[] positions = new int[stocks];
        double[] avgCost = new double[stocks];

        for (int d = 0; d < days; d++) {
            // 处理信号
            for (int s = 0; s < stocks; s++) {
                double price = closeMatrix[s][d];
                if (price <= 0) continue;
                if (signalMatrix[s][d] == 1 && positions[s] == 0) {
                    int vol = (int) (cash * 0.1 / price / 100) * 100;
                    if (vol > 0) {
                        double cost = price * vol * (1 + commissionRate + slippageRate);
                        if (cost <= cash) {
                            cash -= cost;
                            positions[s] = vol;
                            avgCost[s] = price;
                        }
                    }
                } else if (signalMatrix[s][d] == -1 && positions[s] > 0) {
                    double proceeds = price * positions[s] * (1 - commissionRate - slippageRate);
                    cash += proceeds;
                    positions[s] = 0;
                }
            }
            // 估值
            double mv = 0;
            for (int s = 0; s < stocks; s++) mv += positions[s] * closeMatrix[s][d];
            nav[d] = (cash + mv) / initialCapital;
        }
        return nav;
    }
}
