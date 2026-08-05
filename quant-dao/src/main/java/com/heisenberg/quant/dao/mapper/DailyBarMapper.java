package com.heisenberg.quant.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.heisenberg.quant.dao.entity.DailyBarDO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface DailyBarMapper extends BaseMapper<DailyBarDO> {

    /**
     * 拉取单只股票某段时间的日线（按日期升序）。
     */
    List<DailyBarDO> selectRange(@Param("symbol") String symbol,
                                 @Param("start") LocalDate start,
                                 @Param("end") LocalDate end);

    /**
     * 拉取某交易日全部股票日线（用于全市场打分）。
     */
    List<DailyBarDO> selectByDate(@Param("tradeDate") LocalDate tradeDate);
}
