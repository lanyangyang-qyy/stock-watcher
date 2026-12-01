package com.stock.watcher.model;

import java.util.Map;

/**
 * 个股量化评分结果
 */
public class StockScore {

    private String code;
    private String name;
    private double price;
    private double changePct;
    /** 各因子得分 0~100：fund(资金) trend(走势) volume(量能) market(大盘) */
    private Map<String, Double> factors;
    /** 加权总分 0~100 */
    private double total;
    /** 评级：A(强) B(中) C(弱) D(回避) */
    private String grade;
    /** 一句话建议 */
    private String suggestion;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }
    public double getChangePct() { return changePct; }
    public void setChangePct(double changePct) { this.changePct = changePct; }
    public Map<String, Double> getFactors() { return factors; }
    public void setFactors(Map<String, Double> factors) { this.factors = factors; }
    public double getTotal() { return total; }
    public void setTotal(double total) { this.total = total; }
    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }
    public String getSuggestion() { return suggestion; }
    public void setSuggestion(String suggestion) { this.suggestion = suggestion; }
}
