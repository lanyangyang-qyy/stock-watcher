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

    public MarketController(WatchProperties props,
                            TencentMarketService marketService,
                            EastmoneyScreenerService screenerService,
                            TechnicalSignalService signalService,
                            ScoreEngineService scoreEngine) {
        this.props = props;
        this.marketService = marketService;
        this.screenerService = screenerService;
        this.signalService = signalService;
        this.scoreEngine = scoreEngine;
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
