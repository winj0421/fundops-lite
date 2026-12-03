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

// 订单 com.fundops.order.entity.FundOrder（status 为枚举字符串）
export interface FundOrder {
  id: number
  orderNo: string
  userId: number
  fundId: number
  amount: number
  status: string
  compensateCount: number
  idempotencyKey: string
  createTime: string
  updateTime: string
}

// 创建订单请求 com.fundops.order.dto.CreateOrderRequest
export interface CreateOrderRequest {
  fundId: number
  amount: number
  idempotencyKey: string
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
