package com.fundops.monitor;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * 调用 RabbitMQ Management HTTP API 获取队列级运行数据（Ready/Unacked/Consumers/Rates）。
 * 凭据仅从 application-dev.yaml 读取，不下发给浏览器。
 */
@Service
@EnableConfigurationProperties(FundopsMonitorProperties.class)
public class RabbitMgmtClient {

    private static final Logger log = LoggerFactory.getLogger(RabbitMgmtClient.class);

    private final RestClient client;

    public RabbitMgmtClient(FundopsMonitorProperties props) {
        FundopsMonitorProperties.RabbitMgmt r = props.getRabbitmqMgmt();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(r.getTimeoutSec()));
        factory.setReadTimeout(Duration.ofSeconds(r.getTimeoutSec()));
        RestClient.Builder b = RestClient.builder()
                .baseUrl(r.getUrl())
                .requestFactory(factory);
        if (r.getUsername() != null && !r.getUsername().isBlank()) {
            String creds = r.getUsername() + ":" + (r.getPassword() == null ? "" : r.getPassword());
            String basic = "Basic " + Base64.getEncoder().encodeToString(creds.getBytes(StandardCharsets.UTF_8));
            b.defaultHeader("Authorization", basic);
        }
        this.client = b.build();
    }

    /**
     * GET /api/queues/{vhost} 返回全部队列。
     * 注意：RestClient 的 path builder 会二次编码 %2f → %252f，因此这里使用
     * 完整字面 URI 字符串绕过 builder，确保 `/` 路径段正确传递给 RabbitMQ。
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> listQueues() {
        try {
            var resp = client.get()
                    .uri(URI.create("/api/queues/%2f"))
                    .retrieve()
                    .body(List.class);
            if (resp == null) return List.of();
            return resp;
        } catch (Exception ex) {
            log.warn("RabbitMQ Management queues fetch failed: {}", ex.getMessage());
            return List.of();
        }
    }

    /** 封装成前端友好的最小字段（剥离 Management 内部冗余） */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> queueSummary() {
        return listQueues().stream().map((Map<String, Object> q) -> {
            Map<String, Object> out = new HashMap<>();
            out.put("name", q.getOrDefault("name", ""));
            out.put("vhost", q.getOrDefault("vhost", "/"));
            out.put("state", q.getOrDefault("state", ""));
            out.put("durable", q.getOrDefault("durable", false));
            out.put("consumers", q.getOrDefault("consumers", 0));
            out.put("messages_ready", q.getOrDefault("messages_ready", 0));
            out.put("messages_unacknowledged", q.getOrDefault("messages_unacknowledged", 0));
            out.put("messages", q.getOrDefault("messages", 0));
            out.put("memory_bytes", q.getOrDefault("memory", 0));
            Object stats = q.get("message_stats");
            if (stats instanceof Map<?, ?> m) {
                Map<String, Object> msg = new HashMap<>();
                // 强转安全：Management API message_stats 的值都是 Number
                @SuppressWarnings("unchecked")
                Map<String, Object> typed = (Map<String, Object>) m;
                msg.put("ack", typed.getOrDefault("ack", 0));
                msg.put("deliver", typed.getOrDefault("deliver", 0));
                msg.put("publish", typed.getOrDefault("publish", 0));
                out.put("message_stats", msg);
            }
            return out;
        }).toList();
    }
}
