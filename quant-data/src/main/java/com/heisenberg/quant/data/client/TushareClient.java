package com.heisenberg.quant.data.client;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.reflect.TypeToken;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Tushare Pro 原生 HTTP 客户端。
 *
 * 协议：POST apiUrl，JSON body = { ts_code / trade_date / start_date / end_date / token, api_name, params }
 * 返回：{ "code": 0, "msg": "", "data": { "fields": [...], "items": [[...], ...] } }
 *
 * 限流：免费用户 5 次/分钟。调用方需自行控制频率（建议 QPS <= 1）。
 */
public class TushareClient {

    private static final Logger log = LoggerFactory.getLogger(TushareClient.class);
    public static final MediaType JSON = MediaType.parse("application/json; charset=utf-8");

    private final String token;
    private final String apiUrl;
    private final OkHttpClient http;
    private final Gson gson = new Gson();

    public TushareClient(String token, String apiUrl) {
        this.token = token;
        this.apiUrl = apiUrl;
        this.http = new OkHttpClient.Builder()
                .connectTimeout(15, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    /**
     * 通用调用。
     * @param apiName 如 "daily"、"stock_basic"、"index_weight"
     * @param params  如 {"ts_code":"600519.SH","start_date":"20200101","end_date":"20241231"}
     * @return 解析后的行数据（每行是一个 field->value 的 map）
     */
    public List<Map<String, Object>> call(String apiName, Map<String, Object> params) {
        Map<String, Object> body = new HashMap<>();
        body.put("api_name", apiName);
        body.put("token", token);
        body.put("params", params == null ? new HashMap<>() : params);
        body.put("fields", "");

        String json = gson.toJson(body);
        Request request = new Request.Builder()
                .url(apiUrl)
                .post(RequestBody.create(json, JSON))
                .build();

        log.debug("[tushare] request {} {}", apiName, params);
        try (Response response = http.newCall(request).execute()) {
            ResponseBody rb = response.body();
            if (rb == null) {
                log.warn("[tushare] {} 空响应", apiName);
                return new ArrayList<>();
            }
            return parse(rb.string());
        } catch (IOException e) {
            log.error("[tushare] {} 调用失败: {}", apiName, e.getMessage());
            throw new RuntimeException("tushare 调用失败: " + apiName, e);
        }
    }

    /**
     * 解析 Tushare 标准返回。code != 0 时返回空并打 warn。
     */
    public List<Map<String, Object>> parse(String responseBody) {
        JsonObject root = JsonParser.parseString(responseBody).getAsJsonObject();
        int code = root.has("code") ? root.get("code").getAsInt() : -1;
        if (code != 0) {
            String msg = root.has("msg") ? root.get("msg").getAsString() : "unknown";
            log.warn("[tushare] 返回错误 code={} msg={}", code, msg);
            return new ArrayList<>();
        }
        if (!root.has("data")) return new ArrayList<>();
        JsonObject data = root.getAsJsonObject("data");
        if (data == null || !data.has("fields") || !data.has("items")) return new ArrayList<>();

        JsonArray fieldsArr = data.getAsJsonArray("fields");
        JsonArray itemsArr = data.getAsJsonArray("items");
        List<String> fields = new ArrayList<>();
        for (JsonElement f : fieldsArr) fields.add(f.getAsString());

        List<Map<String, Object>> rows = new ArrayList<>();
        for (JsonElement row : itemsArr) {
            JsonArray arr = row.getAsJsonArray();
            Map<String, Object> map = new HashMap<>();
            for (int i = 0; i < fields.size() && i < arr.size(); i++) {
                map.put(fields.get(i), toObject(arr.get(i)));
            }
            rows.add(map);
        }
        return rows;
    }

    private Object toObject(JsonElement e) {
        if (e == null || e.isJsonNull()) return null;
        if (e.isJsonPrimitive()) {
            if (e.getAsJsonPrimitive().isNumber()) {
                // 保留为字符串避免精度丢失，调用方按需转换
                return e.getAsString();
            }
            return e.getAsString();
        }
        return e.getAsString();
    }
}
