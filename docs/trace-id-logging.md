# Trace ID 日志追踪说明

## 1. 概述

FundOps Lite 通过 `TraceIdFilter` + SLF4J MDC + Logback 实现全链路日志追踪。
每个 HTTP 请求被分配一个唯一的 Trace ID，贯穿请求处理、业务日志、异常处理，
并通过消息头传递到 RabbitMQ 异步消费线程，使一条请求从入口到异步处理的所有日志可串联检索。

本能力不依赖 ELK / Loki 等集中式日志平台，日志持久化在本地文件 `logs/fundops-lite.log`。

## 2. Trace ID 生成与传递流程

```
HTTP 请求 (X-Trace-Id 可选)
        │
        ▼
  TraceIdFilter (HIGHEST_PRECEDENCE)
   1. 读取请求头 X-Trace-Id
   2. 校验：非空 / <=64 字符 / 仅 [a-zA-Z0-9_-]
      - 合法 → 原样使用（跨系统串联）
      - 非法或缺失 → 生成 16 位十六进制 ID (UUID 去横杠取前 16 位)
   3. MDC.put("traceId", id)
   4. response.setHeader("X-Trace-Id", id)
        │
        ▼
  Controller / Service / 全局异常处理 (日志均带 MDC traceId)
        │
        ▼
  finally: MDC.remove("traceId")  ← 必须清理，防止线程池复用串号
```

### 响应头

所有 HTTP 响应（包括 401/403/404/500）均携带 `X-Trace-Id` 响应头，
因为 `TraceIdFilter` 优先级 `HIGHEST_PRECEDENCE`，在 Spring Security 之前执行。

## 3. 外部 Trace ID 校验

为防止日志注入（通过换行伪造日志行），对外部传入的 `X-Trace-Id` 做严格校验：

| 规则 | 说明 |
|---|---|
| 最大长度 | 64 字符 |
| 允许字符 | `a-z A-Z 0-9 - _` |
| 校验失败 | 忽略传入值，重新生成 16 位 ID，并记录 warn 日志 |

```java
private static final Pattern TRACE_ID_PATTERN = Pattern.compile("^[a-zA-Z0-9_-]{1,64}$");
```

## 4. MDC 与 Logback

### MDC 的作用

MDC（Mapped Diagnostic Context）是 SLF4J 提供的线程级上下文存储。
`TraceIdFilter` 在请求开始时 `MDC.put("traceId", id)`，请求结束时 `MDC.remove("traceId")`。
该线程上所有 `log.info/error/...` 调用都会自动携带该 traceId。

### Logback 输出格式

`logback-spring.xml` 的 pattern 中包含 `%X{traceId:-}`：

```
%d{yyyy-MM-dd HH:mm:ss.SSS} %-5level [%thread] [%X{traceId:-}] %logger{36} - %msg%n
```

- `%X{traceId:-}` 表示输出 MDC 中 `traceId` 的值，不存在时输出空字符串
- 控制台与滚动文件 `logs/fundops-lite.log` 均使用此格式，UTF-8 编码

### MDC 清理

- HTTP 线程：`TraceIdFilter.doFilterInternal` 的 `finally` 块清理
- RabbitMQ 消费线程：`OrderEventConsumer.handleOrderCreated` 的 `finally` 块清理

不清理会导致线程池复用时，下一个请求/消息继承上一个的 Trace ID。

## 5. RabbitMQ 异步消息 Trace ID 传播

HTTP 线程的 MDC 不会自动传递到 RabbitMQ 消费线程（两者是不同的线程池）。
本项目通过消息头显式传递：

### 生产者 OrderEventProducer

```java
String traceId = MDC.get(TraceIdFilter.TRACE_ID);
rabbitTemplate.convertAndSend(exchange, routingKey, event, msg -> {
    if (traceId != null) {
        msg.getMessageProperties().setHeader(TraceIdFilter.TRACE_ID_HEADER, traceId);
    }
    msg.getMessageProperties().setDeliveryMode(PERSISTENT);
    return msg;
});
```

### 消费者 OrderEventConsumer

```java
public void handleOrderCreated(...,
        @Header(value = TraceIdFilter.TRACE_ID_HEADER, required = false) String traceId) {
    if (traceId == null || traceId.isBlank()) {
        traceId = TraceIdFilter.generateTraceId();  // 非 HTTP 入口产生的消息
    }
    MDC.put(TraceIdFilter.TRACE_ID, traceId);
    try {
        // 业务处理
    } finally {
        MDC.remove(TraceIdFilter.TRACE_ID);
    }
}
```

