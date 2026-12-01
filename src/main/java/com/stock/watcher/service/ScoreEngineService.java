package com.stock.watcher.service;

import com.stock.watcher.model.ScreenerStock;
import com.stock.watcher.model.StockScore;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 多因子量化评分引擎
 *
 * 四因子模型（各因子归一化到 0~100，加权求和）：
 *   fund    资金面：当日主力净流入强度（默认权重0.40）
 *   trend   走势面：当日涨跌幅落在健康区间（默认权重0.25）
 *   volume  量能面：量比+换手率是否处于活跃不异常区间（默认权重0.15）
 *   market  大盘面：沪指位置与市场恐慌度（默认权重0.20）
 *
 * 权重由 ModelLearningService 根据历史命中情况每日自适应修正。
 */
@Service
public class ScoreEngineService {

    private static final Logger log = LoggerFactory.getLogger(ScoreEngineService.class);

    private final ModelLearningService learningService;

    public ScoreEngineService(ModelLearningService learningService) {
        this.learningService = learningService;
    }

    /**
     * @param s              个股行情
     * @param shIndexPrice   沪指最新点位
     * @param limitDownCount 全市场跌停家数
     */
    public StockScore score(ScreenerStock s, double shIndexPrice, int limitDownCount) {
        Map<String, Double> factors = new LinkedHashMap<>();
        Map<String, Double> weights = learningService.currentWeights();

        // 1. 资金面：主力净流入 2000万=满分，0元=50分，越流出台越低
        double fund = clamp(s.getMainNetFlow() / 20_000_000 * 50 + 50);
        factors.put("fund", fund);

        // 2. 走势面：温和上涨最优（0~5%=100），横盘(−3~0)=65，大跌(≤−3)=30，暴涨(≥7)=40（追高风险）
        double pct = s.getChangePct();
        double trend;
        if (pct >= 0 && pct < 5) {
            trend = 100 - pct * 4;                       // 100→80 温和上行
        } else if (pct >= 5) {
            trend = Math.max(40, 80 - (pct - 5) * 8);    // 冲高回落风险
        } else if (pct >= -3) {
            trend = 65 + (pct + 3) * 5;                  // 50→65
        } else {
            trend = Math.max(20, 50 + (pct + 3) * 10);   // 深跌
        }
        factors.put("trend", clamp(trend));

        // 3. 量能面：量比1.0~2.5为健康放量，换手2~10%为活跃不异常
        double vr = s.getVolumeRatio();
        double vrScore = vr <= 0 ? 40 : (vr <= 1 ? 60 + vr * 20
                : vr <= 2.5 ? 100 - Math.abs(vr - 1.8) * 15
                : Math.max(50, 90 - (vr - 2.5) * 12));
        double tr = s.getTurnoverRate();
        double trScore = tr < 1 ? 50 : (tr <= 2 ? 75 : tr <= 10 ? 95 : Math.max(40, 95 - (tr - 10) * 8));
        factors.put("volume", clamp(vrScore * 0.5 + trScore * 0.5));

        // 4. 大盘面：沪指3600上方基准85，下方55；跌停≥30再扣减
        double market = shIndexPrice >= 3600 ? 85 : 55;
        if (limitDownCount >= 30) {
            market -= 25;
        } else if (limitDownCount >= 15) {
            market -= 10;
        }
        factors.put("market", clamp(market));

        // 加权总分
        double total = factors.get("fund") * weights.get("fund")
                + factors.get("trend") * weights.get("trend")
                + factors.get("volume") * weights.get("volume")
                + factors.get("market") * weights.get("market");

        StockScore score = new StockScore();
        score.setCode(s.getCode());
        score.setName(s.getName());
        score.setPrice(s.getPrice());
        score.setChangePct(s.getChangePct());
        score.setFactors(factors);
        score.setTotal(round1(total));
        score.setGrade(gradeOf(total));
        score.setSuggestion(suggestionOf(total, s));
        return score;
    }

    private String gradeOf(double total) {
        if (total >= 80) {
            return "A";
        }
        if (total >= 65) {
            return "B";
        }
        if (total >= 50) {
            return "C";
        }
        return "D";
    }

    private String suggestionOf(double total, ScreenerStock s) {
        if (total >= 80) {
            return "多因子共振，可小仓试探（≤1/3仓），破买入日低点离场";
        }
        if (total >= 65) {
            return "条件较齐，列入观察，等回踩缩量再介入";
        }
        if (total >= 50) {
            return "信号一般，仅观察";
        }
        return "多因子走弱，回避";
    }

    private double clamp(double v) {
        return round1(Math.max(0, Math.min(100, v)));
    }

    private double round1(double v) {
        return Math.round(v * 10) / 10.0;
    }
}
