package com.heisenberg.quant.factor.engine;

import com.heisenberg.quant.dao.entity.FactorDO;
import com.heisenberg.quant.dao.mapper.FactorMapper;
import com.heisenberg.quant.domain.model.FactorRow;
import org.springframework.stereotype.Service;

import java.lang.reflect.Field;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 因子持久化：把 FactorRow（宽表）拆成多行写入 t_factor。
 * 每行 = (symbol, trade_date, factor_name, factor_value)。
 */
@Service
public class FactorPersistenceService {

    private final FactorMapper factorMapper;

    public FactorPersistenceService(FactorMapper factorMapper) {
        this.factorMapper = factorMapper;
    }

    /**
     * 持久化一批因子行。
     */
    public int save(List<FactorRow> rows) {
        List<FactorDO> all = new ArrayList<>(rows.size() * 8);
        for (FactorRow r : rows) {
            all.addAll(toDOs(r));
        }
        int count = 0;
        for (FactorDO d : all) {
            factorMapper.insert(d);
            count++;
        }
        return count;
    }

    private List<FactorDO> toDOs(FactorRow r) {
        List<FactorDO> list = new ArrayList<>();
        for (Field f : FactorRow.class.getDeclaredFields()) {
            f.setAccessible(true);
            String name = f.getName();
            // 跳过元数据字段和价格代理字段
            if ("symbol".equals(name) || "tradeDate".equals(name) || "close".equals(name)) continue;
            try {
                Object val = f.get(r);
                if (val instanceof BigDecimal bv) {
                    FactorDO d = new FactorDO();
                    d.setSymbol(r.getSymbol());
                    d.setTradeDate(r.getTradeDate());
                    d.setFactorName(name);
                    d.setFactorValue(bv);
                    d.setCreatedAt(LocalDateTime.now());
                    list.add(d);
                }
            } catch (IllegalAccessException ignored) {
            }
        }
        return list;
    }
}
