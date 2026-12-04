// 与后端 com.fundops.common.Result 对齐的统一返回结构
export interface Result<T> {
  code: number
  message: string
  data: T
}

// 分页结构 com.fundops.common.PageResult
export interface PageResult<T> {
  page: number
  size: number
  total: number
  totalPages: number
  records: T[]
}

// 登录请求 com.fundops.user.dto.LoginRequest
export interface LoginRequest {
  username: string
  password: string
}

// 登录响应 com.fundops.user.dto.LoginResponse
export interface LoginResponse {
  token: string
  tokenType: string
  expiresIn: number
  username: string
  role: string
}

// 基金 com.fundops.fund.entity.FundInfo
export interface FundInfo {
  id: number
  fundCode: string
  fundName: string
  fundType: string
  nav: number
  status: number
  createTime: string
  updateTime: string
}

// 订单 com.fundops.order.dto.OrderResponse（对外 DTO，不含幂等键/补偿次数等内部字段）
export interface FundOrder {
  id: number
  orderNo: string
  userId: number
  fundId: number
  fundCode: string | null
  fundName: string | null
  amount: number
  status: string
  createTime: string
  updateTime: string
}

// 创建订单请求 com.fundops.order.dto.CreateOrderRequest
export interface CreateOrderRequest {
  fundId: number
  amount: number
  idempotencyKey: string
}

// 用户 com.fundops.user.entity.UserInfo
// 说明：后端接口当前仍返回 password 字段，前端在 api 层已剔除，此类型即安全视图，不含密码
export interface UserInfo {
  id: number
  username: string
  realName: string | null
  role: string
  status: number
  phone: string | null
  createTime: string
}

// 监控状态：UP 正常 / DOWN 异常 / UNKNOWN 无法确认 / UNAVAILABLE 服务不可访问或未配置
export type MonitorStatus = 'UP' | 'DOWN' | 'UNKNOWN' | 'UNAVAILABLE'

// 外部服务探测结果（Prometheus / Grafana）
export interface ServiceProbe {
  status: MonitorStatus
  detail: string
}

// 后端 /api/admin/monitor/* 返回的时间序列原始结构（Prometheus 兼容）
export interface PromMatrixSample {
  metric: Record<string, string>
  values: Array<[number, string]> // [epochSec, "string number"]
}

export interface PromMatrix {
  resultType: 'matrix'
  result: PromMatrixSample[]
}

// 时间序列点：前端 ECharts 消费格式 [time_ms, value]
export type ChartPoint = [number, number | null]

// 单条时间序列
export interface ChartSeries {
  name: string
  data: ChartPoint[]
}

// 图表区块（一个区块可含多个系列）
export interface ChartBlock {
  title: string
  unit: string
  hint: string
  series: ChartSeries[]
}

// 可选时间窗口
export type MonitorRange = '15m' | '1h' | '6h'

// 队列级 RabbitMQ 数据（来自 Management API）
export interface RabbitQueue {
  name: string
  vhost: string
  state: string
  durable: boolean
  consumers: number
  messages_ready: number
  messages_unacknowledged: number
  messages: number
  memory_bytes: number
  message_stats?: {
    ack?: number
    deliver?: number
    publish?: number
  }
}

// 后端 /api/admin/monitor/rabbitmq 响应
export interface RabbitMonitorData {
  generatedAt: string
  queues: RabbitQueue[]
  amqp_connections?: unknown
}

// 后端 capability 响应
export interface MonitorPolicy {
  rangeOptions: MonitorRange[]
  prometheusUrl: string
  httpHistogramEnabled: boolean
  redis: {
    infoMetricsAvailable: boolean
    lettuceAvailable: boolean
    businessCacheHitMissAvailable: boolean
  }
  rabbitmq: {
    amqpCountersAvailable: boolean
    queueReadyUnackAvailable: boolean
  }
  generatedAt: string
}

// 核心运行指标：null 表示数据源无该项数据，不伪造为 0
export interface MonitorMetrics {
  heapUsed: number | null // 字节，瞬时值
  heapMax: number | null // 字节，瞬时值
  heapUsage: number | null // 0~1，瞬时值
  threads: number | null // 个，瞬时值
  gcCount: number | null // 次，进程启动以来累计
  gcTimeMs: number | null // 毫秒，进程启动以来累计
  processCpuUsage: number | null // 0~1，瞬时值
  uptimeSeconds: number | null // 秒，进程启动以来累计
  httpTotal: number | null // 次，进程启动以来累计
  httpErrors: number | null // 次（4xx/5xx），进程启动以来累计
  httpAvgMs: number | null // 毫秒，累计平均值
}

// Actuator /actuator/health 结构（仅取用到的字段）
export interface HealthComponent {
  status: string
  details?: Record<string, unknown>
}
export interface HealthInfo {
  status: string
  components: {
    db?: HealthComponent
    redis?: HealthComponent
    rabbit?: HealthComponent
    diskSpace?: HealthComponent
    ping?: HealthComponent
    [key: string]: HealthComponent | undefined
  }
}

// Part 3C C3：告警中心

/** Alertmanager 当前告警（后端 normalizeAlert 后的结构，保留 Alertmanager 原始 state 值） */
export interface AlertItem {
  alertname: string
  severity: string
  component: string
  /** Alertmanager 原始值: active / suppressed / unprocessed，不冒充 Prometheus 的 firing/pending */
  status: string
  startsAt: string
  summary: string
  description: string
  fingerprint: string
  /** Alertmanager 原始 labels 透传 */
  labels: Record<string, string>
}

/** Prometheus 已加载的告警规则（后端从 /api/v1/rules 实时读取） */
export interface AlertRule {
  name: string
  /** Prometheus 原始值: ok / firing / pending */
  state: string
  severity: string
  component: string
  expr: string
  /** 单位秒 */
  for: number
  summary: string
  description: string
}
