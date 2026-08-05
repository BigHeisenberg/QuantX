package com.heisenberg.quant.dao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_bt_order")
public class BtOrderDO {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long btId;
    private String symbol;
    private LocalDate tradeDate;
    private Integer direction;
    private BigDecimal price;
    private Integer volume;
    private BigDecimal commission;
    private BigDecimal stampTax;
    private BigDecimal slippage;
    private LocalDateTime createdAt;
}
