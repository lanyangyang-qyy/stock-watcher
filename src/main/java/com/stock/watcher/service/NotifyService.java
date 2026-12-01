package com.stock.watcher.service;

import com.stock.watcher.config.WatchProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.HashMap;
import java.util.Map;

/**
 * 快报推送：默认控制台输出；可同时配置企业微信与飞书群机器人 webhook
 *
 * 飞书自定义机器人：POST {"msg_type":"text","content":{"text":"..."}}
 * 文档：https://open.feishu.cn/document/client-docs/bot-v3/add-custom-bot
 */
@Service
public class NotifyService {

    private static final Logger log = LoggerFactory.getLogger(NotifyService.class);

    private final WatchProperties props;
    private final RestTemplate restTemplate = new RestTemplate();

    public NotifyService(WatchProperties props) {
        this.props = props;
    }

    /**
     * 发送盯盘快报。alert=true 表示含预警信息，同样推送 webhook。
     */
    public void send(String content, boolean alert) {
        String tag = alert ? "⚠️ 预警" : "📊 快报";
        log.info("\n========== {} ==========\n{}\n==============================", tag, content);
        sendToWecom(content);
        sendToFeishu(content, alert);
    }

    /** 企业微信群机器人（markdown 格式） */
    private void sendToWecom(String content) {
        String webhook = props.getWebhook();
        if (webhook == null || !webhook.startsWith("http")) {
            return;
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            String payload = String.format("{\"msgtype\":\"markdown\",\"markdown\":{\"content\":\"%s\"}}",
                    escapeJson(content));
            restTemplate.postForObject(webhook, new HttpEntity<>(payload, headers), String.class);
        } catch (Exception e) {
            log.error("企业微信推送失败: {}", e.getMessage());
        }
    }

    /**
     * 飞书群机器人 hook。
     * alert=true 时用 post（富文本，红色卡片头不明显但可加标签），普通快报用 text；
     * 为简化统一用 text + 【预警】前缀，飞书侧按需升级为交互卡片。
     */
    private void sendToFeishu(String content, boolean alert) {
        String webhook = props.getFeishuWebhook();
        if (webhook == null || !webhook.startsWith("http")) {
            return;
        }
        try {
            Map<String, Object> body = new HashMap<>();
            body.put("msg_type", "text");
            Map<String, Object> inner = new HashMap<>();
            String text = (alert ? "【⚠️ 盯盘预警】\n" : "【📊 盯盘快报】\n") + content;
            inner.put("text", text);
            body.put("content", inner);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            restTemplate.postForObject(webhook, new HttpEntity<>(body, headers), String.class);
        } catch (Exception e) {
            log.error("飞书推送失败: {}", e.getMessage());
        }
    }

    private String escapeJson(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
