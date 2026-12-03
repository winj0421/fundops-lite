import request from './request'
import type { FundInfo, PageResult } from '@/types'

// GET /api/funds  全部基金列表（走缓存）
export function getAllFunds(): Promise<FundInfo[]> {
  return request.get('/api/funds')
}

// GET /api/funds/page?page=&size=
export function getFundsByPage(page: number, size: number): Promise<PageResult<FundInfo>> {
  return request.get('/api/funds/page', { params: { page, size } })
}
