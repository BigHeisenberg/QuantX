package com.heisenberg.quant.dao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_signal")
public class SignalDO {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String symbol;
    private LocalDate tradeDate;
    private Integer signalType;
    private BigDecimal score;
    private String reason;
    private LocalDateTime createdAt;
}
