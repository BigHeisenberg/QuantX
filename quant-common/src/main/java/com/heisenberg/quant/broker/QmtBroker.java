package com.heisenberg.quant.broker;

import com.google.gson.Gson;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * miniQMT 实盘桥接（通过 Python 子进程）。
 *
 * 协议：
 *  Java -> Python：一行 JSON 命令 {"cmd":"place_order","symbol":"600519","action":"BUY","volume":100}
 *  Python -> Java：一行 JSON 响应 {"code":0,"data":{...}}
 *
 * Python 端需实现一个简单的回包（见 broker_qmt_bridge.py）。
 * 若 Python 进程未启动，所有调用返回空并打 warn。
 */
public class QmtBroker implements Broker {

    private static final Logger log = LoggerFactory.getLogger(QmtBroker.class);
    private final Gson gson = new Gson();

    private final String pythonPath;
    private final String scriptPath;
    private Process process;
    private BufferedWriter stdin;
    private BufferedReader stdout;
    private boolean connected = false;

    public QmtBroker(String pythonPath, String scriptPath) {
        this.pythonPath = pythonPath;
        this.scriptPath = scriptPath;
    }

    public void connect() {
        try {
            ProcessBuilder pb = new ProcessBuilder(pythonPath, scriptPath);
            pb.redirectErrorStream(true);
            this.process = pb.start();
            this.stdin = new BufferedWriter(new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
            this.stdout = new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
            this.connected = true;
            log.info("[qmt] 已连接 Python 桥 {}", scriptPath);
        } catch (Exception e) {
            log.warn("[qmt] 连接失败: {}", e.getMessage());
            this.connected = false;
        }
    }

    @Override
    public String placeOrder(OrderRequest req) {
        Map<String, Object> cmd = Map.of(
                "cmd", "place_order",
                "symbol", req.getSymbol(),
                "action", req.getAction().name(),
                "volume", req.getVolume(),
                "price", req.getPrice() == null ? 0 : req.getPrice().doubleValue(),
                "order_type", req.getOrderType()
        );
        Map<String, Object> resp = call(cmd);
        return resp == null ? null : resp.getOrDefault("order_id", "").toString();
    }

    @Override
    public AccountSnapshot queryAccount() {
        Map<String, Object> resp = call(Map.of("cmd", "query_account"));
        if (resp == null) return null;
        Map<String, Object> data = (Map<String, Object>) resp.get("data");
        if (data == null) return null;
        return AccountSnapshot.builder()
                .totalAsset(bd(data.get("total_asset")))
                .cash(bd(data.get("cash")))
                .marketValue(bd(data.get("market_value")))
                .positions(List.of())
                .build();
    }

    @Override
    public PositionSnapshot queryPosition(String symbol) {
        Map<String, Object> resp = call(Map.of("cmd", "query_position", "symbol", symbol));
        if (resp == null) return null;
        Map<String, Object> data = (Map<String, Object>) resp.get("data");
        if (data == null) return null;
        return PositionSnapshot.builder()
                .symbol(symbol)
                .volume(((Number) data.getOrDefault("volume", 0)).intValue())
                .avgCost(bd(data.get("avg_cost")))
                .currentPrice(bd(data.get("price")))
                .marketValue(bd(data.get("market_value")))
                .pnl(bd(data.get("pnl")))
                .build();
    }

    @Override
    public String name() { return "QMT"; }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(Map<String, Object> cmd) {
        if (!connected || process == null || !process.isAlive()) {
            log.warn("[qmt] 未连接，拒单 {}", cmd);
            return null;
        }
        try {
            stdin.write(gson.toJson(cmd));
            stdin.newLine();
            stdin.flush();
            String line = stdout.readLine();
            if (line == null) return null;
            return gson.fromJson(line, Map.class);
        } catch (IOException e) {
            log.error("[qmt] 通信失败: {}", e.getMessage());
            connected = false;
            return null;
        }
    }

    private BigDecimal bd(Object v) {
        return v == null ? BigDecimal.ZERO : new BigDecimal(v.toString());
    }

    public void disconnect() {
        if (stdin != null) {
            try { stdin.close(); } catch (Exception ignored) {}
        }
        if (stdout != null) {
            try { stdout.close(); } catch (Exception ignored) {}
        }
        if (process != null && process.isAlive()) {
            try { process.destroy(); } catch (Exception ignored) {}
        }
        connected = false;
    }
}
