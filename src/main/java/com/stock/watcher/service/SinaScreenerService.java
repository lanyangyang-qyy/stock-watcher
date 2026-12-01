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
import java.util.List;

/**
 * 降级数据源：新浪财经公开排行接口
 * https://vip.stock.finance.sina.com.cn/quotes_service/api/json_v2.php/Market_Center.getHQNodeData
 *
 * 局限（与东财完整源相比）：
 *   - 无主力净流入字段 → 资金面过滤降级为「成交额下限」
 *   - 无行业板块字段 → 跳过板块共振
 *   - 无量比字段 → 跳过量比过滤
 * 用于东财接口被限流/断连时的自动兜底。
 */
@Service
public class SinaScreenerService {

    private static final Logger log = LoggerFactory.getLogger(SinaScreenerService.class);

    /** sort=amount(成交额) 降序，替代不可得的资金流排序 */
    private static final String SINA_URL =
            "https://vip.stock.finance.sina.com.cn/quotes_service/api/json_v2.php"
            + "/Market_Center.getHQNodeData?page=%d&num=100&sort=amount&asc=0&node=hs_a";

    private final WatchProperties props;
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();

    public SinaScreenerService(WatchProperties props) {
        this.props = props;
    }

    public List<ScreenerStock> screen() {
        List<ScreenerStock> passed = new ArrayList<>();
        int page = 1;
        while (page <= props.getScreenerMaxPages()) {
            List<ScreenerStock> rows = fetchPage(page);
            if (rows.isEmpty()) {
                break;
            }
            for (ScreenerStock s : rows) {
                if (matchesDegraded(s)) {
                    passed.add(s);
                }
            }
            if (rows.size() < 100) {
                break;
            }
            page++;
        }
        log.info("新浪降级源选股完成：命中 {} 只", passed.size());
        return passed;
    }

    private List<ScreenerStock> fetchPage(int pn) {
        List<ScreenerStock> list = new ArrayList<>();
        try {
            String body = restTemplate.getForObject(String.format(SINA_URL, pn), String.class);
            JsonNode arr = mapper.readTree(body);
            if (!arr.isArray()) {
                return list;
            }
            for (JsonNode n : arr) {
                ScreenerStock s = parse(n);
                if (s != null) {
                    list.add(s);
                }
            }
        } catch (Exception e) {
            log.error("新浪数据拉取失败 page={}: {}", pn, e.getMessage());
        }
        return list;
    }

    private ScreenerStock parse(JsonNode n) {
        String symbol = n.path("symbol").asText("");   // 如 sz000859 / sh600000 / bj920000
        String name = n.path("name").asText("");
        // 注意：新浪 trade 字段是字符串（如 "10.080"），需用 asDouble 解析
        double price = n.path("trade").asDouble(Double.NaN);
        if (symbol.isBlank() || name.isBlank() || Double.isNaN(price)) {
            return null;
        }
        // 只保留沪深主板（symbol 前缀 sz/sh，代码 00/60 开头），剔除创业板/科创板/北交所
        if (symbol.startsWith("bj")) {
            return null;
        }
        if (symbol.startsWith("sz") && !(codeStartsMainBoard(symbol.substring(2)))) {
            return null;
        }
        if (symbol.startsWith("sh") && !symbol.substring(2).startsWith("60")) {
            return null;
        }
        ScreenerStock s = new ScreenerStock();
        s.setCode(symbol.substring(2));
        s.setTencentCode(symbol);
        s.setName(name);
        s.setPrice(price);
        s.setChangePct(n.path("changepercent").asDouble(0));
        s.setAmount(n.path("amount").asDouble(0));
        s.setTurnoverRate(n.path("turnoverratio").asDouble(0));
        s.setVolumeRatio(0);
        s.setMainNetFlow(0);
        return s;
    }

    private boolean codeStartsMainBoard(String code) {
        return code.startsWith("000") || code.startsWith("001") || code.startsWith("002") || code.startsWith("003");
    }

    /** 降级模式过滤：量价条件保留，资金流/板块/量比跳过 */
    private boolean matchesDegraded(ScreenerStock s) {
        if (s.getName().contains("ST") || s.getName().contains("退")) {
            return false;
        }
        if (s.getPrice() < props.getScreenerMinPrice() || s.getPrice() > props.getScreenerMaxPrice()) {
            return false;
        }
        if (s.getChangePct() < props.getScreenerPctMin() || s.getChangePct() > props.getScreenerPctMax()) {
            return false;
        }
        // 用成交额下限替代资金流过滤（默认5000万，保证活跃度）
        return s.getAmount() >= 50_000_000;
    }
}
