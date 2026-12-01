package com.stock.watcher.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 盯盘配置项，见 application.yml
 */
@Component
@ConfigurationProperties(prefix = "watch")
public class WatchProperties {

    /** 监控的指数代码，腾讯格式：sh000001,sz399001,sz399006,sh000688 */
    private List<String> codes = new ArrayList<>();

    /** 沪指跌破该价位触发预警（0 = 关闭） */
    private double indexAlertPrice = 3600;

    /** 任一指数跌幅超过该百分比触发预警 */
    private double pctAlert = 3.0;

    /** 涨停家数超过该值提示情绪回暖 */
    private int limitUpAlert = 80;

    /** 跌停家数超过该值触发恐慌预警 */
    private int limitDownAlert = 30;

    /** 企业微信群机器人 webhook 地址，留空则不推送 */
    private String webhook = "";

    /** 飞书群自定义机器人 webhook 地址，留空则不推送 */
    private String feishuWebhook = "";

    /** 盘中盯盘 cron（默认交易时段每半小时：10:00~11:30、13:00~14:30） */
    private String cronIntraday = "0 0/30 10-11,13-14 * * MON-FRI";

    /** 收盘复盘 cron（默认 15:05） */
    private String cronClose = "0 5 15 * * MON-FRI";

    /** ===== Java选股器条件 ===== */
    /** 选股市场：sz=深证主板 / sh=上证主板 / all=全市场A股（主板+创业板+科创板） */
    private String screenerMarket = "sz";
    /** 东财接口最大翻页数（单页100条，深主板全量约15页） */
    private int screenerMaxPages = 20;
    /** 报告展示前N只（0=全量展示） */
    private int screenerTopN = 0;
    /** 板块共振：板块当日涨跌幅下限（%），板块主力净流入>0 亦可过 */
    private double screenerSectorPctMin = 0.0;
    /** 价格区间（元） */
    private double screenerMinPrice = 3.0;
    private double screenerMaxPrice = 30.0;
    /** 当日涨跌幅区间（%） */
    private double screenerPctMin = -3.0;
    private double screenerPctMax = 7.0;
    /** 当日主力净流入下限（元） */
    private double screenerMinMainFlow = 1_000_000;
    /** 换手率区间（%） */
    private double screenerMinTurnover = 1.0;
    private double screenerMaxTurnover = 15.0;
    /** 量比下限 */
    private double screenerMinVolumeRatio = 0.8;
    /** 选股 cron（默认 15:20） */
    private String cronScreener = "0 20 15 * * MON-FRI";

    public List<String> getCodes() { return codes; }
    public void setCodes(List<String> codes) { this.codes = codes; }
    public double getIndexAlertPrice() { return indexAlertPrice; }
    public void setIndexAlertPrice(double indexAlertPrice) { this.indexAlertPrice = indexAlertPrice; }
    public double getPctAlert() { return pctAlert; }
    public void setPctAlert(double pctAlert) { this.pctAlert = pctAlert; }
    public int getLimitUpAlert() { return limitUpAlert; }
    public void setLimitUpAlert(int limitUpAlert) { this.limitUpAlert = limitUpAlert; }
    public int getLimitDownAlert() { return limitDownAlert; }
    public void setLimitDownAlert(int limitDownAlert) { this.limitDownAlert = limitDownAlert; }
    public String getWebhook() { return webhook; }
    public void setWebhook(String webhook) { this.webhook = webhook; }
    public String getFeishuWebhook() { return feishuWebhook; }
    public void setFeishuWebhook(String feishuWebhook) { this.feishuWebhook = feishuWebhook; }
    public String getCronIntraday() { return cronIntraday; }
    public void setCronIntraday(String cronIntraday) { this.cronIntraday = cronIntraday; }
    public String getCronClose() { return cronClose; }
    public void setCronClose(String cronClose) { this.cronClose = cronClose; }

    public String getScreenerMarket() { return screenerMarket; }
    public void setScreenerMarket(String screenerMarket) { this.screenerMarket = screenerMarket; }
    public int getScreenerPages() { return screenerMaxPages; }
    public void setScreenerPages(int screenerPages) { this.screenerMaxPages = screenerPages; }
    public int getScreenerMaxPages() { return screenerMaxPages; }
    public void setScreenerMaxPages(int screenerMaxPages) { this.screenerMaxPages = screenerMaxPages; }
    public int getScreenerTopN() { return screenerTopN; }
    public void setScreenerTopN(int screenerTopN) { this.screenerTopN = screenerTopN; }
    public double getScreenerSectorPctMin() { return screenerSectorPctMin; }
    public void setScreenerSectorPctMin(double screenerSectorPctMin) { this.screenerSectorPctMin = screenerSectorPctMin; }
    public double getScreenerMinPrice() { return screenerMinPrice; }
    public void setScreenerMinPrice(double screenerMinPrice) { this.screenerMinPrice = screenerMinPrice; }
    public double getScreenerMaxPrice() { return screenerMaxPrice; }
    public void setScreenerMaxPrice(double screenerMaxPrice) { this.screenerMaxPrice = screenerMaxPrice; }
    public double getScreenerPctMin() { return screenerPctMin; }
    public void setScreenerPctMin(double screenerPctMin) { this.screenerPctMin = screenerPctMin; }
    public double getScreenerPctMax() { return screenerPctMax; }
    public void setScreenerPctMax(double screenerPctMax) { this.screenerPctMax = screenerPctMax; }
    public double getScreenerMinMainFlow() { return screenerMinMainFlow; }
    public void setScreenerMinMainFlow(double screenerMinMainFlow) { this.screenerMinMainFlow = screenerMinMainFlow; }
    public double getScreenerMinTurnover() { return screenerMinTurnover; }
    public void setScreenerMinTurnover(double screenerMinTurnover) { this.screenerMinTurnover = screenerMinTurnover; }
    public double getScreenerMaxTurnover() { return screenerMaxTurnover; }
    public void setScreenerMaxTurnover(double screenerMaxTurnover) { this.screenerMaxTurnover = screenerMaxTurnover; }
    public double getScreenerMinVolumeRatio() { return screenerMinVolumeRatio; }
    public void setScreenerMinVolumeRatio(double screenerMinVolumeRatio) { this.screenerMinVolumeRatio = screenerMinVolumeRatio; }
    public String getCronScreener() { return cronScreener; }
    public void setCronScreener(String cronScreener) { this.cronScreener = cronScreener; }
}
