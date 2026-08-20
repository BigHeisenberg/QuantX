package com.heisenberg.quant.data.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;

/**
 * 东方财富（EastMoney）HTTP 客户端。
 *
 * 接口文档（非官方，通过抓包分析）：
 * - 日K线：https://push2his.eastmoney.com/api/qt/stock/kline/get
 * - 股票列表：https://push2.eastmoney.com/api/qt/clist/get
 * - 复权因子：https://push2his.eastmoney.com/api/qt/stock/kline/get（fqt=1/2）
 *
 * 限流：建议 QPS <= 2，避免被封 IP。
 */
public class EastMoneyClient {

    private static final Logger log = LoggerFactory.getLogger(EastMoneyClient.class);

    private final OkHttpClient http;
    private final Gson gson = new Gson();

    // 日K线接口
    private static final String KLINE_URL = "https://push2his.eastmoney.com/api/qt/stock/kline/get";
    // 股票列表接口
    private static final String STOCK_LIST_URL = "https://push2.eastmoney.com/api/qt/clist/get";

    public EastMoneyClient() {
        this.http = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(chain -> {
                    Request req = chain.request().newBuilder()
                            .header("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                            .header("Referer", "https://quote.eastmoney.com/")
                            .build();
                    return chain.proceed(req);
                })
                .build();
    }

    /**
     * 获取日K线数据。
     *
     * @param symbol    股票代码（600519 / 000001）
     * @param limit     条数（最大 1000）
     * @param adjust    0=不复权 / 1=前复权 / 2=后复权
     * @return 每行 = [日期,开盘,收盘,最高,最低,成交量,成交额,振幅,涨跌幅,涨跌额,换手率]
     */
    public List<List<String>> fetchDailyBars(String symbol, int limit, int adjust) {
        String secid = toSecid(symbol);
        String url = KLINE_URL + "?secid=" + secid
                + "&fields1=f1,f2,f3,f4,f5,f6"
                + "&fields2=f51,f52,f53,f54,f55,f56,f57,f58,f59,f60,f61"
                + "&klt=101&fqt=" + adjust
                + "&end=20500101&lmt=" + limit;

        String json = call(url);
        if (json == null) return Collections.emptyList();
        return parseKline(json);
    }

    /**
     * 获取 A 股股票列表。
     *
     * @param page     页码（从 1 开始）
     * @param pageSize 每页条数（最大 5000）
     * @return 每行 = [代码, 名称, ...]
     */
    public List<List<String>> fetchStockList(int page, int pageSize) {
        String url = STOCK_LIST_URL + "?pn=" + page + "&pz=" + pageSize
                + "&po=1&np=1&fltt=2&invt=2&fid=f3&fs=m:0+t:6,m:0+t:80,m:1+t:2,m:1+t:23&fields=f12,f14";

        String json = call(url);
        if (json == null) return Collections.emptyList();
        return parseStockList(json);
    }

    // ---------- HTTP ----------

    private String call(String url) {
        Request request = new Request.Builder().url(url).get().build();
        try (Response response = http.newCall(request).execute()) {
            ResponseBody rb = response.body();
            if (rb == null) return null;
            return rb.string();
        } catch (IOException e) {
            log.error("[eastmoney] 请求失败 {}: {}", url, e.getMessage());
            return null;
        }
    }

    // ---------- 解析 ----------

    /**
     * 解析日K线 JSON。
     */
    private List<List<String>> parseKline(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonObject data = root.getAsJsonObject("data");
        if (data == null || !data.has("klines")) return Collections.emptyList();

        JsonArray klines = data.getAsJsonArray("klines");
        List<List<String>> rows = new ArrayList<>(klines.size());
        for (JsonElement e : klines) {
            String line = e.getAsString();
            String[] parts = line.split(",");
            rows.add(Arrays.asList(parts));
        }
        return rows;
    }

    /**
     * 解析股票列表 JSON。
     */
    private List<List<String>> parseStockList(String json) {
        JsonObject root = JsonParser.parseString(json).getAsJsonObject();
        JsonObject data = root.getAsJsonObject("data");
        if (data == null || !data.has("diff")) return Collections.emptyList();

        JsonArray diff = data.getAsJsonArray("diff");
        List<List<String>> rows = new ArrayList<>(diff.size());
        for (JsonElement e : diff) {
            JsonObject obj = e.getAsJsonObject();
            String code = obj.get("f12").getAsString();
            String name = obj.get("f14").getAsString();
            rows.add(Arrays.asList(code, name));
        }
        return rows;
    }

    /**
     * 转换为东方财富 secid 格式：6 开头 -> 1.{code}，其余 -> 0.{code}。
     */
    public static String toSecid(String symbol) {
        if (symbol.contains(".")) return symbol;
        char first = symbol.charAt(0);
        return (first == '6' ? "1." : "0.") + symbol;
    }
}
