# FundOps Lite

面向基金业务的轻量级运营管理基础平台，演示「认证鉴权 + 缓存 + 并发控制 + 消息队列 + 可观测性 + 告警中心」的完整落地。

## 技术栈

| 分类 | 技术 |
|---|---|
| 语言 / 运行时 | Java 21（target 21）、Node.js 22 |
| 后端框架 | Spring Boot 4.0.10、Spring Security、Spring WebMvc |
| 前端框架 | Vue 3.5 + Vite 5 + Element Plus 2.8 + Pinia + ECharts |
| 持久层 | MyBatis（mybatis-spring-boot-starter 4.0.1）、MySQL 8 |
| 缓存 | Redis 7（Cache Aside、空值缓存、互斥锁、TTL 抖动、熔断降级） |
| 消息队列 | RabbitMQ 3.13（Topic Exchange、手动 ACK、重试、DLQ） |
| 认证 | JWT（jjwt 0.12.6，HS512，有效期 24h） |
| 可观测性 | Micrometer + Prometheus + Grafana、TraceId（MDC）、Logback 滚动日志 |
| 告警 | Alertmanager（本地 webhook 接收端） |
| 容器 | Docker Compose 管理 5 个中间件容器 |

## 架构图

```
┌───────────────────────────────────────────────────────────────────────────┐
│                           浏览器 (ADMIN / USER)                            │
│                   Vue 3 管理台 (Vite dev / Nginx prod)                    │
└──────────────┬──────────────────────────────────────┬────────────────────┘
               │ HTTP + JWT Bearer                     │ 外部链接
               ▼                                       │  ┌─────────────┐
┌─────────────────────────┐                           ├─►│  Grafana     │
│   Spring Boot (8080)    │                           │  仪表盘      │
│                          │                           │  :3000       │
│  ┌────────────────────┐  │   ┌──────────────────┐   │  └─────────────┘
│  │  JwtAuthentication│  │   │  GlobalException │   │  ┌─────────────┐
│  │  Filter + Security │  │   │  Handler (400/401│   ├─►│  Prometheus  │
│  │  Config            │  │   │  /403/404/502)   │   │  :9090       │
│  └────────┬───────────┘  │   └────────┬─────────┘   │  └─────────────┘
│           │              │            │              │  ┌─────────────┐
│  ┌────────▼───────────┐  │   ┌────────▼─────────┐   └─►│ Alertmanager │
│  │  Controller 层     │  │   │  Monitor         │      │  :9093       │
│  │  Fund / Order /    │  │   │  Controller       │      │              │
│  │  User / Auth /     │  │   │  (ADMIN 专属)     │      │  ┌─────────┐ │
│  │  AdminMonitor      │  │   └────────┬─────────┘      │  │ Webhook │ │
│  └────────┬───────────┘  │            │                │  │ 接收端  │ │
│           │              │   ┌────────▼─────────┐      │  │ :9091   │ │
│  ┌────────▼───────────┐  │   │  Prometheus      │      │  └─────────┘ │
│  │  Service + Mapper  │  │   │  Service         │      └─────────────┘
│  │  (MyBatis)         │  │   │  Alertmanager    │
│  └────────┬───────────┘  │   │  Service         │
│           │              │   └──────────────────┘
│  ┌────────┴───────────┐  │
│  │ DataInitializer    │  │
│  │ (启动时填充种子)   │  │
│  └────────┬───────────┘  │
└────────────┼──────────────┘
             │  JDBC            │  Lettuce          │  AMQP
             ▼                  ▼                   ▼
     ┌──────────────┐   ┌──────────────┐   ┌────────────────┐
     │   MySQL 8    │   │   Redis 7    │   │  RabbitMQ 3.13 │
     │  fundops DB  │   │  缓存/锁/幂等 │   │  订单事件/重试  │
     └──────────────┘   └──────────────┘   │  /死信         │
                                            └────────────────┘
```

## 目录结构

### 后端

```
src/main/java/com/fundops
├── common/        # 统一返回 Result、GlobalExceptionHandler、TraceIdFilter、指标埋点
├── config/        # SecurityConfig、RedisConfig、DataInitializer（种子数据）
├── fund/          # 基金：controller / service / mapper / entity
├── order/         # 订单：controller / service / mapper / enums / dto
│   └── messaging/ # RabbitMQ：Topic Exchange、生产者、消费者（手动ACK）、重试、死信消费者
├── monitor/       # ADMIN 监控：AdminMonitorController / PrometheusService / AlertmanagerService
├── security/      # JwtService、JwtAuthenticationFilter、UserDetailsService
└── user/          # 用户与认证：AuthController / UserController / dto
```

