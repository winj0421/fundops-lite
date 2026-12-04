package com.fundops.monitor;

import com.fundops.common.Result;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * ADMIN 专属监控查询接口。
 * 所有监控数据从服务端受控获取（Prometheus PromQL 白名单 + RabbitMQ Management Basic Auth），
 * 不向浏览器暴露 Prometheus / RabbitMQ 任何凭据或管理能力。
 */
@RestController
@RequestMapping("/api/admin/monitor")
public class AdminMonitorController {

    private final PrometheusService prom;
    private final RabbitMgmtClient rabbit;
    private final AlertmanagerService alertmanager;

    public AdminMonitorController(PrometheusService prom,
                                  RabbitMgmtClient rabbit,
                                  AlertmanagerService alertmanager) {
        this.prom = prom;
        this.rabbit = rabbit;
        this.alertmanager = alertmanager;
    }

    /**
     * 返回当前能力边界（前端据此决定哪些图表显示空态、哪些显示真实曲线）。
     */
    @GetMapping("/policy")
    public Result<Map<String, Object>> policy() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("rangeOptions", List.of("15m", "1h", "6h"));
        out.put("prometheusUrl", prom.getProps().getPrometheusUrl());
        out.put("httpHistogramEnabled", true);
        out.put("redis", Map.of(
                "infoMetricsAvailable", false,
                "lettuceAvailable", true,
                "businessCacheHitMissAvailable", true
        ));
        out.put("rabbitmq", Map.of(
                "amqpCountersAvailable", true,
                "queueReadyUnackAvailable", true
        ));
        out.put("generatedAt", Instant.now().toString());
        return Result.success(out);
    }

    /** HTTP 性能时间序列 */
    @GetMapping("/http")
    public Result<Map<String, Object>> http(@RequestParam(defaultValue = "15m") String range) {
        var rs = prom.resolveRange(range);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("range", rs.rangeMinutes() + "m");
        out.put("generatedAt", Instant.now().toString());
        for (var spec : prom.httpQueries(rs)) {
            out.put(spec.name(), prom.rawResult(prom.queryRange(spec.promql(), rs)));
        }
        return Result.success(out);
    }

    /** JVM 性能时间序列 */
    @GetMapping("/jvm")
    public Result<Map<String, Object>> jvm(@RequestParam(defaultValue = "15m") String range) {
        var rs = prom.resolveRange(range);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("range", rs.rangeMinutes() + "m");
        out.put("generatedAt", Instant.now().toString());
        for (var spec : prom.jvmQueries(rs)) {
            out.put(spec.name(), prom.rawResult(prom.queryRange(spec.promql(), rs)));
        }
        return Result.success(out);
    }

    /** Redis 监控时间序列 */
    @GetMapping("/redis")
    public Result<Map<String, Object>> redis(@RequestParam(defaultValue = "15m") String range) {
        var rs = prom.resolveRange(range);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("range", rs.rangeMinutes() + "m");
        out.put("generatedAt", Instant.now().toString());
        for (var spec : prom.redisQueries(rs)) {
            out.put(spec.name(), prom.rawResult(prom.queryRange(spec.promql(), rs)));
        }
        return Result.success(out);
    }

    /**
     * RabbitMQ 队列级瞬时数据（Management API）+ Spring Boot AMQP 聚合计数器快照。
     * 队列级暂不提供时间序列：Management 本身不带历史，时间序列应由 AMQP 计数器走 Prometheus。
     */
    @GetMapping("/rabbitmq")
    public Result<Map<String, Object>> rabbitmq() {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("generatedAt", Instant.now().toString());
        out.put("queues", rabbit.queueSummary());
        String app = "{application=\"fundops-lite\"}";
        String instantPromql = "rabbitmq_connections" + app;
        out.put("amqp_connections", prom.rawResult(prom.queryRange(instantPromql,
                prom.resolveRange("15m"))));
        return Result.success(out);
    }

    /**
     * 当前告警列表 —— 数据源 Alertmanager /api/v2/alerts。
     * 空列表返回 success + data=[], 绝不伪造。
     * Alertmanager 不可用时返回 HTTP 502 + 清晰错误信息。
     */
    @GetMapping("/alerts")
    public ResponseEntity<Result<List<Map<String, Object>>>> alerts() {
        try {
            List<Map<String, Object>> list = alertmanager.fetchAlerts();
            return ResponseEntity.ok(Result.success(list));
        } catch (AlertmanagerService.AlertManagerUnavailableException ex) {
            return ResponseEntity
                    .status(HttpStatus.BAD_GATEWAY)
                    .body(Result.error(502, ex.getMessage()));
        }
    }

    /**
     * 告警规则列表 —— 数据源 Prometheus /api/v1/rules。
     * 只返回已加载的 alerting rules。
     * Prometheus 不可用时返回 HTTP 502 + 清晰错误信息。
     */
    @GetMapping("/alerts/rules")
    public ResponseEntity<Result<List<Map<String, Object>>>> alertRules() {
        try {
            List<Map<String, Object>> rules = prom.fetchAlertRules();
            return ResponseEntity.ok(Result.success(rules));
        } catch (PrometheusService.PrometheusUnavailableException ex) {
            return ResponseEntity
                    .status(HttpStatus.BAD_GATEWAY)
                    .body(Result.error(502, ex.getMessage()));
        }
    }
}