重试消息（`x-retry-count` header）也保留原始 `X-Trace-Id`，使重试日志可与首次消费串联。

## 6. 前端展示

监控页面 `/#/monitor` 顶部展示最近一次 HTTP 响应的 Trace ID：

- 数据来源：axios 响应拦截器统一读取响应头 `X-Trace-Id`，写入 Pinia `useTraceStore`
- 成功响应和失败响应（4xx/5xx）均读取
- 支持一键复制（`navigator.clipboard`，降级到 `execCommand`）
- 无 Trace ID 时展示「暂无 Trace ID」，不生成假值
- 不存储 JWT、密码、完整请求头等敏感信息

## 7. 日志检索方法

### 检索命令

**Windows PowerShell：**
```powershell
Select-String -Path logs/fundops-lite.log -Pattern "<TRACE_ID>"
```

**Linux / macOS：**
```bash
grep "<TRACE_ID>" logs/fundops-lite.log
```

### 检索内容

用一个 Trace ID 可检索到：
1. HTTP 入口的请求处理日志（线程名 `http-nio-8080-exec-*`）
2. Service 层业务日志
3. 全局异常处理日志（`GlobalExceptionHandler - 系统异常` + 堆栈）
4. RabbitMQ 生产者日志（`OrderEventProducer - 发布订单创建事件`）
5. RabbitMQ 消费者日志（线程名 `RabbitListenerEndpointContainer#*-*`，含重试/死信）

## 8. 实际验证案例

### 正常请求：创建订单

```
请求: POST /api/orders  fundId=1, amount=1000, idempotencyKey=xxx
响应头 X-Trace-Id: 171641a009c544fc

日志:
[http-nio-8080-exec-2] [171641a009c544fc] OrderService - 订单创建成功
[http-nio-8080-exec-2] [171641a009c544fc] OrderEventProducer - 发布订单创建事件
[RabbitListenerContainer#1-1] [171641a009c544fc] OrderEventConsumer - 收到订单事件
[RabbitListenerContainer#1-1] [171641a009c544fc] OrderService - 状态变更 PENDING→PROCESSING
[RabbitListenerContainer#1-1] [171641a009c544fc] OrderService - 状态变更 PROCESSING→SUCCESS
[RabbitListenerContainer#1-1] [171641a009c544fc] OrderEventConsumer - 订单事件处理完成
```

### 异常请求：参数校验失败

```
请求: POST /api/orders  (缺少 fundId / idempotencyKey)
响应头 X-Trace-Id: 0900fcbcdb7848c7
HTTP 500

日志:
[http-nio-8080-exec-10] [0900fcbcdb7848c7] GlobalExceptionHandler - 系统异常
  + MethodArgumentNotValidException 完整堆栈
```

两个请求的 Trace ID 不同，日志不会混淆。

## 9. 当前能力边界

| 能力 | 状态 | 说明 |
|---|---|---|
| HTTP 请求 Trace ID | ✅ | 每个请求唯一，响应头返回 |
| 日志关联 Trace ID | ✅ | MDC + Logback pattern |
| 异常请求 Trace ID | ✅ | GlobalExceptionHandler 日志携带 |
| MDC 清理 | ✅ | HTTP 和 RabbitMQ 线程均有 finally 清理 |
| 外部 Trace ID 校验 | ✅ | 防日志注入 |
| RabbitMQ 同步传播 | ✅ | 消息头 X-Trace-Id |
| 集中式日志检索 | ❌ | 仅本地文件 grep，未部署 ELK/Loki |
| 跨服务 Trace ID 传递 | ⚠️ | 仅 RabbitMQ，无 HTTP 出站（Feign/RestTemplate）拦截器 |
| Trace ID 可视化查询 UI | ❌ | 前端仅展示最近一次，不提供历史查询 |

## 10. 未来扩展方向

1. **HTTP 出站传播**：添加 `ClientHttpRequestInterceptor`，在调用外部 HTTP 服务时透传 `X-Trace-Id`
2. **集中式日志**：部署 Loki 或 ELK，支持按 Trace ID 跨服务聚合检索
3. **Trace ID 历史查询**：后端提供受控的日志查询接口（仅 ADMIN，限制行数和时间范围）
4. **分布式追踪**：接入 OpenTelemetry / SkyWalking，实现 span 级链路拓扑
