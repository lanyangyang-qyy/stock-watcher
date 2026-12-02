package com.stock.watcher.scheduler;

import com.stock.watcher.config.WatchProperties;
import com.stock.watcher.mapper.QuoteHistoryMapper;
import com.stock.watcher.model.Quote;
import com.stock.watcher.model.QuoteHistory;
import com.stock.watcher.model.ScreenerStock;
import com.stock.watcher.model.StockScore;
import com.stock.watcher.service.EastmoneyScreenerService;
import com.stock.watcher.service.ModelLearningService;
import com.stock.watcher.service.NotifyService;
import com.stock.watcher.service.ScoreEngineService;
import com.stock.watcher.service.TechnicalSignalService;
import com.stock.watcher.service.TencentMarketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.text.SimpleDateFormat;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 每日智能选股任务（默认 15:20）
 * 流程：东财选股 → KDJ/均线二阶段确认 → 多因子评分 → 模型自学习 → 推送飞书
 */
@Component
public class DailyScreenerScheduler {

    private static final Logger log = LoggerFactory.getLogger(DailyScreenerScheduler.class);
    private static final SimpleDateFormat TS = new SimpleDateFormat("yyyy-MM-dd");

    private final WatchProperties props;
    private final EastmoneyScreenerService screenerService;
    private final TechnicalSignalService signalService;
    private final ScoreEngineService scoreEngine;
    private final ModelLearningService learningService;
    private final TencentMarketService marketService;
    private final NotifyService notifyService;
    private final QuoteHistoryMapper quoteHistoryMapper;

    public DailyScreenerScheduler(WatchProperties props,
                                  EastmoneyScreenerService screenerService,
                                  TechnicalSignalService signalService,
                                  ScoreEngineService scoreEngine,
                                  ModelLearningService learningService,
                                  TencentMarketService marketService,
                                  NotifyService notifyService,
                                  QuoteHistoryMapper quoteHistoryMapper) {
        this.props = props;
        this.screenerService = screenerService;
        this.signalService = signalService;
        this.scoreEngine = scoreEngine;
        this.learningService = learningService;
        this.marketService = marketService;
        this.notifyService = notifyService;
        this.quoteHistoryMapper = quoteHistoryMapper;
    }

    @Scheduled(cron = "${watch.cron-screener:0 20 15 * * MON-FRI}")
    public void dailyScreen() {
        // 1. 大盘环境
        double shPrice = 0;
        List<Quote> quotes = marketService.fetchQuotes(List.of("sh000001"));
        if (!quotes.isEmpty()) {
            shPrice = quotes.get(0).getPrice();
        }

        // 2. 选股（东财源失败自动降级新浪源）→ 二阶段信号确认（KDJ/均线）→ 评分（确认通过+5分加成）
        Map<String, Object> detail = screenerService.screenDetail();
        @SuppressWarnings("unchecked")
        List<ScreenerStock> stocks = (List<ScreenerStock>) detail.get("stocks");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> sectors = (List<Map<String, Object>>) detail.get("sectors");
        boolean degraded = Boolean.TRUE.equals(detail.get("degraded"));
        String degradedNote = String.valueOf(detail.getOrDefault("degradedNote", ""));
        Map<String, ScreenerStock> stockMap = new LinkedHashMap<>();
        List<StockScore> scores = new ArrayList<>();
        for (ScreenerStock s : stocks) {
            signalService.evaluate(s);
            stockMap.put(s.getCode(), s);
            StockScore sc = scoreEngine.score(s, shPrice, 0);
            if (s.isConfirmed()) {
                sc.setTotal(Math.min(100, Math.round((sc.getTotal() + 5) * 10) / 10.0));
                sc.getFactors().put("confirmed", 100.0);
            }
            scores.add(sc);
        }
        // 排序：信号确认通过优先，其次按总分
        scores.sort((a, b) -> {
            boolean ca = a.getFactors().containsKey("confirmed");
            boolean cb = b.getFactors().containsKey("confirmed");
            if (ca != cb) {
                return ca ? -1 : 1;
            }
            return Double.compare(b.getTotal(), a.getTotal());
        });

        // 3. 自学习：回看昨日样本的实际表现，修正因子权重
        String yesterday = LocalDate.now().minusDays(1).toString();
        Map<String, Map<String, Double>> yesterdaySamples = new LinkedHashMap<>();
        for (String[] row : learningService.readYesterdaySamples(yesterday)) {
            if (row.length >= 8) {
                Map<String, Double> f = new LinkedHashMap<>();
                f.put("fund", Double.parseDouble(row[3]));
                f.put("trend", Double.parseDouble(row[4]));
                f.put("volume", Double.parseDouble(row[5]));
                f.put("market", Double.parseDouble(row[6]));
                yesterdaySamples.put(row[1], f);
            }
        }
        Map<String, Object> learnReport = Map.of();
        if (!yesterdaySamples.isEmpty()) {
            Map<String, Double> todayPct = new LinkedHashMap<>();
            for (Quote q : marketService.fetchQuotes(new ArrayList<>(yesterdaySamples.keySet()))) {
                todayPct.put(q.getCode(), q.getChangePct());
            }
            boolean shUp = quotes.size() == 1 && quotes.get(0).getChangePct() > 0;
            learnReport = learningService.learn(yesterday, yesterdaySamples, todayPct, shUp);
        }

        // 4. 记录今日样本（供明日学习）+ 选股结果归档（MySQL）
        String today = TS.format(new Date());
        for (StockScore sc : scores) {
            learningService.record(today, sc.getCode(), sc.getName(), sc.getFactors(), sc.getTotal());
            ScreenerStock s = stockMap.get(sc.getCode());
            try {
                QuoteHistory row = new QuoteHistory();
                row.setCode(sc.getCode());
                row.setName(sc.getName());
                row.setPrice(s != null ? java.math.BigDecimal.valueOf(s.getPrice()) : java.math.BigDecimal.ZERO);
                row.setChangePct(s != null ? java.math.BigDecimal.valueOf(s.getChangePct()) : java.math.BigDecimal.ZERO);
                row.setScore(java.math.BigDecimal.valueOf(sc.getTotal()));
                row.setSnapDate(LocalDate.now());
                quoteHistoryMapper.insert(row);
            } catch (Exception e) {
                log.warn("选股结果归档失败 {}: {}", sc.getCode(), e.getMessage());
            }
        }

        // 5. 推送报告
        notifyService.send(buildReport(scores, stockMap, sectors, shPrice, learnReport, degraded, degradedNote), false);
    }

