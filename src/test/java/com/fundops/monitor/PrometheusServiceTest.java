package com.fundops.monitor;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * PrometheusService 纯逻辑单元测试。
 * 不涉及 HTTP 调用：resolveRange 和 rawResult 是无外部依赖的纯函数，
 * 可以独立验证白名单、非法值回退、空数据包装等核心行为。
 * 完整 HTTP 链路（含异常、超时、空数据）由 AdminMonitorControllerAuthTest 覆盖。
 */
class PrometheusServiceTest {

    private final FundopsMonitorProperties props = new FundopsMonitorProperties();
    private final PrometheusService service = new PrometheusService(props);

    // -----------------------------------------------------------------------
    // resolveRange 时间窗口白名单测试
    // -----------------------------------------------------------------------
    @Nested
    @DisplayName("resolveRange 时间窗口白名单")
    class ResolveRange {

        @Test
        @DisplayName("15m → step=15s, rangeMinutes=15")
        void fifteenMinute() {
            var spec = service.resolveRange("15m");
            assertEquals("15s", spec.step());
            assertEquals(15, spec.rangeMinutes());
            assertTrue(spec.end() - spec.start() >= 899);
        }

        @Test
        @DisplayName("1h → step=30s, rangeMinutes=60")
        void oneHour() {
            var spec = service.resolveRange("1h");
            assertEquals("30s", spec.step());
            assertEquals(60, spec.rangeMinutes());
        }

        @Test
        @DisplayName("6h → step=2m, rangeMinutes=360")
        void sixHours() {
            var spec = service.resolveRange("6h");
            assertEquals("2m", spec.step());
            assertEquals(360, spec.rangeMinutes());
        }

        @Test
        @DisplayName("null 回退到 15m（并打 warn 日志）")
        void nullFallsBack() {
            var spec = service.resolveRange(null);
            assertEquals("15s", spec.step());
            assertEquals(15, spec.rangeMinutes());
        }

        @Test
        @DisplayName("空串回退到 15m")
        void emptyFallsBack() {
            var spec = service.resolveRange("");
            assertEquals("15s", spec.step());
        }

        @Test
        @DisplayName("非法值 90d 回退到 15m 并打 warn")
        void illegalFallsBack() {
            var spec = service.resolveRange("90d");
            assertEquals("15s", spec.step());
        }

        @Test
        @DisplayName("非法值 10s（太小）回退到 15m")
        void tooSmallFallsBack() {
            var spec = service.resolveRange("10s");
            assertEquals("15s", spec.step());
        }
    }

    // -----------------------------------------------------------------------
    // rawResult 包装测试
    // -----------------------------------------------------------------------
    @Nested
    @DisplayName("rawResult 对空数据的处理")
    class RawResult {

        @Test
        @DisplayName("正常 result 列表 → 透传并保留 resultType")
        void wrapsNormal() {
            Map<String, Object> input = Map.of(
                    "resultType", "matrix",
                    "result", List.of(Map.of("metric", Map.of(), "values", List.of(List.of(1000L, "1.23"))))
            );
            var wrapped = service.rawResult(input);
            assertNotNull(wrapped);
            assertEquals("matrix", wrapped.get("resultType"));
            assertEquals(1, ((List<?>) wrapped.get("result")).size());
        }

        @Test
        @DisplayName("空 result 列表 → 仍然返回非 null Map，让前端能判断 series.length=0")
        void emptyListStillWrapped() {
            Map<String, Object> input = Map.of("resultType", "matrix", "result", List.of());
            var wrapped = service.rawResult(input);
            assertNotNull(wrapped);
            assertEquals(List.of(), wrapped.get("result"));
        }

        @Test
        @DisplayName("data 结构缺失（空 Map 或 resultType 缺失）→ 返回空 Map，不抛 NPE")
        void missingDataReturnsEmpty() {
            assertTrue(service.rawResult(Map.of()).isEmpty());
            assertTrue(service.rawResult(null).isEmpty());
        }
    }

    // -----------------------------------------------------------------------
    // PromQL 白名单：验证关键查询格式不出现已知 bug
    // -----------------------------------------------------------------------
    @Nested
    @DisplayName("PromQL 白名单格式校验（静态）")
    class PromqlWhitelist {

        @Test
        @DisplayName("所有 HTTP / JVM / Redis 查询都包含花括号 app 标签 — 不出现 app+extra 双花括号")
        void noDoubleBrace() {
            for (var spec : service.httpQueries(service.resolveRange("15m"))) {
                assertNoDoubleBrace(spec.promql(), "HTTP " + spec.name());
            }
            for (var spec : service.jvmQueries(service.resolveRange("15m"))) {
                assertNoDoubleBrace(spec.promql(), "JVM " + spec.name());
            }
            for (var spec : service.redisQueries(service.resolveRange("15m"))) {
                assertNoDoubleBrace(spec.promql(), "Redis " + spec.name());
            }
        }

        @Test
        @DisplayName("histogram_quantile 查询必须使用 sum by(le) 聚合")
        void histogramQuantileUsesSumByLe() {
            for (var spec : service.httpQueries(service.resolveRange("15m"))) {
                if (spec.name().startsWith("p")) {
                    assertTrue(spec.promql().contains("sum by (le)"),
                            spec.name() + " 必须包含 sum by (le)，实际: " + spec.promql());
                }
            }
        }

        private void assertNoDoubleBrace(String promql, String label) {
            // 非法格式：metric{app}{extra} 两个标签块拼接，会导致 Prometheus 400
            if (promql.contains("}{")) {
                throw new AssertionError(label + " PromQL 出现非法双花括号 '}{': " + promql);
            }
        }
    }
}
