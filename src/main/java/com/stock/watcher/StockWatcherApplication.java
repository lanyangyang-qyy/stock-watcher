package com.stock.watcher;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * A股定时盯盘机器人
 * 启动后按 cron 自动拉取行情并推送快报。
 */
@SpringBootApplication
@EnableScheduling
@EnableConfigurationProperties
public class StockWatcherApplication {

    public static void main(String[] args) {
        SpringApplication.run(StockWatcherApplication.class, args);
    }
}
