package com.stock.watcher.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stock.watcher.config.WatchProperties;
import com.stock.watcher.model.ScreenerStock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 东方财富公开接口选股器（免密钥）
 *
 * 三阶段流水线：
 *   ① 量价初筛：深证主板全量翻页（按接口total自动翻页，单页100条）→ 多条件过滤
 *   ② 板块共振：个股所属行业板块须 板块上涨 或 板块主力净流入为正
 *   ③ （KDJ/均线信号确认由 TechnicalSignalService 在调度器中完成）
 *
 * 股票字段：f12代码 f14名称 f2最新价 f3涨跌幅 f6成交额 f8换手率 f10量比 f62主力净流入 f100行业板块
 * 板块接口：fs=m:90+t:2（行业板块），f14板块名 f3涨跌幅 f62主力净流入
 */
@Service
public class EastmoneyScreenerService {

    private static final Logger log = LoggerFactory.getLogger(EastmoneyScreenerService.class);

    /** 东财市场代码：%s 位置注入 fs 参数（fs 由 screener-market 配置动态生成） */
    private static final String STOCK_URL =
            "https://push2.eastmoney.com/api/qt/clist/get?pn=%d&pz=100&po=1&np=1"
            + "&fltt=2&invt=2&fid=f62&fs=%s"
            + "&fields=f12,f14,f2,f3,f6,f8,f10,f62,f100";
    private static final String SECTOR_URL =
            "https://push2.eastmoney.com/api/qt/clist/get?pn=%d&pz=100&po=1&np=1"
            + "&fltt=2&invt=2&fid=f62&fs=m:90+t:2"
            + "&fields=f14,f3,f62";

    private final WatchProperties props;
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper = new ObjectMapper();
    private final SinaScreenerService sinaScreenerService;

    /** 东财接口拒绝无 UA 请求，必须携带浏览器 UA */
    private String getJson(String url) {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.set("User-Agent", "Mozilla/5.0 (Windows NT 10.0; Win64; x64)");
        headers.set("Referer", "https://quote.eastmoney.com/");
        org.springframework.http.HttpEntity<Void> entity = new org.springframework.http.HttpEntity<>(headers);
        return restTemplate.exchange(url, org.springframework.http.HttpMethod.GET, entity, String.class).getBody();
    }

    public EastmoneyScreenerService(WatchProperties props, SinaScreenerService sinaScreenerService) {
        this.props = props;
        this.sinaScreenerService = sinaScreenerService;
    }

    /**
     * 执行选股：全量翻页 → 量价过滤 → 板块共振过滤（结果按主力净流入降序）
     */
    @SuppressWarnings("unchecked")
    public List<ScreenerStock> screen() {
        return (List<ScreenerStock>) screenDetail().get("stocks");
    }

    /**
     * 选股主流程：东财完整源（量价+板块共振）优先；请求失败/被限流时自动降级到新浪源
     * 返回 {"stocks": [...], "sectors": [...], "degraded": true/false, "degradedNote": ...}
     */
    public Map<String, Object> screenDetail() {
        Map<String, Object> result = new HashMap<>();
        boolean eastOk = false;
        List<ScreenerStock> passed = new ArrayList<>();
        List<Map<String, Object>> sectors = new ArrayList<>();
        try {
            sectors = fetchSectors();
            Map<String, Map<String, Object>> sectorMap = new HashMap<>();
            for (Map<String, Object> sec : sectors) {
                sectorMap.put((String) sec.get("name"), sec);
            }

            // ---- 股票全量翻页 + 过滤 ----
            String fs = fsParam();
            int page = 1;
            while (page <= props.getScreenerMaxPages()) {
                JsonNode diff = fetchStockPage(page, fs);
                if (diff == null || diff.isEmpty()) {
                    break;
                }
                eastOk = true; // 至少一页拉取成功
                for (JsonNode n : diff) {
                    ScreenerStock s = parseStock(n);
                    if (s == null) {
                        continue;
                    }
                    joinSector(s, sectorMap);
                    if (matches(s)) {
                        passed.add(s);
                    }
                }
                if (diff.size() < 100) {
                    break; // 最后一页
                }
                page++;
            }
            passed.sort((a, b) -> Double.compare(b.getMainNetFlow(), a.getMainNetFlow()));
        } catch (Exception e) {
            log.warn("东财源异常，准备降级: {}", e.getMessage());
        }

        if (eastOk && !passed.isEmpty()) {
            result.put("stocks", passed);
            result.put("sectors", sectors);
            result.put("degraded", false);
            log.info("选股完成（东财源）：命中 {} 只", passed.size());
            return result;
        }

        // 降级：新浪源（无资金流/板块/量比维度）
        log.warn("东财源不可用或为空，降级到新浪数据源");
        List<ScreenerStock> sinaStocks = sinaScreenerService.screen();
        sinaStocks.sort((a, b) -> Double.compare(b.getAmount(), a.getAmount()));
        result.put("stocks", sinaStocks);
        result.put("sectors", new ArrayList<>());
        result.put("degraded", true);
        result.put("degradedNote", "东财接口限流，已切换新浪降级源：资金流/板块/量比维度缺失，降低触发频率后自动恢复完整模式");
        return result;
    }

