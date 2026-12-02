package com.stock.watcher.model;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 自学习评分样本（表 learn_sample）
 */
@TableName("learn_sample")
public class LearnSample {

    @TableId(type = IdType.AUTO)
    private Long id;
    private LocalDate snapDate;
    private String code;
    private String name;
    private BigDecimal fundScore;
    private BigDecimal trendScore;
    private BigDecimal volumeScore;
    private BigDecimal marketScore;
    private BigDecimal totalScore;
    private BigDecimal actualChange;  // 次日实际涨跌幅%
    private Boolean hit;              // 预测是否命中

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public LocalDate getSnapDate() { return snapDate; }
    public void setSnapDate(LocalDate snapDate) { this.snapDate = snapDate; }
    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public BigDecimal getFundScore() { return fundScore; }
    public void setFundScore(BigDecimal fundScore) { this.fundScore = fundScore; }
    public BigDecimal getTrendScore() { return trendScore; }
    public void setTrendScore(BigDecimal trendScore) { this.trendScore = trendScore; }
    public BigDecimal getVolumeScore() { return volumeScore; }
    public void setVolumeScore(BigDecimal volumeScore) { this.volumeScore = volumeScore; }
    public BigDecimal getMarketScore() { return marketScore; }
    public void setMarketScore(BigDecimal marketScore) { this.marketScore = marketScore; }
    public BigDecimal getTotalScore() { return totalScore; }
    public void setTotalScore(BigDecimal totalScore) { this.totalScore = totalScore; }
    public BigDecimal getActualChange() { return actualChange; }
    public void setActualChange(BigDecimal actualChange) { this.actualChange = actualChange; }
    public Boolean getHit() { return hit; }
    public void setHit(Boolean hit) { this.hit = hit; }
}
