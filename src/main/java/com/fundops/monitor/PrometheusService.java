package com.fundops.monitor;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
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
 * 受控 Prometheus 查询客户端。
 * 所有 PromQL 都在服务端预定义（白名单），前端只能选择已注册的查询名称和时间窗口，
 * 严禁前端提交任意 PromQL 或其他管理类请求。
 */
@Service
@EnableConfigurationProperties(FundopsMonitorProperties.class)
public class PrometheusService {

    private static final Logger log = LoggerFactory.getLogger(PrometheusService.class);

    private final RestClient client;
    private final FundopsMonitorProperties props;

    public PrometheusService(FundopsMonitorProperties props) {
        this.props = props;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(3));
        factory.setReadTimeout(Duration.ofSeconds(props.getPrometheusTimeoutSec()));
        this.client = RestClient.builder()
                .baseUrl(props.getPrometheusUrl())
                .requestFactory(factory)
                .build();
    }

    /**
     * 规范化 range：只允许 15m/1h/6h 三个预设窗口，防止过重查询。
     * 非法值（null、空串、未知字符串）一律回退到 15m 并记录 warn 日志。
     */
    public RangeSpec resolveRange(String raw) {
        Duration dur;
        String step;
        boolean ok;
        switch (raw == null ? "" : raw) {
            case "15m":
            case "":
                dur = Duration.ofMinutes(15);
                step = "15s";
                ok = true;
                break;
            case "1h":
                dur = Duration.ofHours(1);
                step = "30s";
                ok = true;
                break;
            case "6h":
                dur = Duration.ofHours(6);
                step = "2m";
                ok = true;
                break;
            default:
                dur = Duration.ofMinutes(15);
                step = "15s";
                ok = false;
        }
        if (!ok) {
            log.warn("非法 range 参数 '{}' 被拒绝，回退到 15m。合法值：15m, 1h, 6h", raw);
        }
        long end = Instant.now().getEpochSecond();
        long start = end - dur.getSeconds();
        return new RangeSpec(start, end, step, dur.toMinutes());
    }

    /**
     * 查询 Prometheus range endpoint，返回 Prometheus 原始 JSON data 字段。
     * 为避免 RestClient uriBuilder 对 PromQL 中特殊字符（花括号、引号、反斜杠）的
     * 二次编码与转义差异，这里直接拼接完整查询字符串并做一次 URLEncoder 编码。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> queryRange(String promql, RangeSpec range) {
        try {
            String url = "/api/v1/query_range"
                    + "?query=" + URLEncoder.encode(promql, StandardCharsets.UTF_8)
                    + "&start=" + range.start()
                    + "&end=" + range.end()
                    + "&step=" + range.step();
            var resp = client.get()
                    .uri(URI.create(url))
                    .retrieve()
                    .body(Map.class);
            if (resp == null || !"success".equals(resp.get("status"))) {
                log.warn("Prometheus query rejected: url={} resp={}", url, resp);
                return new HashMap<>();
            }
            Object data = resp.get("data");
            return (data instanceof Map) ? (Map<String, Object>) data : new HashMap<>();
        } catch (Exception ex) {
            log.warn("Prometheus query failed: {}", ex.getMessage());
            return new HashMap<>();
        }
    }

    /** HTTP PromQL 白名单 */
    public List<SeriesSpec> httpQueries(RangeSpec r) {
        String app = "{application=\"fundops-lite\"}";
        String appErr = "{application=\"fundops-lite\",outcome=~\"CLIENT_ERROR|SERVER_ERROR\"}";
        return List.of(
                new SeriesSpec("requests_per_sec",
                        "rate(http_server_requests_seconds_count" + app + "[" + r.step() + "])",
                        "每秒请求数"),
                new SeriesSpec("error_rate_per_sec",
                        "sum(rate(http_server_requests_seconds_count" + appErr + "[" + r.step() + "]))",
                        "每秒错误请求数（4xx+5xx）"),
                new SeriesSpec("error_ratio",
                        "sum(rate(http_server_requests_seconds_count" + appErr + "[" + r.step() + "])) / sum(rate(http_server_requests_seconds_count" + app + "[" + r.step() + "]))",
                        "错误率（0~1）"),
                new SeriesSpec("avg_latency_sec",
                        "sum(increase(http_server_requests_seconds_sum" + app + "[" + r.step() + "])) / sum(increase(http_server_requests_seconds_count" + app + "[" + r.step() + "]))",
                        "平均响应时间（秒）"),
                new SeriesSpec("p95_latency_sec",
                        "histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket" + app + "[" + r.step() + "])))",
                        "P95 响应时间（秒）"),
                new SeriesSpec("p99_latency_sec",
                        "histogram_quantile(0.99, sum by (le) (rate(http_server_requests_seconds_bucket" + app + "[" + r.step() + "])))",
                        "P99 响应时间（秒）")
        );
    }

    /** JVM PromQL 白名单 */
    public List<SeriesSpec> jvmQueries(RangeSpec r) {
        String appLabel = "application=\"fundops-lite\"";
        String heapLabels = "{" + appLabel + ",area=\"heap\"}";
        return List.of(
                new SeriesSpec("heap_used_bytes",
                        "sum by (area) (jvm_memory_used_bytes" + heapLabels + ")",
                        "Heap 已使用（字节）"),
                new SeriesSpec("heap_max_bytes",
                        "sum by (area) (jvm_memory_max_bytes" + heapLabels + ")",
                        "Heap 最大（字节）"),
                new SeriesSpec("heap_committed_bytes",
                        "sum by (area) (jvm_memory_committed_bytes" + heapLabels + ")",
                        "Heap 已承诺（字节）"),
                new SeriesSpec("threads_live",
                        "jvm_threads_live_threads{" + appLabel + "}",
                        "活跃线程数"),
                new SeriesSpec("threads_daemon",
                        "jvm_threads_daemon_threads{" + appLabel + "}",
                        "守护线程数"),
                new SeriesSpec("gc_count_per_sec",
                        "rate(jvm_gc_pause_seconds_count{" + appLabel + "}[" + r.step() + "])",
                        "GC 暂停每秒次数"),
                new SeriesSpec("gc_pause_sec",
                        "rate(jvm_gc_pause_seconds_sum{" + appLabel + "}[" + r.step() + "])",
                        "GC 暂停每秒累计时长（秒）"),
                new SeriesSpec("process_cpu_usage",
                        "process_cpu_usage{" + appLabel + "}",
                        "进程 CPU 使用率（占单核比例）"),
                new SeriesSpec("system_cpu_usage",
                        "system_cpu_usage{" + appLabel + "}",
                        "宿主机 CPU 使用率"),
                new SeriesSpec("uptime_sec",
                        "process_uptime_seconds{" + appLabel + "}",
                        "进程运行时长（秒）")
        );
    }

    /** Redis PromQL 白名单 */
    public List<SeriesSpec> redisQueries(RangeSpec r) {
        String app = "{application=\"fundops-lite\"}";
        return List.of(
                new SeriesSpec("commands_per_sec",
                        "sum by (db_operation) (rate(lettuce_seconds_count" + app + "[" + r.step() + "]))",
                        "Redis 命令每秒次数"),
                new SeriesSpec("cache_hit_rate",
                        "rate(fundops_cache_hit_total" + app + "[" + r.step() + "])",
                        "每秒缓存命中数（业务埋点）"),
                new SeriesSpec("cache_miss_rate",
                        "rate(fundops_cache_miss_total" + app + "[" + r.step() + "])",
                        "每秒缓存未命中数（业务埋点）"),
                new SeriesSpec("cache_hit_ratio",
                        "rate(fundops_cache_hit_total" + app + "[" + r.step() + "]) / (rate(fundops_cache_hit_total" + app + "[" + r.step() + "]) + rate(fundops_cache_miss_total" + app + "[" + r.step() + "]))",
                        "缓存命中率（0~1）")
        );
    }

    public FundopsMonitorProperties getProps() {
        return props;
    }

    /** 返回 Prometheus 原始 data.result 结构 */
    @SuppressWarnings("unchecked")
    public Map<String, Object> rawResult(Map<String, Object> data) {
        Map<String, Object> out = new LinkedHashMap<>();
        if (data == null) return out;
        Object result = data.get("result");
        if (result instanceof List) {
            out.put("result", result);
            out.put("resultType", data.getOrDefault("resultType", "matrix"));
        }
        return out;
    }

    /**
     * GET /api/v1/rules — 返回已加载的 alerting rules。
     * 调用失败 / 超时 / 响应格式异常时抛 {@link PrometheusUnavailableException}，
     * 由 Controller 层统一转 502，绝不伪装成空列表。
     */
    @SuppressWarnings("unchecked")
    public List<Map<String, Object>> fetchAlertRules() {
        List<Map<String, Object>> out = new ArrayList<>();
        Map<String, Object> resp;
        try {
            resp = client.get()
                    .uri("/api/v1/rules")
                    .retrieve()
                    .body(Map.class);
        } catch (Exception ex) {
            log.warn("Prometheus /api/v1/rules fetch failed: {}", ex.getMessage());
            throw new PrometheusUnavailableException("Prometheus 不可用或超时: " + ex.getMessage());
        }
        if (resp == null || !"success".equals(resp.get("status"))) {
            log.warn("Prometheus /api/v1/rules rejected: {}", resp);
            throw new PrometheusUnavailableException("Prometheus 响应格式异常");
        }
        Object data = resp.get("data");
        if (!(data instanceof Map<?, ?> dataMap)) return out;
        Object groups = dataMap.get("groups");
        if (!(groups instanceof List<?> groupList)) return out;

        for (Object g : groupList) {
            if (!(g instanceof Map<?, ?> group)) continue;
            Object rules = group.get("rules");
            if (!(rules instanceof List<?> ruleList)) continue;
            for (Object r : ruleList) {
                if (!(r instanceof Map<?, ?> rule)) continue;
                Object type = rule.get("type");
                if (!"alerting".equals(type)) continue; // 只保留告警规则
                out.add(normalizeRule((Map<String, Object>) rule));
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> normalizeRule(Map<String, Object> raw) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("name", raw.getOrDefault("name", ""));
        out.put("state", raw.getOrDefault("health", "")); // ok / err
        Map<String, Object> labels = raw.get("labels") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        out.put("severity", labels.getOrDefault("severity", ""));
        out.put("component", labels.getOrDefault("component", ""));
        out.put("expr", raw.getOrDefault("query", ""));
        out.put("for", raw.getOrDefault("duration", ""));
        Map<String, Object> annotations = raw.get("annotations") instanceof Map<?, ?> m ? (Map<String, Object>) m : Map.of();
        out.put("summary", annotations.getOrDefault("summary", ""));
        out.put("description", annotations.getOrDefault("description", ""));
        return out;
    }

    /** Prometheus 不可用时抛出，Controller 层捕获并返回 502 */
    public static class PrometheusUnavailableException extends RuntimeException {
        public PrometheusUnavailableException(String msg) { super(msg); }
    }

    public record RangeSpec(long start, long end, String step, long rangeMinutes) {
    }

    public record SeriesSpec(String name, String promql, String hint) {
    }
}
