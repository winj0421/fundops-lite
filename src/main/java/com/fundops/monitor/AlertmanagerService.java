package com.fundops.monitor;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * 受控 Alertmanager 查询客户端。
 * 只读 /api/v2/alerts 接口，对 Alertmanager 不可用、超时、
 * 响应格式异常分别记录 warn 并抛出 {@link AlertManagerUnavailableException}，
 * 由 Controller 层统一转 502 响应，绝不伪装成"无告警"。
 */
@Service
@EnableConfigurationProperties(FundopsMonitorProperties.class)
public class AlertmanagerService {

    private static final Logger log = LoggerFactory.getLogger(AlertmanagerService.class);

    private final RestClient client;

    public AlertmanagerService(FundopsMonitorProperties props) {
        int timeout = props.getAlertmanagerTimeoutSec();
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(timeout));
        factory.setReadTimeout(Duration.ofSeconds(timeout));
        this.client = RestClient.builder()
                .baseUrl(props.getAlertmanagerUrl())
                .requestFactory(factory)
                .build();
    }

    /**
     * GET /api/v2/alerts
     *
     * @return 规范化后的告警列表
     * @throws AlertManagerUnavailableException Alertmanager 不可用 / 超时 / 响应异常
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> fetchAlerts() {
        List<Object> raw;
        try {
            Object body = client.get()
                    .uri("/api/v2/alerts")
                    .retrieve()
                    .body(Object.class);
            if (!(body instanceof List)) {
                log.warn("Alertmanager /api/v2/alerts response is not a JSON array: {}", body);
                throw new AlertManagerUnavailableException("Alertmanager 响应格式异常");
            }
            raw = (List<Object>) body;
        } catch (AlertManagerUnavailableException e) {
            throw e;
        } catch (Exception ex) {
            log.warn("Alertmanager /api/v2/alerts fetch failed: {}", ex.getMessage());
            throw new AlertManagerUnavailableException("Alertmanager 不可用或超时: " + ex.getMessage());
        }

        List<Map<String, Object>> out = new ArrayList<>();
        for (Object item : raw) {
            if (!(item instanceof Map<?, ?> m)) continue;
            Map<String, Object> alert = (Map<String, Object>) m;
            out.add(normalizeAlert(alert));
        }
        return out;
    }

    /** 映射 Alertmanager alert → 前端友好的扁平结构 */
    private Map<String, Object> normalizeAlert(Map<String, Object> raw) {
        Map<String, Object> labels = mapOf(raw.get("labels"));
        Map<String, Object> annotations = mapOf(raw.get("annotations"));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("alertname", labels.getOrDefault("alertname", ""));
        out.put("severity", labels.getOrDefault("severity", ""));
        out.put("component", labels.getOrDefault("component", ""));
        out.put("status", mapOf(raw.get("status")).getOrDefault("state", "")); // Alertmanager 原始值: active / suppressed / unprocessed
        out.put("startsAt", raw.get("startsAt"));
        out.put("summary", annotations.getOrDefault("summary", ""));
        out.put("description", annotations.getOrDefault("description", ""));
        out.put("fingerprint", raw.get("fingerprint"));
        out.put("labels", labels);
        return out;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> mapOf(Object obj) {
        if (obj instanceof Map<?, ?> m) return (Map<String, Object>) m;
        return new LinkedHashMap<>();
    }

    /** Alertmanager 不可用时抛出，Controller 层捕获并返回 502 */
    public static class AlertManagerUnavailableException extends RuntimeException {
        public AlertManagerUnavailableException(String msg) { super(msg); }
    }
}
