package com.heisenberg.quant.broker;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

/**
 * 账户快照。
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountSnapshot {
    private BigDecimal totalAsset;
    private BigDecimal cash;
    private BigDecimal marketValue;
    private List<PositionSnapshot> positions;
}
