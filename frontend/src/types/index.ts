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
