# 架构设计说明

## 1. 整体形态

采用**模块化单体**：按业务模块划分包，模块内自带 controller / service / mapper / entity，通过接口与 Spring 容器协作，不拆微服务。这样保留了本地开发与事务一致性，同时让包边界清晰、后续可平滑拆分。

```
客户端
  │ HTTP + JWT
  ▼
┌────────────────────────────── fundops-lite (Spring Boot :8080) ──────────────────────────────┐
│  TraceIdFilter(@HighestPrecedence) → JwtAuthenticationFilter → Controller → Service           │
│                                                                                              │
│  user/       AuthService（登录、签发 JWT）                                                    │
│  fund/       FundService + CacheService（缓存读写、降级）                                     │
│  order/      OrderService（限流、幂等、锁、状态机） + messaging（生产/消费/死信）              │
│  security/   JwtService、JwtAuthenticationFilter、UserDetailsServiceImpl                     │
│  common/     Result、GlobalExceptionHandler、MetricsService、TraceId                         │
└───────┬──────────────────┬───────────────────┬───────────────────┬───────────────────────────┘
        │ JDBC             │ Redis             │ AMQP              │ /actuator/prometheus
        ▼                  ▼                   ▼                   ▼
     MySQL 8           Redis 7           RabbitMQ 3.13       Prometheus :9090
     fundops        缓存/幂等/锁/限流    exchange/queue/DLQ        │
                                                                 ▼
                                                            Grafana :3000
```

## 2. 模块职责

| 模块 | 职责 | 关键类 |
|---|---|---|
| `user` | 登录认证、用户查询 | `AuthController`、`AuthService`、`UserMapper` |
| `security` | JWT 签发解析、请求认证 | `JwtService`、`JwtAuthenticationFilter`、`UserDetailsServiceImpl` |
| `fund` | 基金查询、缓存策略 | `FundService`、`CacheService` |
| `order` | 下单、幂等、限流、状态机、事件发布 | `OrderService`、`RedisLockService`、`RateLimitService`、`OrderEventProducer` |
| `order.messaging` | 队列声明、消费、重试与死信 | `RabbitConfig`、`OrderEventConsumer`、`OrderDlqConsumer` |
| `common` | 统一返回/异常/分页、TraceId、指标 | `Result`、`GlobalExceptionHandler`、`TraceIdFilter`、`MetricsService` |
| `config` | 安全链、Redis 序列化、启动初始化 | `SecurityConfig`、`RedisConfig`、`DataInitializer` |

## 3. 鉴权链路

1. `POST /api/auth/login` → `AuthenticationManager` 校验账号密码（BCrypt）。
2. 认证成功签发 JWT：subject=用户名，claim `role`，有效期 24h。
3. 后续请求由 `JwtAuthenticationFilter` 解析 `Authorization: Bearer <token>`，成功则写入 `SecurityContext`。
4. `SecurityConfig` 区分：登录、health、prometheus、OPTIONS 公开；下单与订单查询要求 `USER/ADMIN`；其余接口登录即可。
5. 异常区分 401（未认证 / token 失效）与 403（已认证但无权限），由 `AuthenticationEntryPoint` / `AccessDeniedHandler` 返回统一 JSON。

## 4. 基金查询缓存链路

`FundService` → `CacheService`，采用 Cache Aside：

```
读：先查 Redis
  ├─ 命中普通值        → 返回
  ├─ 命中 __NULL__     → 返回"不存在"（防穿透，TTL 60s）
  ├─ 未命中            → 尝试互斥锁重建（防击穿）
  │    ├─ 抢锁成功     → 查库 → 回填缓存（TTL 600s + 0~120s 抖动，防雪崩）→ 返回
  │    └─ 抢锁失败     → 短暂等待后重读缓存
  └─ Redis 异常        → 标记 5s 熔断窗口，直接降级查库
```

## 5. 下单主链路

```
POST /api/orders
  │
  ├─ 0. 固定窗口限流：order:rate:{userId}  10 次/分钟 → 超限 429
  ├─ 1. Redis 幂等：order:idem:{userId}:{key} → 命中直接返回原订单
  ├─ 2. DB 幂等预查：(user_id, idempotency_key)
  ├─ 3. 分布式锁：SET NX EX（order:lock:{userId}:{key}，10s）
  ├─ 4. 双重检查：拿锁后再查一次，避免并发重复
  ├─ 5. 业务校验：用户存在且启用、基金存在且开放申购、金额 (0, 100万]
  ├─ 6. 落库：PENDING 状态；唯一约束冲突 → 短暂重试查询已有订单
  └─ 7. 事务提交后发布事件（TransactionSynchronization#afterCommit）
```

幂等的三层防线：

