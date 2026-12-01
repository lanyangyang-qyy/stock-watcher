package com.stock.watcher.scheduler;

import com.stock.watcher.config.WatchProperties;
import com.stock.watcher.model.Quote;
import com.stock.watcher.service.NotifyService;
import com.stock.watcher.service.TencentMarketService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;

/**
 * 盯盘调度器：@Scheduled 定时任务
 * 1. 盘中快报：交易时段每半小时（10:00/10:30/11:00/11:30、13:00/13:30/14:00/14:30）
 * 2. 收盘复盘：每个交易日 15:05
 * cron 均可在 application.yml 中覆盖
 */
@Component
public class MarketWatchScheduler {

    private static final Logger log = LoggerFactory.getLogger(MarketWatchScheduler.class);
    private static final SimpleDateFormat TS = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    private final WatchProperties props;
    private final TencentMarketService marketService;
    private final NotifyService notifyService;

    public MarketWatchScheduler(WatchProperties props,
                                TencentMarketService marketService,
                                NotifyService notifyService) {
        this.props = props;
        this.marketService = marketService;
        this.notifyService = notifyService;
    }

    /**
     * 盘中快报（默认每半小时）
     */
    @Scheduled(cron = "${watch.cron-intraday:0 0/30 10-11,13-14 * * MON-FRI}")
    public void intradayReport() {
        if (!isTradingTime()) {
            log.debug("非交易时段，跳过盘中快报");
            return;
        }
        String report = buildReport(false);
        notifyService.send(report, report.contains("预警"));
    }

    /**
     * 收盘复盘（默认 15:05）
     */
    @Scheduled(cron = "${watch.cron-close:0 5 15 * * MON-FRI}")
    public void closingReport() {
        String report = buildReport(true);
        notifyService.send(report, report.contains("预警"));
    }

    // ---------------- internal ----------------

    private String buildReport(boolean closing) {
        StringBuilder sb = new StringBuilder();
        sb.append("## A股").append(closing ? "收盘复盘" : "盘中快报").append("\n");
        sb.append("时间：").append(TS.format(new Date())).append("\n\n");

        List<Quote> quotes = marketService.fetchQuotes(props.getCodes());
        if (quotes.isEmpty()) {
            sb.append("行情数据拉取失败，请检查网络或数据源。");
            return sb.toString();
        }

        sb.append("| 指数 | 最新 | 涨跌幅 | 最高 | 最低 |\n");
        sb.append("|---|---|---|---|---|\n");
        Quote sh = null;
        double totalAmount = 0;
        for (Quote q : quotes) {
            sb.append(String.format("| %s | %.2f | %+.2f%% | %.2f | %.2f |\n",
                    q.getName(), q.getPrice(), q.getChangePct(), q.getHigh(), q.getLow()));
            if (q.getCode().equalsIgnoreCase("sh000001")) {
                sh = q;
            }
            totalAmount += q.getAmount();
        }
        sb.append(String.format("\n监控指数合计成交额：约 %.0f 亿\n", totalAmount));

        // 关键位与预警判断
        boolean alert = false;
        if (sh != null) {
            double keyLevel = props.getIndexAlertPrice();
            sb.append(String.format("\n沪指关键位：%.0f，当前 %.2f，%s\n",
                    keyLevel, sh.getPrice(),
                    sh.getPrice() >= keyLevel ? "✅ 关键位上方" : "⚠️ 已跌破关键位"));
            if (sh.getPrice() < keyLevel) {
                sb.append("> ⚠️ 预警：沪指跌破关键位，建议降仓观察\n");
                alert = true;
            }
        }
        for (Quote q : quotes) {
            if (q.getChangePct() <= -props.getPctAlert()) {
                sb.append(String.format("> ⚠️ 预警：%s 跌幅 %.2f%% 超过阈值\n", q.getName(), q.getChangePct()));
                alert = true;
            }
            if (q.getChangePct() >= props.getPctAlert()) {
                sb.append(String.format("> %s 大涨 %.2f%%\n", q.getName(), q.getChangePct()));
            }
        }
        if (!alert) {
            sb.append("\n无异常，正常运行。");
        }
        sb.append("\n数据可能有延迟，不构成投资建议。");
        return sb.toString();
    }

    /**
     * 交易时段判断：9:30-11:30、13:00-15:00（周六日由 cron MON-FRI 排除）
     */
    private boolean isTradingTime() {
        java.util.Calendar c = java.util.Calendar.getInstance();
        int hm = c.get(java.util.Calendar.HOUR_OF_DAY) * 100 + c.get(java.util.Calendar.MINUTE);
        return (hm >= 930 && hm <= 1130) || (hm >= 1300 && hm <= 1500);
    }
}
