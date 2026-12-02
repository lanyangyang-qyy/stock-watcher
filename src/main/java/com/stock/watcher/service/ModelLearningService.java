package com.stock.watcher.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.stock.watcher.mapper.LearnSampleMapper;
import com.stock.watcher.model.LearnSample;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 模型自学习服务（在线权重自适应）
 *
 * 原理：每天评分后把 (日期, 代码, 各因子分, 总分) 写入 MySQL learn_sample 表；
 * 次日运行时回看昨日样本，用腾讯行情拉取其今日实际涨跌，判定预测对错；
 * 按"各因子在预测正确样本中的命中率"微调权重（学习率0.05，权重钳制在0.10~0.60），
 * 持久化到 data/model_state.json。样本越多权重越贴近本池子的真实规律。
 *
 * 说明：这是可解释的在线学习（多因子权重自适应），不是神经网络；
 * 小数据量下它比深度学习更稳、不会过拟合幻觉。
 */
@Service
public class ModelLearningService {

    private static final Logger log = LoggerFactory.getLogger(ModelLearningService.class);

    private static final Path DATA_DIR = Path.of("data");
    private static final Path MODEL_STATE = DATA_DIR.resolve("model_state.json");

    /** 学习率：每日权重修正幅度上限 */
    private static final double LEARNING_RATE = 0.05;
    private static final double WEIGHT_MIN = 0.10;
    private static final double WEIGHT_MAX = 0.60;

    private static final List<String> FACTORS = List.of("fund", "trend", "volume", "market");

    private final ObjectMapper mapper = new ObjectMapper().enable(SerializationFeature.INDENT_OUTPUT);
    private final LearnSampleMapper learnSampleMapper;

    /** 权重（内存缓存，启动时从磁盘加载/初始化） */
    private Map<String, Double> weights;

    /** 累计统计：评估样本数、预测正确数 */
    private int evaluatedSamples;
    private int correctPredictions;

    public ModelLearningService(LearnSampleMapper learnSampleMapper) {
        this.learnSampleMapper = learnSampleMapper;
        this.weights = loadOrDefault();
        loadStats();
    }

    public Map<String, Double> currentWeights() {
        return weights;
    }

    public int getEvaluatedSamples() {
        return evaluatedSamples;
    }

    public int getCorrectPredictions() {
        return correctPredictions;
    }

    /**
     * 记录当日评分样本（收盘后调用，写入 MySQL learn_sample 表，同日同代码幂等）
     */
    public synchronized void record(String date, String code, String name, Map<String, Double> factors, double total) {
        try {
            LocalDate snapDate = LocalDate.parse(date);
            LearnSample exist = learnSampleMapper.selectOne(new LambdaQueryWrapper<LearnSample>()
                    .eq(LearnSample::getSnapDate, snapDate)
                    .eq(LearnSample::getCode, code));
            if (exist == null) {
                exist = new LearnSample();
                exist.setSnapDate(snapDate);
                exist.setCode(code);
            }
            exist.setName(name);
            exist.setFundScore(BigDecimal.valueOf(factors.getOrDefault("fund", 0.0)));
            exist.setTrendScore(BigDecimal.valueOf(factors.getOrDefault("trend", 0.0)));
            exist.setVolumeScore(BigDecimal.valueOf(factors.getOrDefault("volume", 0.0)));
            exist.setMarketScore(BigDecimal.valueOf(factors.getOrDefault("market", 0.0)));
            exist.setTotalScore(BigDecimal.valueOf(total));
            if (exist.getId() == null) {
                learnSampleMapper.insert(exist);
            } else {
                learnSampleMapper.updateById(exist);
            }
        } catch (Exception e) {
            log.error("写入评分样本失败: {}", e.getMessage());
        }
    }

