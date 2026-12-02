package com.stock.watcher.controller;

import com.stock.watcher.config.WatchProperties;
import com.stock.watcher.model.Quote;
import com.stock.watcher.model.ScreenerStock;
import com.stock.watcher.model.StockScore;
import com.stock.watcher.service.EastmoneyScreenerService;
import com.stock.watcher.service.ScoreEngineService;
import com.stock.watcher.service.TechnicalSignalService;
import com.stock.watcher.service.TencentMarketService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 前端展示 API
 * GET /api/quotes   实时行情（指数+监控标的）
 * GET /api/analysis 三阶段选股+评分（量价初筛→板块共振→KDJ/均线确认→多因子评分）
 */
@RestController
@RequestMapping("/api")
public class MarketController {

    private final WatchProperties props;
    private final TencentMarketService marketService;
    private final EastmoneyScreenerService screenerService;
    private final TechnicalSignalService signalService;
    private final ScoreEngineService scoreEngine;
    private final com.stock.watcher.mapper.WatchPoolMapper watchPoolMapper;

    public MarketController(WatchProperties props,
                            TencentMarketService marketService,
                            EastmoneyScreenerService screenerService,
                            TechnicalSignalService signalService,
                            ScoreEngineService scoreEngine,
                            com.stock.watcher.mapper.WatchPoolMapper watchPoolMapper) {
        this.props = props;
        this.marketService = marketService;
        this.screenerService = screenerService;
        this.signalService = signalService;
        this.scoreEngine = scoreEngine;
        this.watchPoolMapper = watchPoolMapper;
    }

