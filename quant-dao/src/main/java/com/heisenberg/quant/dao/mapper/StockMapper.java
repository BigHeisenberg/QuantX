package com.heisenberg.quant.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.heisenberg.quant.dao.entity.StockDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

@Mapper
public interface StockMapper extends BaseMapper<StockDO> {

    /**
     * 按指数成分股筛选标的池。
     */
    List<StockDO> selectByIndex(@Param("indexCode") String indexCode);
}