### 前端

```
frontend/src
├── api/           # HTTP 封装：request.ts（axios + JWT）、auth / fund / order / user / monitor
├── layout/        # Element Plus 布局（侧边栏由 router meta 自动生成 + ADMIN 过滤）
├── router/        # Vue Router + beforeGuard（未登录→401 + roles→403）
├── stores/        # Pinia：auth（JWT / role / 登录态）、trace
├── types/         # TypeScript 接口与后端 Result / DTO / AlertItem / AlertRule 对齐
├── utils/         # storage
└── views/
    ├── dashboard/ # 运营总览
    ├── fund/      # 基金管理
    ├── user/      # 用户管理（ADMIN）
    ├── order/     # 申购订单
    ├── monitor/   # 系统监控（JVM/HTTP/Redis/RabbitMQ + Prometheus 时间序列图）
    └── alerts/    # 告警中心（ADMIN：当前告警 + 告警规则 + 自动刷新 30s）
```

### 根目录

```
项目根
├── docker-compose.yml    # 5 个中间件容器（Prometheus/Grafana/Alertmanager/Redis/RabbitMQ）
├── prometheus.yml        # Prometheus 抓取 + alerting 配置
├── prometheus-rules.yml  # 4 条告警规则（FundOpsApplicationDown / Http5xxErrorRateHigh /
│                         # HttpP95LatencyHigh / JvmHeapUsageHigh）
├── alertmanager.yml      # Alertmanager 路由 + 本地 webhook 接收端
├── webhook-receiver.js   # Node.js 告警接收端（端口 9091，写入 logs/alerts.log）
├── .gitattributes        # linguist 排除构建产物，修复 GitHub 语言统计
├── .gitignore
├── README.md
└── mvnw.cmd
```

## 环境准备

- **JDK 21+**
- **MySQL 8**（数据库 `fundops`，本地 3306）
- **Docker Desktop**（Redis / RabbitMQ / Prometheus / Grafana / Alertmanager）
- **Node.js 22+**（前端构建）

### 1. 启动中间件

```bash
docker compose up -d
docker compose ps
```

| 容器 | 端口 | 绑定 | 说明 |
|---|---|---|---|
| fundops-redis | 6379 | 127.0.0.1 | 缓存 / 幂等 / 锁 / 限流 |
| fundops-rabbitmq | 5672 / 15672 | 127.0.0.1 | 订单事件，管理后台 `fundops` / `fundops123` |
| fundops-prometheus | 9090 | 127.0.0.1 | 指标采集 + 告警规则评估 |
| fundops-alertmanager | 9093 | 127.0.0.1 | 告警聚合 + 路由 |
| fundops-grafana | 3000 | 127.0.0.1 | 仪表盘，`admin` / `admin123` |

> **安全说明**：所有容器端口绑定 **127.0.0.1**，仅本机开发可访问。管理端口不暴露到公网。

### 2. 本地参数配置

`src/main/resources/application-dev.yaml` 已被 `.gitignore` 排除，克隆后需自行创建：

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/fundops?useSSL=false&serverTimezone=Asia/Shanghai&characterEncoding=utf8&allowPublicKeyRetrieval=true
    username: root
    password: <你的数据库密码>
    driver-class-name: com.mysql.cj.jdbc.Driver
  data:
    redis:
      host: localhost
      port: 6379
  rabbitmq:
    host: localhost
    port: 5672
    username: fundops
    password: fundops123
    listener:
      simple:
        acknowledge-mode: manual
        prefetch: 1

fundops:
  jwt:
    secret: <至少 32 字节的随机字符串，openssl rand -base64 32>
    expiration-hours: 24
  monitor:
    prometheus-url: http://localhost:9090
    prometheus-timeout-sec: 5
    alertmanager-url: http://localhost:9093
    alertmanager-timeout-sec: 5
