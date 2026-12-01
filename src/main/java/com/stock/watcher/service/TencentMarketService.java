package com.stock.watcher.service;

import com.stock.watcher.model.Quote;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;

/**
 * 腾讯行情数据服务
 * 接口：https://qt.gtimg.cn/q=sh000001,sz399001,...  返回 GBK 编码文本
 * 字段（按 ~ 分割）：[1]名称 [2]代码 [3]最新价 [4]昨收 [5]今开 [30]时间 [31]涨跌 [32]涨跌幅 [33]最高 [34]最低 [37]成交额(万)
 */
@Service
public class TencentMarketService {

    private static final Logger log = LoggerFactory.getLogger(TencentMarketService.class);
    private static final Charset GBK = Charset.forName("GBK");

    public List<Quote> fetchQuotes(List<String> codes) {
        List<Quote> result = new ArrayList<>();
        if (codes == null || codes.isEmpty()) {
            return result;
        }
        String url = "https://qt.gtimg.cn/q=" + String.join(",", codes);
        try {
            String body = httpGet(url);
            for (String line : body.split(";")) {
                line = line.trim();
                int eq = line.indexOf('=');
                if (eq < 0) {
                    continue;
                }
                String content = line.substring(eq + 1).replace("\"", "").trim();
                if (content.isEmpty()) {
                    continue;
                }
                String varName = line.substring(0, eq).trim(); // 形如 v_sh000001
                String tencentCode = varName.startsWith("v_") ? varName.substring(2) : varName;
                Quote q = parse(content, tencentCode);
                if (q != null) {
                    result.add(q);
                }
            }
        } catch (Exception e) {
            log.error("拉取行情失败: {}", e.getMessage());
        }
        return result;
    }

    private Quote parse(String raw, String tencentCode) {
        String[] f = raw.split("~");
        if (f.length < 38) {
            return null;
        }
        try {
            Quote q = new Quote();
            q.setName(f[1]);
            q.setCode(f[2]);
            q.setTencentCode(tencentCode); // 带前缀的完整代码
            q.setPrice(Double.parseDouble(f[3]));
            q.setPrevClose(Double.parseDouble(f[4]));
            q.setChangePct(Double.parseDouble(f[32]));
            q.setHigh(Double.parseDouble(f[33]));
            q.setLow(Double.parseDouble(f[34]));
            q.setAmount(Double.parseDouble(f[37]) / 10000.0); // 万 -> 亿
            q.setTime(f.length > 30 ? f[30] : "");
            return q;
        } catch (NumberFormatException e) {
            log.warn("解析行情异常: {}", raw);
            return null;
        }
    }

    private String httpGet(String urlStr) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(urlStr).openConnection();
        conn.setConnectTimeout(5000);
        conn.setReadTimeout(5000);
        conn.setRequestProperty("User-Agent", "Mozilla/5.0");
        try (InputStream in = conn.getInputStream();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), GBK);
        } finally {
            conn.disconnect();
        }
    }
}
