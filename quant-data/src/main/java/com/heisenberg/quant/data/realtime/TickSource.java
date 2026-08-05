package com.heisenberg.quant.data.realtime;

/**
 * 实时行情数据源接口。
 *
 * 实现类：
 *  - MockTickSource：模拟 tick（测试）
 *  - Level2TickSource：真实 Level-2（中泰 / 恒生 / 华鑫等 SDK 适配）
 */
public interface TickSource {

    /**
     * 订阅标的。
     */
    void subscribe(String symbol);

    /**
     * 取消订阅。
     */
    void unsubscribe(String symbol);

    /**
     * 注册 tick 回调。
     */
    void onTick(TickHandler handler);

    /**
     * 启动连接。
     */
    void connect();

    /**
     * 断开。
     */
    void disconnect();

    @FunctionalInterface
    interface TickHandler {
        void onTick(Tick tick);
    }
}
