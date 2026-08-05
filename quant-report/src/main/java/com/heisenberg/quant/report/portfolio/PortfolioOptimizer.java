package com.heisenberg.quant.report.portfolio;

import java.util.*;

/**
 * 多策略 / 多资产组合优化器。
 *
 * 实现三种经典模型：
 *  1. 最小方差（Minimum Variance）：最小化组合波动
 *  2. 风险平价（Risk Parity）：各资产对组合风险的贡献相等
 *  3. 最大分散化（Maximum Diversification）：最大化分散化比率
 *
 * 输入：预期收益向量 μ、协方差矩阵 Σ
 * 输出：权重向量 w（Σw_i = 1，w_i ≥ 0）
 */
public final class PortfolioOptimizer {

    private PortfolioOptimizer() {}

    /**
     * 最小方差组合。
     * 解析解：w = Σ⁻¹·1 / (1'·Σ⁻¹·1)
     */
    public static double[] minVariance(double[][] cov) {
        int n = cov.length;
        double[] ones = new double[n];
        Arrays.fill(ones, 1.0);
        double[] invOnes = solveLinear(cov, ones);
        double sum = Arrays.stream(invOnes).sum();
        if (sum == 0) return equalWeight(n);
        double[] w = new double[n];
        for (int i = 0; i < n; i++) w[i] = invOnes[i] / sum;
        return projectNonNegative(w);
    }

    /**
     * 风险平价（迭代求解）。
     * 目标：w_i · (Σw)_i = w_j · (Σw)_j ∀ i,j
     */
    public static double[] riskParity(double[][] cov, int maxIter, double tol) {
        int n = cov.length;
        double[] w = equalWeight(n);
        for (int iter = 0; iter < maxIter; iter++) {
            double[] sigmaW = matVec(cov, w);
            double[] rc = new double[n]; // 风险贡献
            for (int i = 0; i < n; i++) rc[i] = w[i] * sigmaW[i];
            double totalRc = Arrays.stream(rc).sum();
            if (totalRc == 0) break;
            // 更新权重：w_i ∝ rc_i_target / (Σw)_i
            double[] wNew = new double[n];
            for (int i = 0; i < n; i++) {
                wNew[i] = (totalRc / n) / (sigmaW[i] == 0 ? 1e-8 : sigmaW[i]);
            }
            wNew = normalize(wNew);
            if (distance(w, wNew) < tol) break;
            w = wNew;
        }
        return w;
    }

    /**
     * 最大分散化组合。
     * 最大化：(w'·σ) / √(w'·Σ·w)   （σ = 各资产波动率向量）
     */
    public static double[] maxDiversification(double[][] cov) {
        int n = cov.length;
        double[] vol = new double[n];
        for (int i = 0; i < n; i++) vol[i] = Math.sqrt(cov[i][i]);
        // 近似：w ∝ Σ⁻¹·σ
        double[] invVol = solveLinear(cov, vol);
        return normalize(projectNonNegative(invVol));
    }

    /**
     * 风险预算组合（风险平价的推广）。
     * @param budget 各资产风险贡献目标（和为 1）
     */
    public static double[] riskBudgeting(double[][] cov, double[] budget, int maxIter, double tol) {
        int n = cov.length;
        double[] w = equalWeight(n);
        for (int iter = 0; iter < maxIter; iter++) {
            double[] sigmaW = matVec(cov, w);
            double[] rc = new double[n];
            for (int i = 0; i < n; i++) rc[i] = w[i] * sigmaW[i];
            double totalRc = Arrays.stream(rc).sum();
            if (totalRc == 0) break;
            double[] wNew = new double[n];
            for (int i = 0; i < n; i++) {
                double target = budget[i] * totalRc;
                wNew[i] = target / (sigmaW[i] == 0 ? 1e-8 : sigmaW[i]);
            }
            wNew = normalize(wNew);
            if (distance(w, wNew) < tol) break;
            w = wNew;
        }
        return w;
    }

    // ---------- 矩阵工具 ----------

    private static double[] equalWeight(int n) {
        double[] w = new double[n];
        Arrays.fill(w, 1.0 / n);
        return w;
    }

    private static double[] normalize(double[] w) {
        double sum = Arrays.stream(w).sum();
        if (sum == 0) return w;
        double[] r = new double[w.length];
        for (int i = 0; i < w.length; i++) r[i] = w[i] / sum;
        return r;
    }

    private static double[] projectNonNegative(double[] w) {
        double[] r = new double[w.length];
        for (int i = 0; i < w.length; i++) r[i] = Math.max(0, w[i]);
        return normalize(r);
    }

    private static double distance(double[] a, double[] b) {
        double s = 0;
        for (int i = 0; i < a.length; i++) s += (a[i] - b[i]) * (a[i] - b[i]);
        return Math.sqrt(s);
    }

    private static double[] matVec(double[][] m, double[] v) {
        int n = m.length;
        double[] r = new double[n];
        for (int i = 0; i < n; i++)
            for (int j = 0; j < n; j++) r[i] += m[i][j] * v[j];
        return r;
    }

    /**
     * 高斯消元解线性方程组 Ax = b。
     */
    public static double[] solveLinear(double[][] a, double[] b) {
        int n = a.length;
        double[][] aug = new double[n][n + 1];
        for (int i = 0; i < n; i++) {
            System.arraycopy(a[i], 0, aug[i], 0, n);
            aug[i][n] = b[i];
        }
        // 前向消元
        for (int i = 0; i < n; i++) {
            int pivot = i;
            for (int r = i + 1; r < n; r++) {
                if (Math.abs(aug[r][i]) > Math.abs(aug[pivot][i])) pivot = r;
            }
            double[] tmp = aug[i]; aug[i] = aug[pivot]; aug[pivot] = tmp;
            if (Math.abs(aug[i][i]) < 1e-12) continue;
            for (int r = i + 1; r < n; r++) {
                double factor = aug[r][i] / aug[i][i];
                for (int c = i; c <= n; c++) aug[r][c] -= factor * aug[i][c];
            }
        }
        // 回代
        double[] x = new double[n];
        for (int i = n - 1; i >= 0; i--) {
            if (Math.abs(aug[i][i]) < 1e-12) { x[i] = 0; continue; }
            x[i] = aug[i][n];
            for (int j = i + 1; j < n; j++) x[i] -= aug[i][j] * x[j];
            x[i] /= aug[i][i];
        }
        return x;
    }
}
