package com.stock.watcher.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.stock.watcher.model.ScreenerStock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.List;

/**
 * 二阶段技术信号确认服务
 *
 * 数据源：腾讯K线接口 web.ifzq.gtimg.cn（前复权日K，60根）
 * 指标：KDJ(9,3,3)、MA5/MA10/MA20
 *
 * 确认规则（confirmed = KDJ多头 且 收盘站上MA5）：
 *   kdjGolden   KDJ当日金叉（K上穿D）—— 最强买点信号
 *   kdjBullish  KDJ多头（K>D）
 *   aboveMa5    收盘站上5日线 —— 短线企稳
 *   aboveMa20   收盘站上20日线 —— 中期趋势
 *   maShortBull MA5≥MA10 —— 均线短多
 */
@Service
public class TechnicalSignalService {

    private static final Logger log = LoggerFactory.getLogger(TechnicalSignalService.class);

    private static final String KLINE_URL =
            "https://web.ifzq.gtimg.cn/appstock/app/fqkline/get?param=%s,day,,,%d,qfq";

    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper mapper = new ObjectMapper();

    /**
     * 对单只股票拉取K线并计算信号，结果写回 stock 的信号字段
     */
    public void evaluate(ScreenerStock stock) {
        try {
            String body = restTemplate.getForObject(
                    String.format(KLINE_URL, stock.getTencentCode(), 60), String.class);
            JsonNode days = mapper.readTree(body)
                    .path("data").path(stock.getTencentCode())
                    .path("qfqday");
            if (!days.isArray() || days.size() < 25) {
                days = mapper.readTree(body)
                        .path("data").path(stock.getTencentCode())
                        .path("day");
            }
            if (!days.isArray() || days.size() < 25) {
                stock.setSignalSummary("K线数据不足，无法确认");
                return;
            }

            // 日K数组格式：[日期, 开, 收, 高, 低, 量]
            List<double[]> closes = new ArrayList<>(); // 收盘价序列
            List<double[]> highLow = new ArrayList<>(); // {high, low}
            for (JsonNode d : days) {
                closes.add(new double[]{d.get(2).asDouble()});
                highLow.add(new double[]{d.get(3).asDouble(), d.get(4).asDouble()});
            }
            int n = closes.size();
            double todayClose = closes.get(n - 1)[0];

            // ---- KDJ(9,3,3) ----
            double k = 50, d = 50, prevK = 50, prevD = 50;
            for (int i = 8; i < n; i++) {
                double hh = Double.MIN_VALUE, ll = Double.MAX_VALUE;
                for (int j = i - 8; j <= i; j++) {
                    hh = Math.max(hh, highLow.get(j)[0]);
                    ll = Math.min(ll, highLow.get(j)[1]);
                }
                double close = closes.get(i)[0];
                double rsv = (hh - ll) == 0 ? 50 : (close - ll) / (hh - ll) * 100;
                prevK = k;
                prevD = d;
                k = 2.0 / 3 * k + 1.0 / 3 * rsv;
                d = 2.0 / 3 * d + 1.0 / 3 * rsv;
            }
            boolean kdjGolden = k > d && prevK <= prevD;
            boolean kdjBullish = k > d;

            // ---- 均线 ----
            double ma5 = ma(closes, n, 5);
            double ma10 = ma(closes, n, 10);
            double ma20 = ma(closes, n, 20);
            boolean aboveMa5 = todayClose >= ma5;
            boolean aboveMa20 = todayClose >= ma20;
            boolean maShortBull = ma5 >= ma10;

            stock.setKdjK(round1(k));
            stock.setKdjD(round1(d));
            stock.setKdjGolden(kdjGolden);
            stock.setKdjBullish(kdjBullish);
            stock.setAboveMa5(aboveMa5);
            stock.setAboveMa20(aboveMa20);
            stock.setMaShortBull(maShortBull);
            stock.setConfirmed(kdjBullish && aboveMa5);

            // 信号摘要
            StringBuilder sb = new StringBuilder();
            if (kdjGolden) {
                sb.append("KDJ金叉今日触发✨ ");
            } else if (kdjBullish) {
                sb.append(String.format("KDJ多头(K%.0f>D%.0f) ", k, d));
            } else {
                sb.append(String.format("KDJ空头(K%.0f<D%.0f) ", k, d));
            }
            sb.append(aboveMa5 ? "站上MA5 " : "MA5下方 ");
            sb.append(maShortBull ? "MA5≥MA10 " : "MA5<MA10 ");
            sb.append(aboveMa20 ? "站上MA20" : "MA20下方");
            stock.setSignalSummary(sb.toString().trim());
        } catch (Exception e) {
            log.error("信号计算失败 {}: {}", stock.getTencentCode(), e.getMessage());
            stock.setSignalSummary("信号计算异常");
        }
    }

    /**
     * 拉取收盘价序列（供前端迷你走势图），tencentCode 形如 sz000859
     */
    public List<Double> fetchCloses(String tencentCode, int days) {
        List<Double> closes = new ArrayList<>();
        try {
            String body = restTemplate.getForObject(
                    String.format(KLINE_URL, tencentCode, days), String.class);
            JsonNode data = mapper.readTree(body).path("data").path(tencentCode);
            JsonNode arr = data.path("qfqday").isArray() ? data.path("qfqday") : data.path("day");
            if (arr.isArray()) {
                for (JsonNode d : arr) {
                    closes.add(d.get(2).asDouble());
                }
            }
        } catch (Exception e) {
            log.error("拉取收盘价失败 {}: {}", tencentCode, e.getMessage());
        }
        return closes;
    }

    private double ma(List<double[]> closes, int n, int period) {
        double sum = 0;
        for (int i = n - period; i < n; i++) {
            sum += closes.get(i)[0];
        }
        return sum / period;
    }

    private double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
