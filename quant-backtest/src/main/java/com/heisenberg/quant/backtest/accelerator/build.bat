@echo off
REM build.bat —— 编译回测加速 native 库（Windows MSVC）
REM 用法：cd accelerator && build.bat

setlocal enabledelayedexpansion

if "%JAVA_HOME%"=="" set JAVA_HOME=C:\Program Files\Java\jdk-17
set SCRIPT_DIR=%~dp0

echo [build] JAVA_HOME=%JAVA_HOME%
echo [build] 编译 backtest_accel.cpp ...

cl /O2 /LD /I"%JAVA_HOME%\include" /I"%JAVA_HOME%\include\win32" ^
   "%SCRIPT_DIR%backtest_accel.cpp" ^
   /Fe:"%SCRIPT_DIR%backtest_accel.dll"

echo [build] 完成：%SCRIPT_DIR%backtest_accel.dll
echo [build] 使用：java -Djava.library.path=%SCRIPT_DIR% -jar quant-server.jar