    /** 观察池清单（MySQL 持久化：换浏览器/设备均一致） */
    @GetMapping("/pool")
    public Map<String, Object> getPool() {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            List<String> codes = watchPoolMapper.selectList(
                    new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<com.stock.watcher.model.WatchPool>()
                            .orderByAsc("id"))
                    .stream().map(com.stock.watcher.model.WatchPool::getCode).toList();
            result.put("codes", codes);
        } catch (Exception e) {
            // 数据库不可用时返回空清单（前端回落到本地缓存/默认值）
            result.put("codes", new ArrayList<>());
            result.put("error", "数据库不可用: " + e.getMessage());
        }
        return result;
    }

    /** 保存观察池清单（全量覆盖写入 MySQL） */
    @PostMapping("/pool")
    public Map<String, Object> savePool(@org.springframework.web.bind.annotation.RequestBody Map<String, List<String>> body) {
        Map<String, Object> result = new LinkedHashMap<>();
        try {
            List<String> codes = body.getOrDefault("codes", new ArrayList<>());
            watchPoolMapper.delete(new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<>());
            for (String code : codes) {
                com.stock.watcher.model.WatchPool row = new com.stock.watcher.model.WatchPool();
                row.setCode(code);
                watchPoolMapper.insert(row);
            }
            result.put("ok", true);
            result.put("count", codes.size());
        } catch (Exception e) {
            result.put("ok", false);
            result.put("error", "数据库不可用: " + e.getMessage());
        }
        return result;
    }

    /** 实时行情：可选 codes 参数（逗号分隔）覆盖默认监控清单，供前端动态增删 */
    @GetMapping("/quotes")
    public Map<String, Object> quotes(@org.springframework.web.bind.annotation.RequestParam(required = false) String codes) {
        List<String> list = (codes == null || codes.isBlank())
                ? props.getCodes()
                : java.util.Arrays.stream(codes.split(",")).map(String::trim).filter(c -> !c.isBlank()).toList();
        List<Quote> quotes = marketService.fetchQuotes(list);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("time", System.currentTimeMillis());
        result.put("count", quotes.size());
        result.put("quotes", quotes);
        return result;
    }

    /** 迷你走势图数据：收盘价序列（并行拉取）。GET /api/sparkline?codes=sz000859,sz003038 */
    @GetMapping("/sparkline")
    public Map<String, Object> sparkline(@org.springframework.web.bind.annotation.RequestParam String codes) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<String> list = java.util.Arrays.stream(codes.split(","))
                .map(String::trim).filter(c -> !c.isBlank()).toList();
        // 并行拉取，避免多只股票串行等待
        Map<String, Object> fetched = new java.util.concurrent.ConcurrentHashMap<>();
        list.parallelStream().forEach(c -> fetched.put(c, signalService.fetchCloses(c, 30)));
        result.putAll(fetched);
        return result;
    }

    /**
     * 股票模糊搜索（代码/名称/拼音简拼）。GET /api/search?q=gfxc
     * 数据源：腾讯 smartbox 联想接口（GBK 编码），仅返回沪深A股
     */
    @GetMapping("/search")
    public Map<String, Object> search(@org.springframework.web.bind.annotation.RequestParam String q) {
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            // smartbox 要求 UTF-8 编码的查询串（GBK 反而返回空）；返回体的非ASCII均为 Unicode 转义序列
            // 注意：必须用 URI 对象直传，避免 RestTemplate 把已编码的 % 序列二次编码导致中文查询失败
            String url = "https://smartbox.gtimg.cn/s3/?v=2&q=" + java.net.URLEncoder.encode(q, "UTF-8") + "&t=all";
            org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
            headers.set("User-Agent", "Mozilla/5.0");
            headers.set("Referer", "https://gu.qq.com/");
            byte[] bytes = restTemplateBytes(java.net.URI.create(url), headers);
            String body = new String(bytes, java.nio.charset.Charset.forName("GBK"));
            if (body.startsWith("v_hint=\"")) {
                body = body.substring(8, body.lastIndexOf('"'));
            }
            // 条目以 ^ 分隔，字段以 ~ 分隔：market~code~name~pinyin~type
            for (String entry : body.split("\\^")) {
                String[] f = entry.split("~");
                if (f.length < 4) {
                    continue;
                }
                String market = f[0].toLowerCase();
                if (!market.equals("sz") && !market.equals("sh")) {
                    continue; // 只保留沪深股票，过滤基金/REIT等
                }
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("tencentCode", market + f[1]);
                item.put("code", f[1]);
                item.put("name", unescape(f[2]));
                item.put("marketTag", market.equals("sh") ? "沪A" : "深A");
                list.add(item);
            }
        } catch (Exception e) {
            org.slf4j.LoggerFactory.getLogger(MarketController.class)
                    .error("模糊搜索失败: {}", e.getMessage());
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("count", list.size());
        result.put("items", list);
        return result;
    }

    private byte[] restTemplateBytes(java.net.URI uri, org.springframework.http.HttpHeaders headers) throws Exception {
        return new org.springframework.web.client.RestTemplate().exchange(uri, org.springframework.http.HttpMethod.GET,
                new org.springframework.http.HttpEntity<>(headers), byte[].class).getBody();
    }

    /**
     * 还原 smartbox 返回中的转义字符。
     * 注意：源码中不能出现反斜杠紧挨 u 的字面序列（javac 会当作 Unicode 转义），
     * 因此这里用 charAt 比较，不用正则。
     */
    private String unescape(String s) {
        if (s == null || s.isEmpty()) {
            return s;
        }
        StringBuilder sb = new StringBuilder(s.length());
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            // 反斜杠 + u + 4位十六进制 → 还原为字符
            if (c == 92 && i + 5 < s.length() && s.charAt(i + 1) == 'u') {
                try {
                    sb.append((char) Integer.parseInt(s.substring(i + 2, i + 6), 16));
                    i += 5;
                    continue;
                } catch (NumberFormatException ignore) {
                    // 非合法十六进制，按原字符输出
                }
            }
            sb.append(c);
        }
        return sb.toString();
    }

    /** 三阶段选股 + 评分（同步执行，约需数秒） */
    @GetMapping("/analysis")
    public Map<String, Object> analysis() {
        // 大盘环境
        double shPrice = 0;
        List<Quote> sh = marketService.fetchQuotes(List.of("sh000001"));
        if (!sh.isEmpty()) {
            shPrice = sh.get(0).getPrice();
        }

        // 三阶段流水线（东财源失败自动降级新浪源）
        Map<String, Object> detail = screenerService.screenDetail();
        @SuppressWarnings("unchecked")
        List<ScreenerStock> stocks = (List<ScreenerStock>) detail.get("stocks");
        boolean degraded = Boolean.TRUE.equals(detail.get("degraded"));
        List<Map<String, Object>> rows = new ArrayList<>();
        int confirmed = 0;
        for (ScreenerStock s : stocks) {
            signalService.evaluate(s);
            StockScore sc = scoreEngine.score(s, shPrice, 0);
            if (s.isConfirmed()) {
                confirmed++;
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", s.getCode());
            row.put("name", s.getName());
            row.put("price", s.getPrice());
            row.put("changePct", s.getChangePct());
            row.put("mainNetFlow", s.getMainNetFlow());
            row.put("turnoverRate", s.getTurnoverRate());
            row.put("volumeRatio", s.getVolumeRatio());
            row.put("sectorName", s.getSectorName());
            row.put("sectorPct", s.getSectorPct());
            row.put("sectorOk", s.isSectorOk());
            row.put("kdjK", s.getKdjK());
            row.put("kdjD", s.getKdjD());
            row.put("kdjGolden", s.isKdjGolden());
            row.put("confirmed", s.isConfirmed());
            row.put("signalSummary", s.getSignalSummary());
            row.put("score", sc.getTotal());
            row.put("grade", sc.getGrade());
            row.put("suggestion", sc.getSuggestion());
            rows.add(row);
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("time", System.currentTimeMillis());
        result.put("market", Map.of("shIndex", shPrice, "label", screenerService.marketLabel()));
        result.put("count", rows.size());
        result.put("confirmedCount", confirmed);
        result.put("degraded", degraded);
        result.put("degradedNote", detail.get("degradedNote"));
        result.put("stocks", rows);
        return result;
    }
}