```

### 3. 建表与启动后端

执行项目中的 SQL 建表脚本后：

```bash
.\mvnw.cmd spring-boot:run
```

启动后 `DataInitializer` 自动创建种子数据：

| 账号 | 密码 | 角色 | 说明 |
|---|---|---|---|
| `winj` | `123456` | ADMIN | 管理员 |
| `zhangsan` | `123456` | USER | 普通用户 |
| `lisi` | `123456` | USER | 普通用户 |
| `wangwu` | `123456` | USER | 普通用户 |

并创建 5 条示例基金数据。

### 4. 启动前端（可选）

```bash
cd frontend
npm install
npm run dev   # http://localhost:5173
```

生产构建：

```bash
npm run build   # 输出到 frontend/dist
```

## 接口列表

统一返回结构：`{"code":200,"message":"success","data":...}`

### 认证 / 用户

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/auth/login` | 公开 | 登录，返回 JWT + role |
| GET | `/api/users/{id}` | 登录 | 用户详情（不含密码） |
| GET | `/api/users/search?username=` | 登录 | 用户名模糊查询 |

### 基金

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| GET | `/api/funds` | 登录 | 基金列表（走 Redis 缓存） |
| GET | `/api/funds/{id}` | 登录 | 基金详情（走缓存） |
| GET | `/api/funds/type?type=` | 登录 | 按类型查询 |
| GET | `/api/funds/page?page=&size=` | 登录 | 基金分页 |

### 订单

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/orders` | USER/ADMIN | 创建申购订单（限流 + 幂等 + 异常时 500 → 异步处理） |
| GET | `/api/orders?page=&size=` | USER/ADMIN | 我的订单分页 |
| GET | `/api/orders/{orderNo}` | USER/ADMIN | 订单详情 |

### ADMIN 监控（Spring Security `.hasRole("ADMIN")`）

| 方法 | 路径 | 说明 | 数据源 |
|---|---|---|---|
| GET | `/api/admin/monitor/policy` | 能力探测 + 配置 | 后端本地 |
| GET | `/api/admin/monitor/http?range=` | HTTP 指标时间序列 | Prometheus `/api/v1/query_range` |
| GET | `/api/admin/monitor/jvm?range=` | JVM 指标时间序列 | Prometheus |
| GET | `/api/admin/monitor/redis?range=` | Redis 客户端指标时间序列 | Prometheus |
| GET | `/api/admin/monitor/rabbitmq` | 队列级实时数据 | RabbitMQ Management API |
| GET | `/api/admin/monitor/alerts` | 当前告警列表（保留 Alertmanager 原始 state） | Alertmanager `/api/v2/alerts` |
| GET | `/api/admin/monitor/alerts/rules` | 已加载告警规则（实时读取，不硬编码） | Prometheus `/api/v1/rules` |

### 认证示例

```bash
# 登录获取 ADMIN token
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"winj","password":"123456"}'

# 用 token 下单（idempotencyKey 客户端生成，重试必须复用）
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d '{"fundId":1,"amount":1000.00,"idempotencyKey":"order-20261204-001"}'

# ADMIN 查看当前告警
curl http://localhost:8080/api/admin/monitor/alerts \
  -H "Authorization: Bearer <admin-token>"
```

## 监控与告警

### 指标采集

后端 Actuator 暴露 Prometheus 文本指标 `/actuator/prometheus`，Prometheus 通过 `host.docker.internal:8080` 抓取，采集周期 15s。

核心指标：

| 指标 | 说明 |
|---|---|
| `up{application="fundops-lite"}` | Prometheus 抓取目标存活状态 |
| `http_server_requests_seconds_*` | HTTP 请求直方图（含 outcome=SUCCESS/SERVER_ERROR/CLIENT_ERROR） |
| `jvm_memory_used_bytes{area="heap"}` / `jvm_memory_max_bytes` | JVM 堆使用率 |
| `jvm_gc_pause_seconds_*` | GC 暂停 |
| `process_cpu_usage` / `process_uptime_seconds` | 进程资源 |
| `lettuce_*` | Redis 客户端命令延迟 |

### 告警规则（prometheus-rules.yml）

| 规则 | PromQL | for | severity |
|---|---|---|---|
| **FundOpsApplicationDown** | `up{application="fundops-lite"} == 0` | 1m | critical |
| **Http5xxErrorRateHigh** | `sum(rate(...SERVER_ERROR...[5m])) / sum(rate(...[5m])) > 0.05 and sum(rate(...[5m])) > 0.05` | 2m | warning |
| **HttpP95LatencyHigh** | `histogram_quantile(0.95, sum by (le) (rate(http_server_requests_seconds_bucket{application="fundops-lite"}[5m]))) > 0.5` | 3m | warning |
| **JvmHeapUsageHigh** | `sum(jvm_memory_used_bytes{area="heap"}) / clamp_min(sum(jvm_memory_max_bytes{area="heap"}), 1) > 0.9` | 3m | warning |

> **未实现 RedisUnavailable**：当前无 Redis Exporter，`lettuce_*` 是客户端命令级指标而非 Redis 服务健康状态。伪造会违反"告警数据真实性"原则。需部署 Redis Exporter 采集 `redis_up` 后方可实现。

### Alertmanager 配置（alertmanager.yml）

- `group_by: [alertname, component]`
- `group_wait: 10s`（首次等待）
- `group_interval: 30s`（同组新告警追加间隔）
- `repeat_interval: 5m`（重复通知）
- `resolve_timeout: 1m`（标记 resolved 后发恢复通知）
- `send_resolved: true`（恢复通知也发送）
- 接收端：本地 webhook `http://host.docker.internal:9091/webhook`（Node.js 进程）

