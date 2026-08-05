package com.heisenberg.quant.strategy.signal;

import com.heisenberg.quant.dao.entity.SignalDO;
import com.heisenberg.quant.dao.mapper.SignalMapper;
import com.heisenberg.quant.domain.model.Signal;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

@Service
public class SignalPersistenceService {

    private final SignalMapper signalMapper;

    public SignalPersistenceService(SignalMapper signalMapper) {
        this.signalMapper = signalMapper;
    }

    public int save(List<Signal> signals) {
        int count = 0;
        for (Signal s : signals) {
            SignalDO d = new SignalDO();
            d.setSymbol(s.getSymbol());
            d.setTradeDate(s.getTradeDate());
            d.setSignalType(s.getSignalType());
            d.setScore(s.getScore());
            d.setReason(s.getReason());
            d.setCreatedAt(LocalDateTime.now());
            signalMapper.insert(d);
            count++;
        }
        return count;
    }
}
