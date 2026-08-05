package com.heisenberg.quant.dao.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.heisenberg.quant.dao.entity.BtOrderDO;
import com.heisenberg.quant.dao.entity.BtNavDO;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface BtOrderMapper extends BaseMapper<BtOrderDO> {
}