### Alertmanager 告警状态说明

Alertmanager `/api/v2/alerts` 返回的 `status.state` 是 **Alertmanager 原始语义**，与 Prometheus 的 firing/pending 不同：

| Alertmanager 状态 | 含义 |
|---|---|
| `active` | 正常激活中（包含 Prometheus firing） |
| `suppressed` | 被 silenced 或 inhibit 抑制 |
| `unprocessed` | 刚入队还没被 receiver 消费 |

**后端 API 和前端均保留此原始值**，不冒充 Prometheus 的 firing/pending。

### 告警中心前端（Vue3）

ADMIN 角色专属页面（`/alerts`，router meta `roles: ['ADMIN']`）：

| 功能 | 说明 |
|---|---|
| 告警概览 | 当前总数 + Critical 数 + Warning 数（实时计算） |
| 当前告警表 | Alertmanager 原始状态展示：active→"激活中"(红)、suppressed→"已抑制"(橙)、unprocessed→"尚未处理"(灰) |
| 告警规则表 | Prometheus 实时读取 `/api/v1/rules`，不硬编码；规则状态 ok/firing/pending |
| 详情弹窗 | 显示 fingerprint、完整 labels、描述 |
| 自动刷新 | 30s/轮，页面隐藏时暂停，inFlight 防重入 |
| 异常处理 | 首次加载失败→表格显示"数据加载失败"；后续失败→保留上次数据 + 顶部 warning banner 标注过期；两个 fetch 独立（Alertmanager 停但 Prometheus 还在→规则表仍可用） |

### Webhook 本地接收端

```bash
node webhook-receiver.js     # 端口 9091，写入 logs/alerts.log
```

记录格式：
```
2026-12-04T17:12:06.727Z status=firing    :: [FIRING] FundOpsApplicationDown (critical, application)
2026-12-04T17:13:36.727Z status=resolved  :: [RESOLVED] FundOpsApplicationDown (critical, application)
```

`logs/` 已在 `.gitignore` 中，告警日志不入库。生产告警配置换为真实 webhook URL 即可。

## 日志与 TraceId

- 日志文件：`logs/fundops-lite.log`（Logback 滚动）
- 每条请求自动生成 TraceId（UUID，MDC 注入，`X-Trace-Id` 响应头返回）
- RabbitMQ 异步消费：TraceId 随消息 header 传播（重试/死信保留）
- 全局异常处理、Redis 缓存命中/穿透、RabbitMQ 生产/消费均带 TraceId
- 检索：`grep "traceId=uuid" logs/fundops-lite.log`

## 测试

```bash
.\mvnw.cmd test
```

覆盖：

| 测试类 | 覆盖范围 |
|---|---|
| `AuthIntegrationTest` | 认证链路端到端（需真实 MySQL/Redis/RabbitMQ） |
| `FundopsLiteApplicationTests` | Spring Context 启动 |
| `GlobalExceptionHandlerTest` | 参数校验 400 / 普通异常 500（4 个用例） |
| `TraceIdFilterTest` | MDC 清理（正常/异常路径 finally 执行） |
| `JwtServiceTest` | JWT 签发/解析/过期/非法签名 |
| `OrderStatusTest` | 订单状态机枚举流转 |
| `PrometheusServiceTest` | PromQL 白名单校验 / rawResult 指标数据转换 |
| `AdminMonitorControllerAuthTest` | 监控接口 401/403 |
| `AdminAlertControllerTest` | 告警接口 401×2 / 403×2（真实 USER 张三）/ 200×2 / 规则内容（8 个用例） |

**当前全部 49/49 通过**。

## 故障演练记录

