package com.heisenberg.quant.domain.enums;

/**
 * 复权类型。
 *
 * NONE       不复权（原始价）
 * BACKWARD   后复权（以最新日为基准，向前复权，保持最新价不变，历史价调整）
 * FORWARD    前复权（以首发日为基准，向后复权，保持历史价不变，最新价调整）
 */
public enum AdjustType {
    NONE, BACKWARD, FORWARD
}
