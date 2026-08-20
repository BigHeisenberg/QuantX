package com.heisenberg.quant.data.realtime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * 模拟 Tick 源：生成随机游走 tick，用于策略联调。
 */
public class MockTickSource implements TickSource {

    private static final Logger log = LoggerFactory.getLogger(MockTickSource.class);

    private final List<String> symbols = new ArrayList<>();
    private final List<TickHandler> handlers = new CopyOnWriteArrayList<>();
    private final Random rnd = new Random(42);
    private volatile boolean running = false;
    private Thread generator;

    private final Map<String, Double> lastPrices = new HashMap<>();

    @Override
    public void subscribe(String symbol) {
        symbols.add(symbol);
        lastPrices.put(symbol, 100.0 + rnd.nextDouble() * 50);
    }

    @Override
    public void unsubscribe(String symbol) {
        symbols.remove(symbol);
    }

    @Override
    public void onTick(TickHandler handler) {
        handlers.add(handler);
    }

    @Override
    public void connect() {
        running = true;
        generator = new Thread(this::generate, "mock-tick");
        generator.setDaemon(true);
        generator.start();
        log.info("[tick] 模拟行情启动，订阅 {}", symbols);
    }

    @Override
    public void disconnect() {
        running = false;
        if (generator != null) generator.interrupt();
    }

    private void generate() {
        while (running) {
            for (String sym : symbols) {
                Double base = lastPrices.get(sym);
                if (base == null) continue;
                double change = (rnd.nextDouble() - 0.5) * 0.02 * base;
                double price = base + change;
                lastPrices.put(sym, price);

                Tick tick = Tick.builder()
                        .symbol(sym)
                        .time(LocalDateTime.now())
                        .lastPrice(BigDecimal.valueOf(price).setScale(2, RoundingMode.HALF_UP))
                        .volume((long) (100 + rnd.nextInt(5000)))
                        .bid1(BigDecimal.valueOf(price - 0.01).setScale(2, RoundingMode.HALF_UP))
                        .ask1(BigDecimal.valueOf(price + 0.01).setScale(2, RoundingMode.HALF_UP))
                        .bidVol1((long) (500 + rnd.nextInt(2000)))
                        .askVol1((long) (500 + rnd.nextInt(2000)))
                        .build();

                for (TickHandler h : handlers) {
                    try { h.onTick(tick); } catch (Exception e) { log.warn("tick handler 异常", e); }
                }
            }
            try { Thread.sleep(100); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
        }
    }
}