    /**
     * 自学习：用昨日样本的实际涨跌修正权重，并把实际结果回写数据库
     *
     * @param yesterday       昨日日期（yyyy-MM-dd）
     * @param yesterdayCodes  昨日评分样本 (code -> 昨日各因子分)
     * @param todayPct        (code -> 今日实际涨跌幅%)
     * @param shUp            今日沪指是否上涨（作为基准：跑赢大盘才算预测正确）
     */
    public synchronized Map<String, Object> learn(String yesterday,
                                                  Map<String, Map<String, Double>> yesterdayCodes,
                                                  Map<String, Double> todayPct,
                                                  boolean shUp) {
        int good = 0;
        int bad = 0;
        // 各因子：命中样本里的平均分 vs 未命中样本里的平均分 → 差值决定权重修正方向
        Map<String, Double> hitFactorSum = new LinkedHashMap<>();
        Map<String, Double> missFactorSum = new LinkedHashMap<>();
        FACTORS.forEach(f -> {
            hitFactorSum.put(f, 0.0);
            missFactorSum.put(f, 0.0);
        });

        for (var entry : yesterdayCodes.entrySet()) {
            Double pct = todayPct.get(entry.getKey());
            if (pct == null) {
                continue;
            }
            boolean hit = pct > (shUp ? 0.5 : 0); // 大盘涨时要求跑赢0.5%，大盘跌时抗跌即可
            evaluatedSamples++;
            // 实际结果回写 MySQL
            try {
                LearnSample sample = learnSampleMapper.selectOne(new LambdaQueryWrapper<LearnSample>()
                        .eq(LearnSample::getSnapDate, LocalDate.parse(yesterday))
                        .eq(LearnSample::getCode, entry.getKey()));
                if (sample != null) {
                    sample.setActualChange(BigDecimal.valueOf(pct));
                    sample.setHit(hit);
                    learnSampleMapper.updateById(sample);
                }
            } catch (Exception e) {
                log.warn("回写样本实际结果失败: {}", e.getMessage());
            }
            Map<String, Double> f = entry.getValue();
            var target = hit ? hitFactorSum : missFactorSum;
            for (String factor : FACTORS) {
                target.merge(factor, f.getOrDefault(factor, 0.0), Double::sum);
            }
            if (hit) {
                good++;
            } else {
                bad++;
            }
        }

        int samples = good + bad;
        if (samples >= 3) {
            correctPredictions += good;
            for (String factor : FACTORS) {
                double hitAvg = good > 0 ? hitFactorSum.get(factor) / good : 0;
                double missAvg = bad > 0 ? missFactorSum.get(factor) / bad : 0;
                // 命中样本中该因子得分越高 → 权重上调
                double adjust = LEARNING_RATE * Math.signum(hitAvg - missAvg);
                double w = weights.get(factor);
                weights.put(factor, Math.round(Math.max(WEIGHT_MIN, Math.min(WEIGHT_MAX, w + adjust)) * 100) / 100.0);
            }
            saveState();
            log.info("自学习完成：样本{} 命中{}，新权重 {}", samples, good, weights);
        }

        Map<String, Object> report = new LinkedHashMap<>();
        report.put("samples", samples);
        report.put("good", good);
        report.put("bad", bad);
        report.put("weights", weights);
        return report;
    }

    private Map<String, Double> loadOrDefault() {
        Map<String, Double> w = new LinkedHashMap<>();
        try {
            if (Files.exists(MODEL_STATE)) {
                Map<String, Object> state = mapper.readValue(Files.readString(MODEL_STATE), Map.class);
                Map<String, Object> saved = (Map<String, Object>) state.get("weights");
                FACTORS.forEach(f -> w.put(f, ((Number) saved.get(f)).doubleValue()));
                evaluatedSamples = ((Number) state.getOrDefault("evaluatedSamples", 0)).intValue();
                correctPredictions = ((Number) state.getOrDefault("correctPredictions", 0)).intValue();
                if (w.size() == FACTORS.size()) {
                    return w;
                }
            }
        } catch (Exception e) {
            log.warn("加载模型状态失败，使用默认权重: {}", e.getMessage());
        }
        w.clear();
        w.put("fund", 0.40);
        w.put("trend", 0.25);
        w.put("volume", 0.15);
        w.put("market", 0.20);
        return w;
    }

    private void loadStats() {
        // stats 已在 loadOrDefault 中一并加载
    }

    private synchronized void saveState() {
        try {
            Files.createDirectories(DATA_DIR);
            Map<String, Object> state = new LinkedHashMap<>();
            state.put("weights", weights);
            state.put("evaluatedSamples", evaluatedSamples);
            state.put("correctPredictions", correctPredictions);
            Files.writeString(MODEL_STATE, mapper.writeValueAsString(state), StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.error("保存模型状态失败: {}", e.getMessage());
        }
    }

    /**
     * 读取昨日评分样本（供次日学习用），返回行数组：[date, code, name, fund, trend, volume, market, total]
     */
    public synchronized List<String[]> readYesterdaySamples(String yesterdayDate) {
        List<String[]> rows = new ArrayList<>();
        try {
            List<LearnSample> list = learnSampleMapper.selectList(new LambdaQueryWrapper<LearnSample>()
                    .eq(LearnSample::getSnapDate, LocalDate.parse(yesterdayDate))
                    .orderByDesc(LearnSample::getTotalScore));
            for (LearnSample s : list) {
                rows.add(new String[]{
                        yesterdayDate, s.getCode(), s.getName(),
                        s.getFundScore().toPlainString(), s.getTrendScore().toPlainString(),
                        s.getVolumeScore().toPlainString(), s.getMarketScore().toPlainString(),
                        s.getTotalScore().toPlainString()});
            }
        } catch (Exception e) {
            log.error("读取评分样本失败: {}", e.getMessage());
        }
        return rows;
    }
}
