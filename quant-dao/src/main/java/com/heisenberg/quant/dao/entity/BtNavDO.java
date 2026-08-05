package com.heisenberg.quant.dao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_bt_nav")
public class BtNavDO {
    @TableId(type = IdType.AUTO)
    private Long id;
    private Long btId;
    private LocalDate tradeDate;
    private BigDecimal nav;
    private BigDecimal equity;
    private BigDecimal cash;
    private BigDecimal positionsValue;
    private LocalDateTime createdAt;
}
