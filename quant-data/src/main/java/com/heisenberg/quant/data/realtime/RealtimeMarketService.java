package com.heisenberg.quant.data.realtime;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 实时行情服务：订阅 tick → 计算盘口特征 → 缓存。
 */
@Service
public class RealtimeMarketService implements TickSource.TickHandler {

    private static final Logger log = LoggerFactory.getLogger(RealtimeMarketService.class);

    private final TickSource tickSource;

    /** 最近 N 个 tick（用于计算特征）。*/
    private final Map<String, List<Tick>> tickBuffer = new ConcurrentHashMap<>();

    /** 最新盘口特征。*/
    private final Map<String, MicroStructureFeatures> latestFeatures = new ConcurrentHashMap<>();

    /** 最新 tick。*/
    private final Map<String, Tick> latestTick = new ConcurrentHashMap<>();

    private static final int BUFFER_SIZE = 200;

    @Value("${realtime.symbols:600519,000858,300750}")
    private String symbols;

    public RealtimeMarketService(TickSource tickSource) {
        this.tickSource = tickSource;
    }

    @PostConstruct
    public void init() {
        tickSource.onTick(this);
        for (String s : symbols.split(",")) tickSource.subscribe(s.trim());
        tickSource.connect();
        log.info("[realtime] 启动，订阅 {}", symbols);
    }

    @PreDestroy
    public void shutdown() {
        tickSource.disconnect();
    }

    @Override
    public void onTick(Tick tick) {
        String sym = tick.getSymbol();
        latestTick.put(sym, tick);

        tickBuffer.computeIfAbsent(sym, k -> new CopyOnWriteArrayList<>());
        List<Tick> buf = tickBuffer.get(sym);
        buf.add(tick);
        if (buf.size() > BUFFER_SIZE) buf.remove(0);

        // 每 20 个 tick 重算一次特征
        if (buf.size() % 20 == 0) {
            MicroStructureFeatures f = MicroStructureFeatures.compute(sym, buf);
            latestFeatures.put(sym, f);
        }
    }

    public MicroStructureFeatures getFeatures(String symbol) {
        return latestFeatures.getOrDefault(symbol, new MicroStructureFeatures());
    }

    public Tick getLatestTick(String symbol) {
        return latestTick.get(symbol);
    }

    public Map<String, MicroStructureFeatures> getAllFeatures() {
        return Collections.unmodifiableMap(latestFeatures);
    }
}