    /** 市场范围 → 东财 fs 参数 */
    private String fsParam() {
        return switch (props.getScreenerMarket() == null ? "sz" : props.getScreenerMarket().toLowerCase()) {
            case "sh" -> "m:1+t:2";                                  // 上证主板
            case "all" -> "m:0+t:6,m:0+t:80,m:1+t:2,m:1+t:23";       // 沪深主板+创业板+科创板
            default -> "m:0+t:6";                                    // 深证主板
        };
    }

    /** 市场范围中文名（报告用） */
    public String marketLabel() {
        return switch (props.getScreenerMarket() == null ? "sz" : props.getScreenerMarket().toLowerCase()) {
            case "sh" -> "上证主板";
            case "all" -> "全市场A股";
            default -> "深证主板";
        };
    }

    /** 6位代码 → 腾讯格式（6开头沪市sh，其余深市sz） */
    private String tencentCodeOf(String code) {
        return code.startsWith("6") ? "sh" + code : "sz" + code;
    }

    private JsonNode fetchStockPage(int pn, String fs) {
        try {
            String body = getJson(String.format(STOCK_URL, pn, fs));
            JsonNode data = objectMapper.readTree(body).path("data");
            JsonNode diff = data.path("diff");
            if (!diff.isArray() || diff.isEmpty()) {
                return null;
            }
            return diff;
        } catch (Exception e) {
            log.error("拉取选股数据失败 page={}: {}", pn, e.getMessage());
            return null;
        }
    }

    private List<Map<String, Object>> fetchSectors() {
        List<Map<String, Object>> list = new ArrayList<>();
        try {
            for (int pn = 1; pn <= 2; pn++) {
                String body = getJson(String.format(SECTOR_URL, pn));
                JsonNode diff = objectMapper.readTree(body).path("data").path("diff");
                if (!diff.isArray()) {
                    break;
                }
                for (JsonNode n : diff) {
                    if (!n.path("f3").isNumber()) {
                        continue;
                    }
                    Map<String, Object> sec = new HashMap<>();
                    sec.put("name", n.path("f14").asText());
                    sec.put("pct", n.path("f3").asDouble());
                    sec.put("mainFlow", n.path("f62").asDouble(0));
                    list.add(sec);
                }
                if (diff.size() < 100) {
                    break;
                }
            }
            list.sort((a, b) -> Double.compare((Double) b.get("mainFlow"), (Double) a.get("mainFlow")));
        } catch (Exception e) {
            log.error("拉取板块数据失败: {}", e.getMessage());
        }
        return list;
    }

    private ScreenerStock parseStock(JsonNode n) {
        String code = n.path("f12").asText("");
        String name = n.path("f14").asText("");
        JsonNode price = n.path("f2");
        if (code.isEmpty() || name.isEmpty() || !price.isNumber()) {
            return null; // 停牌等无行情数据
        }
        ScreenerStock s = new ScreenerStock();
        s.setCode(code);
        s.setTencentCode(tencentCodeOf(code));
        s.setName(name);
        s.setPrice(price.asDouble());
        s.setChangePct(n.path("f3").asDouble(0));
        s.setAmount(n.path("f6").asDouble(0));
        s.setTurnoverRate(n.path("f8").asDouble(0));
        s.setVolumeRatio(n.path("f10").asDouble(0));
        s.setMainNetFlow(n.path("f62").asDouble(0));
        s.setSectorName(n.path("f100").asText(""));
        return s;
    }

    /** 板块共振：板块当日上涨 或 板块主力净流入为正 */
    private void joinSector(ScreenerStock s, Map<String, Map<String, Object>> sectorMap) {
        Map<String, Object> sec = sectorMap.get(s.getSectorName());
        if (sec == null) {
            s.setSectorPct(0);
            s.setSectorMainFlow(0);
            s.setSectorOk(false);
            return;
        }
        s.setSectorPct((Double) sec.get("pct"));
        s.setSectorMainFlow((Double) sec.get("mainFlow"));
        s.setSectorOk(s.getSectorPct() >= props.getScreenerSectorPctMin()
                || s.getSectorMainFlow() > 0);
    }

    /** 量价过滤，全部条件可在 application.yml 调整 */
    private boolean matches(ScreenerStock s) {
        if (s.getName().contains("ST") || s.getName().contains("退")) {
            return false;
        }
        if (s.getPrice() < props.getScreenerMinPrice() || s.getPrice() > props.getScreenerMaxPrice()) {
            return false;
        }
        if (s.getChangePct() < props.getScreenerPctMin() || s.getChangePct() > props.getScreenerPctMax()) {
            return false;
        }
        if (s.getMainNetFlow() < props.getScreenerMinMainFlow()) {
            return false;
        }
        if (s.getTurnoverRate() < props.getScreenerMinTurnover()
                || s.getTurnoverRate() > props.getScreenerMaxTurnover()) {
            return false;
        }
        if (s.getVolumeRatio() < props.getScreenerMinVolumeRatio()) {
            return false;
        }
        // 板块共振过滤
        return s.isSectorOk();
    }
}
