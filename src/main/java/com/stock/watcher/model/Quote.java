package com.stock.watcher.model;

/**
 * 指数行情快照
 */
public class Quote {

    private String code;
    private String tencentCode; // 腾讯格式代码（sh/sz前缀），供K线/走势接口使用
    private String name;
    private double price;       // 最新价
    private double prevClose;   // 昨收
    private double changePct;   // 涨跌幅 %
    private double high;        // 最高
    private double low;         // 最低
    private double amount;      // 成交额（亿元）
    private String time;        // 行情时间

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getTencentCode() { return tencentCode; }
    public void setTencentCode(String tencentCode) { this.tencentCode = tencentCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }
    public double getPrevClose() { return prevClose; }
    public void setPrevClose(double prevClose) { this.prevClose = prevClose; }
    public double getChangePct() { return changePct; }
    public void setChangePct(double changePct) { this.changePct = changePct; }
    public double getHigh() { return high; }
    public void setHigh(double high) { this.high = high; }
    public double getLow() { return low; }
    public void setLow(double low) { this.low = low; }
    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }
    public String getTime() { return time; }
    public void setTime(String time) { this.time = time; }

    @Override
    public String toString() {
        return String.format("%s(%s) %.2f  %+.2f%%  高%.2f 低%.2f  成交%.0f亿 [%s]",
                name, code, price, changePct, high, low, amount, time);
    }
}