    private String buildReport(List<StockScore> scores,
                               Map<String, ScreenerStock> stockMap,
                               List<Map<String, Object>> sectors,
                               double shPrice,
                               Map<String, Object> learnReport,
                               boolean degraded,
                               String degradedNote) {
        StringBuilder sb = new StringBuilder();
        sb.append("【🧠 智能选股·盯盘】").append(TS.format(new Date())).append("\n");
        sb.append("范围：").append(screenerService.marketLabel())
          .append(" | 大盘环境：沪指").append(String.format("%.2f", shPrice)).append("\n");
        if (degraded) {
            sb.append("⚠️ 数据源降级：").append(degradedNote).append("\n");
        }
        sb.append("\n");

        // 板块参考（主力净流入TOP10）
        if (sectors != null && !sectors.isEmpty()) {
            sb.append("▍板块主力资金参考（净流入TOP10）\n");
            int secLimit = Math.min(sectors.size(), 10);
            for (int i = 0; i < secLimit; i++) {
                Map<String, Object> sec = sectors.get(i);
                sb.append(String.format("%d. %s %+.2f%% 主力+%.0f亿%n",
                        i + 1, sec.get("name"), (Double) sec.get("pct"),
                        (Double) sec.get("mainFlow") / 100_000_000));
            }
            sb.append("\n");
        }

        if (scores.isEmpty()) {
            sb.append("今日无个股通过「量价+板块共振」筛选（调整日属正常），不强行凑数。\n");
        } else {
            long confirmedTotal = scores.stream()
                    .filter(sc -> stockMap.get(sc.getCode()).isConfirmed()).count();
            sb.append("▍个股全量名单（量价+板块共振后共 ").append(scores.size())
              .append(" 只，信号二次确认通过 ").append(confirmedTotal).append(" 只）\n\n");

            // 全量展示：确认通过的在前，每只一行紧凑格式
            int idx = 1;
            for (StockScore sc : scores) {
                ScreenerStock s = stockMap.get(sc.getCode());
                sb.append(String.format("%d. %s(%s) %.2f %+.2f%% [%s%s] %s | 板块:%s%+.1f%%%n",
                        idx++, sc.getName(), sc.getCode(), s.getPrice(), s.getChangePct(),
                        s.isConfirmed() ? "✅" : "❌", String.format("%.0f", sc.getTotal()),
                        s.getSignalSummary(), s.getSectorName(), s.getSectorPct()));
            }
            sb.append("\n✅=KDJ多头且站上MA5（可重点研究）；❌=信号未确认（仅观察）\n");
            sb.append("✅票建议：小仓试探（≤1/3仓），破买入日低点离场。\n");
        }

        // 模型状态
        sb.append("\n▍模型自学习状态\n");
        if (learnReport.isEmpty()) {
            sb.append("样本积累中（需≥3个有效样本开始修正权重）\n");
        } else {
            sb.append("昨日样本核对：").append(learnReport.get("good")).append("对/")
              .append(learnReport.get("bad")).append("错，权重已自适应修正\n");
        }
        sb.append("当前权重 资金").append(learningService.currentWeights().get("fund"))
          .append(" 走势").append(learningService.currentWeights().get("trend"))
          .append(" 量能").append(learningService.currentWeights().get("volume"))
          .append(" 大盘").append(learningService.currentWeights().get("market")).append("\n");
        if (learningService.getEvaluatedSamples() > 0) {
            sb.append("历史命中率：").append(String.format("%.0f%%",
                    learningService.getCorrectPredictions() * 100.0 / learningService.getEvaluatedSamples()))
              .append("（").append(learningService.getEvaluatedSamples()).append("样本）\n");
        }
        sb.append("\n评分与信号为客观数据计算，不构成投资建议。");
        return sb.toString();
    }
}
