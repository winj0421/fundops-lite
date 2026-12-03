package com.fundops.common.trace;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import jakarta.servlet.FilterChain;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

// TraceId 过滤器单元测试
class TraceIdFilterTest {

    private final TraceIdFilter filter = new TraceIdFilter();

    @AfterEach
    void cleanMdc() {
        MDC.clear();
    }

    @Test
    @DisplayName("未传 TraceId 时自动生成，并写入响应头")
    void generatesTraceIdWhenAbsent() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/funds");
        MockHttpServletResponse response = new MockHttpServletResponse();

        final String[] captured = new String[1];
        FilterChain chain = (req, res) -> captured[0] = MDC.get(TraceIdFilter.TRACE_ID);

        filter.doFilter(request, response, chain);

        String header = response.getHeader(TraceIdFilter.TRACE_ID_HEADER);
        assertNotNull(header);
        assertEquals(16, header.length());
        // 请求处理期间 MDC 中有 TraceId，且与响应头一致
        assertEquals(header, captured[0]);
    }

    @Test
    @DisplayName("调用方传入 TraceId 时原样透传")
    void reusesIncomingTraceId() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/funds");
        request.addHeader(TraceIdFilter.TRACE_ID_HEADER, "upstream-trace-001");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertEquals("upstream-trace-001", response.getHeader(TraceIdFilter.TRACE_ID_HEADER));
    }

    @Test
    @DisplayName("请求结束后清理 MDC，避免线程复用时串号")
    void clearsMdcAfterRequest() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/funds");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> {
        });

        assertNull(MDC.get(TraceIdFilter.TRACE_ID));
    }

    @Test
    @DisplayName("异常抛出时 MDC 依然被清理")
    void clearsMdcOnException() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/funds");
        MockHttpServletResponse response = new MockHttpServletResponse();

        RuntimeException boom = new RuntimeException("boom");
        RuntimeException thrown = null;
        try {
            filter.doFilter(request, response, (req, res) -> {
                throw boom;
            });
        } catch (Exception e) {
            thrown = (RuntimeException) e;
        }

        assertSame(boom, thrown);
        assertNull(MDC.get(TraceIdFilter.TRACE_ID));
    }
}
