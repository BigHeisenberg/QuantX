package com.heisenberg.quant.broker;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

/**
 * 交易指令。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderRequest {
    public enum Action { BUY, SELL }

    private String symbol;
    private Action action;
    private BigDecimal price;
    private int volume;
    /** 订单类型：LIMIT / MARKET。*/
    private String orderType;

    public static OrderRequest marketBuy(String symbol, int volume) {
        return OrderRequest.builder().symbol(symbol).action(Action.BUY).volume(volume).orderType("MARKET").build();
    }
    public static OrderRequest marketSell(String symbol, int volume) {
        return OrderRequest.builder().symbol(symbol).action(Action.SELL).volume(volume).orderType("MARKET").build();
    }
}
