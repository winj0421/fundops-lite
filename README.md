# FundOps Lite

面向基金业务的轻量级运营管理基础平台，用于演示「认证鉴权 + 缓存 + 并发控制 + 消息队列 + 可观测性」的完整落地。

## 技术栈

| 分类 | 技术 |
|---|---|
| 语言 / 运行时 | Java 21（target 21） |
| 框架 | Spring Boot 4.0.10、Spring Security、Spring WebMvc |
| 持久层 | MyBatis（mybatis-spring-boot-starter 4.0.1）、MySQL 8 |
| 缓存 | Redis 7（Cache Aside、空值缓存、互斥锁、TTL 抖动、熔断降级） |
| 消息队列 | RabbitMQ 3.13（Topic Exchange、手动 ACK、重试、DLQ） |
| 认证 | JWT（jjwt 0.12.6，HS256，有效期 24h） |
| 可观测性 | Micrometer + Prometheus + Grafana、TraceId（MDC）、Logback 滚动日志 |

## 目录结构

```
src/main/java/com/fundops
├── common/        # 统一返回、异常处理、分页、TraceId、指标埋点
├── config/        # Security、Redis、启动数据初始化
├── fund/          # 基金模块：controller / service / mapper / entity
├── order/         # 订单模块：controller / service / mapper / enums / dto
│   └── messaging/ # RabbitMQ 配置、生产者、消费者、死信消费者
├── security/      # JwtService、JwtAuthenticationFilter、UserDetailsService
└── user/          # 用户与认证模块
```

## 环境准备

- JDK 21+
- MySQL 8（数据库 `fundops`，本地 3306）
- Docker Desktop（用于 Redis / RabbitMQ / Prometheus / Grafana）

### 1. 启动中间件

```bash
docker compose up -d
docker compose ps
```

| 容器 | 端口 | 说明 |
|---|---|---|
| fundops-redis | 6379 | 缓存 / 幂等 / 锁 / 限流 |
| fundops-rabbitmq | 5672 / 15672 | 订单事件，管理后台 fundops / fundops123 |
| fundops-prometheus | 9090 | 指标采集 |
| fundops-grafana | 3000 | 仪表盘，admin / admin123 |

### 2. 配置本地参数

`src/main/resources/application-dev.yaml` 已被 `.gitignore` 排除（含数据库密码与 JWT 密钥），克隆后需自行创建：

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
    secret: <至少 32 字节的随机字符串>
    expiration-hours: 24
```

### 3. 建表与启动

执行 [docs/database-design.md](docs/database-design.md) 中的表结构后：

```bash
.\mvnw.cmd spring-boot:run
```

启动后 `DataInitializer` 会为 `zhangsan / lisi / wangwu` 初始化默认密码 `123456`，并确保管理员账号 `winj` 存在（默认密码 `123456`，角色ADMIN）

## 接口列表

统一返回结构：`{"code":200,"message":"success","data":...}`

| 方法 | 路径 | 权限 | 说明 |
|---|---|---|---|
| POST | `/api/auth/login` | 公开 | 登录，返回 JWT |
| GET | `/api/funds` | 登录 | 基金列表（走缓存） |
| GET | `/api/funds/{id}` | 登录 | 基金详情（走缓存） |
| GET | `/api/funds/type?type=` | 登录 | 按类型查询 |
| GET | `/api/funds/page?page=&size=` | 登录 | 基金分页 |
| POST | `/api/orders` | USER/ADMIN | 创建申购订单（限流 + 幂等） |
| GET | `/api/orders?page=&size=` | USER/ADMIN | 我的订单分页 |
| GET | `/api/orders/{orderNo}` | USER/ADMIN | 订单详情（本人或管理员） |
| GET | `/api/users/{id}` | 登录 | 用户详情 |
| GET | `/api/users/search?username=` | 登录 | 用户名模糊查询 |

登录示例：

```bash
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d "{\"username\":\"zhangsan\",\"password\":\"123456\"}"
```

下单示例（`idempotencyKey` 由客户端生成，重试时必须复用）：

```bash
curl -X POST http://localhost:8080/api/orders \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer <token>" \
  -d "{\"fundId\":1,\"amount\":1000.00,\"idempotencyKey\":\"order-20261203-001\"}"
```

## 监控入口

| 入口 | 地址 |
|---|---|
| 健康检查 | http://localhost:8080/actuator/health |
| Prometheus 指标 | http://localhost:8080/actuator/prometheus |
| Prometheus | http://localhost:9090 |
| Grafana 仪表盘 | http://localhost:3000（FundOps Overview，uid: `fundops-overview`） |
| RabbitMQ 管理后台 | http://localhost:15672 |

日志：控制台 + `logs/fundops-lite.log`，格式含 TraceId；响应头 `X-Trace-Id` 可用于串联一次请求。

## 测试

```bash
.\mvnw.cmd test
```

覆盖：JWT 签发/解析、TraceId 过滤器、订单状态机、Spring 上下文、认证链路集成测试（`AuthIntegrationTest` 需要本地 MySQL / Redis / RabbitMQ 已启动，且存在 `zhangsan / 123456`）。

## 已知局限

- 申购为模拟流程，不接真实基金交易系统，无资金扣减。
- 消息发送在事务提交后执行，发送失败由补偿任务兜底：每 60s 扫描超过 2 分钟仍为 PENDING 的订单重新投递，最多补偿 3 次，仍失败则置为 FAILED。
- 死信消息落库到 `order_event_dead_letter` 供人工处理；MQ 消费线程不经过 HTTP 过滤器，因此日志中没有 TraceId。
- 分布式锁基于单机 Redis，限流为单机固定窗口，未做集群级精确控制。
- 未提供前端页面，通过 Postman / curl 或 Swagger 类工具调试。