### 演练 A：FundOpsApplicationDown（应用不可用）

| 步骤 | 结果 |
|---|---|
| 1. 确认 Prometheus target UP | `up{application="fundops-lite"} == 1` |
| 2. 停止后端 Java 进程（`Stop-Process -Port 8080`） | target = DOWN |
| 3. 等待 `for:1m` 评估周期 | Prometheus rule → **firing** |
| 4. Alertmanager 收到告警 | `status.state = "active"` |
| 5. Webhook 接收端 | ✅ `[FIRING] FundOpsApplicationDown (critical, application)` |
| 6. 恢复后端进程 | `up == 1` |
| 7. 等待 5m 窗口衰减 + `resolve_timeout: 1m` | 告警 resolved |
| 8. Webhook 接收端 | ✅ `[RESOLVED] FundOpsApplicationDown (critical, application)` |

### 演练 B：Http5xxErrorRateHigh（HTTP 5xx）

| 步骤 | 结果 |
|---|---|
| 1. 构造幽灵用户 JWT（subject 为 DB 中不存在的 username，签名正确） | `IllegalStateException("当前用户不存在")` → 兜底 handler → **HTTP 500** |
| 2. 发送 183 个 500 请求（不破坏数据库） | Redis 查不到用户返回 null，纯 SELECT |
| 3. 计算 5 分钟窗口错误率 | SERVER_ERROR rate=0.617，total=0.687 → 89.8% |
| 4. 等待 `for:2m` | Prometheus rule → **firing** |
| 5. Webhook 接收端 | ✅ `[FIRING] Http5xxErrorRateHigh (warning, http)` |
| 6. 停止异常请求，等窗口衰减 | 告警 resolved |
| 7. Webhook 接收端 | ✅ `[RESOLVED] Http5xxErrorRateHigh (warning, http)` |

> 为什么用幽灵用户 JWT：之前用参数校验失败触发 500（`MethodArgumentNotValidException`）已被修复为正确返回 400。改用真实业务异常路径（用户不存在 → IllegalStateException → 兜底 Exception handler → 500）。**不修改数据库、不伪造指标、不新增测试接口**。

### 演练 C：Alertmanager 不可用（前端异常处理）

| 步骤 | 结果 |
|---|---|
| 1. `docker compose stop alertmanager` | Alertmanager DOWN |
| 2. 后端 `/api/admin/monitor/alerts` | **HTTP 502**（不是空数组） |
| 3. 前端硬刷新（无历史成功数据） | 顶部 warning banner + 表格显示"**数据加载失败**" |
| 4. 前端之前有成功数据后刷新失败 | 保留上次数据 + banner 标注"已过期" |
| 5. 同一请求里 `/alerts/rules` | **仍正常**（Prometheus 独立，两个 fetch Promise.allSettled 互不干扰） |

**关键设计**：`alertsTrustworthy` 标记——只有 API 成功返回后才认为空数组 = 真的"无告警"，失败时不伪装。

## 已知局限

- **申购为模拟流程**，不接真实基金交易系统，无资金扣减。
- **消息发送在事务提交后执行**，发送失败由补偿任务兜底：每 60s 扫描超过 2 分钟仍为 PENDING 的订单重新投递，最多补偿 3 次，仍失败则置为 FAILED。
- **死信消息落库**到 `order_event_dead_letter` 供人工处理；MQ 消费线程不经过 HTTP 过滤器，因此日志中没有 HTTP 入口的 TraceId（已在消息 header 里单独保留）。
- **分布式锁基于单机 Redis**，限流为单机固定窗口，未做集群级精确控制。
- **RedisUnavailable 告警规则未实现**，需部署 Redis Exporter。
- **USER 精确 403**：当前 SecurityConfig 对无效 token 返回 401，USER 角色被 Spring Security 的 `.hasRole("ADMIN")` 拦截时返回 403（已通过测试固化）。

## 快速启动（三分钟）

```bash
# 1. 启动中间件
docker compose up -d

# 2. 确认 application-dev.yaml 已创建（JWT secret + MySQL 密码）

# 3. 建表
# 执行项目中的 SQL 脚本

# 4. 启动后端
.\mvnw.cmd spring-boot:run

# 5. （可选）启动前端
cd frontend && npm install && npm run dev

# 6. 打开前端 http://localhost:5173，winj/123456 登录

# 7. Prometheus / Grafana / Alertmanager
# http://localhost:9090 / http://localhost:3000 / http://localhost:9093
```
