package com.fundops.common.trace;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * TraceId 过滤器
 * 为每个请求生成唯一 TraceId，写入 MDC 供日志输出，并通过响应头 X-Trace-Id 返回给调用方
 * 优先级最高，保证 Spring Security 拦截（401/403）的日志也带 TraceId
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(TraceIdFilter.class);

    public static final String TRACE_ID = "traceId";
    public static final String TRACE_ID_HEADER = "X-Trace-Id";

    // 外部传入 TraceId 的合法格式：字母数字 + 连字符 + 下划线，最多 64 字符
    // 防止超长或特殊字符污染日志行
    public static final int MAX_TRACE_ID_LENGTH = 64;
    private static final Pattern TRACE_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{1,64}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        // 优先沿用调用方传入的 TraceId（便于跨系统串联），否则新生成
        String incoming = request.getHeader(TRACE_ID_HEADER);
        String traceId = resolveOrGenerate(incoming);

        MDC.put(TRACE_ID, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            // 线程池复用线程，必须清理，否则 TraceId 会串到其他请求
            MDC.remove(TRACE_ID);
        }
    }

    /**
     * 校验外部传入的 TraceId（HTTP header 或 RabbitMQ 消息头），
     * 不合法时生成新的，避免日志被注入换行/控制字符。
     * 供 Filter 和 RabbitMQ Consumer 共用。
     */
    public static String resolveOrGenerate(String incoming) {
        if (StringUtils.hasText(incoming)
                && incoming.length() <= MAX_TRACE_ID_LENGTH
                && TRACE_ID_PATTERN.matcher(incoming).matches()) {
            return incoming;
        }
        if (StringUtils.hasText(incoming)) {
            log.warn("忽略非法 TraceId，重新生成: length={}", incoming.length());
        }
        return generateTraceId();
    }

    /**
     * 生成 16 位十六进制 TraceId（UUID 去横杠取前 16 位）。
     */
    public static String generateTraceId() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 16);
    }
}