1. Redis 幂等缓存（24h）——挡住绝大多数重复请求；
2. 数据库唯一索引 `(user_id, idempotency_key)`——最终正确性保障；
3. `DuplicateKeyException` 捕获后重试查询——并发冲突的兜底恢复。

`@Transactional(isolation = READ_COMMITTED)`：冲突恢复路径需要读到并发事务已提交的数据，REPEATABLE READ 的快照会读不到。

## 6. 消息链路与可靠性

```
订单服务 ──order.created──▶ fund.order.exchange (Topic)
                                 │ binding
                                 ▼
                        fund.order.process.queue
                                 │ 消费（手动 ACK）
                                 ▼
                     PENDING → PROCESSING → SUCCESS
                                 │ 失败
                                 ├─ retry < 3：重投，header x-retry-count+1
                                 └─ retry = 3：basicNack(requeue=false)
                                              ▼
                                     fund.order.dlx → fund.order.dlq.queue
```

- **消费幂等**：`mq:consumed:{orderNo}` SETNX，成功处理后 24h 内重复消息直接 ACK；处理失败会删除该键以便重试。
- **手动 ACK**：处理成功才 ACK，避免消息丢失。
- **重试上限 3 次**，超过进入死信队列，由 `OrderDlqConsumer` 记录日志。
- **顺序保证**：`prefetch=1`，单消费者串行处理。
- **事务边界**：事件在订单事务提交后发送，避免消费者查不到订单。
- **死信落库**：`OrderDlqConsumer` 将进入死信的消息写入 `order_event_dead_letter`（状态 `UNHANDLED`），落库失败只记日志并 ACK，避免消息反复投递。

### 订单补偿任务

`OrderCompensationTask` 每 60 秒扫描一次，处理 `status='PENDING'` 且 `update_time` 超过 2 分钟未变化的订单：

- `compensate_count < 3`：补偿次数 +1（同时刷新 `update_time` 控制下一轮间隔），清除残留的 `mq:consumed:{orderNo}` 幂等键后重新投递 `order.created` 事件；
- `compensate_count >= 3`：仍为 PENDING 则置为 `FAILED`，避免无限重试。

清除幂等键是必要的：订单仍为 PENDING 说明历史消费未真正完成，若键残留，重投会被消费者直接跳过。

重复投递由消费侧的 `mq:consumed:{orderNo}` 幂等键兜底，不会造成状态重复推进。

## 7. 可观测性

| 能力 | 实现 |
|---|---|
| 请求追踪 | `TraceIdFilter` 生成/透传 16 位 TraceId，写入 MDC 与响应头 `X-Trace-Id`，Logback pattern `%X{traceId:-}` |
| 日志 | 控制台 + `logs/fundops-lite.log`，50MB 滚动、保留 7 天、总量 1GB |
| 业务指标 | `MetricsService`：订单 created/success/failed、缓存 hit/miss、MQ consumed/consume_failed/dlq |
| 系统指标 | Spring Boot Actuator + Micrometer → `/actuator/prometheus` |
| 可视化 | Prometheus 采集 + Grafana 预置仪表盘 `fundops-overview`（8 个面板） |

指标统一带 `application=fundops-lite` 标签；Counter 在 Prometheus 中自动带 `_total` 后缀。

## 8. 关键设计取舍

| 决策 | 理由 | 代价 |
|---|---|---|
| 先 Redis 幂等、再 DB 幂等、最后唯一约束兜底 | 性能与正确性兼顾，缓存故障不影响最终一致性 | 代码路径较多 |
| 分布式锁而非纯数据库锁 | 降低并发请求打到 DB 的概率 | 单机 Redis 非强一致，靠唯一约束兜底 |
| 状态流转用乐观锁（`current_status` 条件更新） | 避免并发覆盖 | 冲突时需重试或失败 |
| 事务提交后发消息 | 消费者不会读到未提交订单 | 发送失败会留下 PENDING 订单，由补偿任务兜底 |
| 固定窗口限流 | 实现简单、原子 | 窗口边界可能瞬时双倍放行 |
| READ COMMITTED | 冲突恢复能读到最新提交 | 与默认 REPEATABLE READ 不同，需明确写注解 |

## 9. 已知局限与演进方向

- 补偿任务基于 `@Scheduled` 单实例运行，多实例部署需要分布式调度锁或改为延迟队列。
- MQ 消费线程不经过 HTTP 过滤器，日志无 TraceId（可在消费入口手动设置 MDC）。
- 分布式锁未实现自动续期（watchdog），长事务下依赖 TTL 兜底。
- 死信目前只落库待人工处理，未提供管理接口/页面。
- 未提供前端页面与 OpenAPI 文档。
