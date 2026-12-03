import request from './request'
import type { FundOrder, PageResult } from '@/types'

// GET /api/orders?page=&size=  当前用户订单分页
export function getMyOrders(page: number, size: number): Promise<PageResult<FundOrder>> {
  return request.get('/api/orders', { params: { page, size } })
}
