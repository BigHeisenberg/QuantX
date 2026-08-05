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
 * 掘金量化（MyMiner / 掘金 SDK）实盘桥接。
 *
 * 协议与 QmtBroker 一致：Java 通过 stdin/stdout 与 Python 子进程 JSON 通信。
 *
 * 命令：place_order / query_account / query_position / ping
 *
 * Python 端依赖：掘金 SDK（pip install gm）。未安装时进入模拟模式。
 *
 * 掘金环境变量（Python 端读取）：
 *   JM_TOKEN     掘金 token
 *   JM_ACCOUNT   资金账号
 *   JM_MODE      backtest / simulation / live
 */
public class JoinQuantBroker implements Broker {

    private static final Logger log = LoggerFactory.getLogger(JoinQuantBroker.class);
    private final Gson gson = new Gson();

    private final String pythonPath;
    private final String scriptPath;
    private Process process;
    private BufferedWriter stdin;
    private BufferedReader stdout;
    private boolean connected = false;

    public JoinQuantBroker(String pythonPath, String scriptPath) {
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
            log.info("[jm] 已连接 Python 桥 {}", scriptPath);
        } catch (Exception e) {
            log.warn("[jm] 连接失败: {}", e.getMessage());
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
    public String name() { return "JOINQUANT"; }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(Map<String, Object> cmd) {
        if (!connected || process == null || !process.isAlive()) {
            log.warn("[jm] 未连接，拒单 {}", cmd);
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
            log.error("[jm] 通信失败: {}", e.getMessage());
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
