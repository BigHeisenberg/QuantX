package com.heisenberg.quant.dao.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("t_stock")
public class StockDO {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String symbol;
    private String exchange;
    private String name;
    private String industry;
    private String indexCode;
    private LocalDate listDate;
    private LocalDate delistDate;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
