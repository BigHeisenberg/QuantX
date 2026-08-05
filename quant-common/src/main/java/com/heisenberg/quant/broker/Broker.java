package com.heisenberg.quant.broker;

/**
 * 券商 / 交易通道抽象接口。
 *
 * 实盘（QMT / 掘金）和模拟盘都实现此接口，策略层无差别调用。
 */
public interface Broker {

    /**
     * 下单。
     * @return 订单 ID（模拟盘可返回自增 ID）
     */
    String placeOrder(OrderRequest request);

    /**
     * 查询账户资金 + 持仓。
     */
    AccountSnapshot queryAccount();

    /**
     * 查询单只持仓。
     */
    PositionSnapshot queryPosition(String symbol);

    /**
     * 取消订单（可选）。
     */
    default boolean cancelOrder(String orderId) { return false; }

    /**
     * 通道名称。
     */
    String name();
}
