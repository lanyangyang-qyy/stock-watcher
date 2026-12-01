package com.stock.watcher.model;

/**
 * 筛选器结果个股
 */
public class ScreenerStock {

    private String code;        // 6位代码
    private String tencentCode; // 腾讯格式 sz000859
    private String name;
    private double price;       // 最新价
    private double changePct;   // 涨跌幅 %
    private double turnoverRate;// 换手率 %
    private double volumeRatio; // 量比
    private double mainNetFlow; // 主力净流入（元）
    private double amount;      // 成交额（元）

    // ===== 二阶段技术信号确认（KDJ + 均线）=====
    private double kdjK;
    private double kdjD;
    private boolean kdjGolden;      // KDJ当日金叉（K上穿D）
    private boolean kdjBullish;     // KDJ多头（K>D）
    private boolean aboveMa5;       // 收盘站上5日线
    private boolean aboveMa20;      // 收盘站上20日线
    private boolean maShortBull;    // MA5≥MA10 短期多头
    private boolean confirmed;      // 二次确认通过（KDJ多头 且 站上MA5）
    private String signalSummary;   // 信号摘要

    // ===== 板块共振（第三阶段）=====
    private String sectorName;      // 所属行业板块
    private double sectorPct;       // 板块当日涨跌幅 %
    private double sectorMainFlow;  // 板块当日主力净流入（元）
    private boolean sectorOk;       // 板块共振通过（板块上涨或板块主力净流入为正）

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getTencentCode() { return tencentCode; }
    public void setTencentCode(String tencentCode) { this.tencentCode = tencentCode; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }
    public double getChangePct() { return changePct; }
    public void setChangePct(double changePct) { this.changePct = changePct; }
    public double getTurnoverRate() { return turnoverRate; }
    public void setTurnoverRate(double turnoverRate) { this.turnoverRate = turnoverRate; }
    public double getVolumeRatio() { return volumeRatio; }
    public void setVolumeRatio(double volumeRatio) { this.volumeRatio = volumeRatio; }
    public double getMainNetFlow() { return mainNetFlow; }
    public void setMainNetFlow(double mainNetFlow) { this.mainNetFlow = mainNetFlow; }
    public double getAmount() { return amount; }
    public void setAmount(double amount) { this.amount = amount; }
    public double getKdjK() { return kdjK; }
    public void setKdjK(double kdjK) { this.kdjK = kdjK; }
    public double getKdjD() { return kdjD; }
    public void setKdjD(double kdjD) { this.kdjD = kdjD; }
    public boolean isKdjGolden() { return kdjGolden; }
    public void setKdjGolden(boolean kdjGolden) { this.kdjGolden = kdjGolden; }
    public boolean isKdjBullish() { return kdjBullish; }
    public void setKdjBullish(boolean kdjBullish) { this.kdjBullish = kdjBullish; }
    public boolean isAboveMa5() { return aboveMa5; }
    public void setAboveMa5(boolean aboveMa5) { this.aboveMa5 = aboveMa5; }
    public boolean isAboveMa20() { return aboveMa20; }
    public void setAboveMa20(boolean aboveMa20) { this.aboveMa20 = aboveMa20; }
    public boolean isMaShortBull() { return maShortBull; }
    public void setMaShortBull(boolean maShortBull) { this.maShortBull = maShortBull; }
    public boolean isConfirmed() { return confirmed; }
    public void setConfirmed(boolean confirmed) { this.confirmed = confirmed; }
    public String getSignalSummary() { return signalSummary; }
    public void setSignalSummary(String signalSummary) { this.signalSummary = signalSummary; }
    public String getSectorName() { return sectorName; }
    public void setSectorName(String sectorName) { this.sectorName = sectorName; }
    public double getSectorPct() { return sectorPct; }
    public void setSectorPct(double sectorPct) { this.sectorPct = sectorPct; }
    public double getSectorMainFlow() { return sectorMainFlow; }
    public void setSectorMainFlow(double sectorMainFlow) { this.sectorMainFlow = sectorMainFlow; }
    public boolean isSectorOk() { return sectorOk; }
    public void setSectorOk(boolean sectorOk) { this.sectorOk = sectorOk; }

    @Override
    public String toString() {
        return String.format("%s(%s) %.2f %+.2f%% 换手%.1f%% 量比%.2f 主力净流入%.0f万",
                name, code, price, changePct, turnoverRate, volumeRatio, mainNetFlow / 10000);
    }
}
