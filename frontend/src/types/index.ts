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
