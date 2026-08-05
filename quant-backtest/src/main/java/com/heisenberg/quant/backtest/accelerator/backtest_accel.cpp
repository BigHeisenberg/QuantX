// backtest_accel.cpp —— 回测加速核心（C++ JNI 实现）
// 编译：g++ -O3 -shared -fPIC -I${JAVA_HOME}/include -I${JAVA_HOME}/include/linux \
//         backtest_accel.cpp -o libbacktest_accel.so
//
// Windows MSVC: cl /O2 /LD /I"%JAVA_HOME%\include" /I"%JAVA_HOME%\include\win32" \
//                  backtest_accel.cpp /Fe:backtest_accel.dll

#include <jni.h>
#include <cstring>
#include <algorithm>

extern "C" {

JNIEXPORT jdoubleArray JNICALL
Java_com_heisenberg_quant_backtest_accelerator_BacktestAccelerator_nativeRun(
    JNIEnv *env, jclass cls,
    jobjectArray closeMatrix, jobjectArray signalMatrix,
    jdouble initialCapital, jdouble commissionRate, jdouble slippageRate)
{
    // 1. 解包矩阵
    jint stocks = env->GetArrayLength(closeMatrix);
    jdoubleArray firstRow = (jdoubleArray)env->GetObjectArrayElement(closeMatrix, 0);
    jint days = env->GetArrayLength(firstRow);

    // 扁平化数组（提高缓存命中率）
    double *close = new double[stocks * days];
    int *signal = new int[stocks * days];

    for (int s = 0; s < stocks; s++) {
        jdoubleArray row = (jdoubleArray)env->GetObjectArrayElement(closeMatrix, s);
        jdouble *elems = env->GetDoubleArrayElements(row, nullptr);
        std::memcpy(close + s * days, elems, days * sizeof(double));
        env->ReleaseDoubleArrayElements(row, elems, JNI_ABORT);

        jintArray sigRow = (jintArray)env->GetObjectArrayElement(signalMatrix, s);
        jint *sigElems = env->GetIntArrayElements(sigRow, nullptr);
        std::memcpy(signal + s * days, sigElems, days * sizeof(int));
        env->ReleaseIntArrayElements(sigRow, sigElems, JNI_ABORT);
    }

    // 2. 核心回测循环
    jdoubleArray result = env->NewDoubleArray(days);
    double *nav = new double[days];
    double cash = initialCapital;
    int *positions = new int[stocks];
    double *avgCost = new double[stocks];
    std::memset(positions, 0, stocks * sizeof(int));
    std::memset(avgCost, 0, stocks * sizeof(double));

    for (int d = 0; d < days; d++) {
        for (int s = 0; s < stocks; s++) {
            double price = close[s * days + d];
            if (price <= 0) continue;

            int sig = signal[s * days + d];
            if (sig == 1 && positions[s] == 0) {
                int vol = (int)(cash * 0.1 / price / 100) * 100;
                if (vol > 0) {
                    double cost = price * vol * (1.0 + commissionRate + slippageRate);
                    if (cost <= cash) {
                        cash -= cost;
                        positions[s] = vol;
                        avgCost[s] = price;
                    }
                }
            } else if (sig == -1 && positions[s] > 0) {
                double proceeds = price * positions[s] * (1.0 - commissionRate - slippageRate);
                cash += proceeds;
                positions[s] = 0;
            }
        }

        double mv = 0;
        for (int s = 0; s < stocks; s++) mv += positions[s] * close[s * days + d];
        nav[d] = (cash + mv) / initialCapital;
    }

    // 3. 回写结果
    env->SetDoubleArrayRegion(result, 0, days, nav);

    // 4. 释放内存
    delete[] close;
    delete[] signal;
    delete[] nav;
    delete[] positions;
    delete[] avgCost;

    return result;
}

} // extern "C"
