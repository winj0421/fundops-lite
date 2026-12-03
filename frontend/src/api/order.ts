import request from './request'
import type { CreateOrderRequest, FundOrder, PageResult } from '@/types'

// GET /api/orders?page=&size=  当前用户订单分页
export function getMyOrders(page: number, size: number): Promise<PageResult<FundOrder>> {
  return request.get('/api/orders', { params: { page, size } })
}

// POST /api/orders  创建申购订单（幂等键由前端传入）
export function createOrder(payload: CreateOrderRequest): Promise<FundOrder> {
  return request.post('/api/orders', payload)
}

// GET /api/orders/{orderNo}  订单详情（后端校验归属：本人或 ADMIN）
export function getOrderByNo(orderNo: string): Promise<FundOrder> {
  return request.get(`/api/orders/${encodeURIComponent(orderNo)}`)
}
