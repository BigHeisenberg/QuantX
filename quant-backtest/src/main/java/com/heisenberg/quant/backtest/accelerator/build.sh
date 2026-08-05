#!/bin/bash
# build.sh —— 编译回测加速 native 库（Linux / macOS）
# 用法：cd accelerator && ./build.sh

set -e

SCRIPT_DIR="$(cd "$(dirname "$0")" && pwd)"
JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}"

echo "[build] JAVA_HOME=$JAVA_HOME"
echo "[build] 编译 backtest_accel.cpp ..."

g++ -O3 -march=native -shared -fPIC \
    -I"$JAVA_HOME/include" \
    -I"$JAVA_HOME/include/linux" \
    "$SCRIPT_DIR/backtest_accel.cpp" \
    -o "$SCRIPT_DIR/libbacktest_accel.so"

echo "[build] 完成：$SCRIPT_DIR/libbacktest_accel.so"
echo "[build] 使用：java -Djava.library.path=$SCRIPT_DIR -jar quant-server.jar"
