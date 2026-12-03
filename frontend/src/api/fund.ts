import request from './request'
import type { FundInfo, PageResult } from '@/types'

// GET /api/funds  全部基金列表
export function getAllFunds(): Promise<FundInfo[]> {
  return request.get('/api/funds')
}

// GET /api/funds/page?page=&size=  服务端分页（page>=1，size 1~100）
export function getFundsByPage(page: number, size: number): Promise<PageResult<FundInfo>> {
  return request.get('/api/funds/page', { params: { page, size } })
}

// GET /api/funds/{id}  基金详情（后端走 Redis 缓存）
export function getFundById(id: number): Promise<FundInfo> {
  return request.get(`/api/funds/${id}`)
}

// GET /api/funds/type?type=  按基金类型查询（返回全部匹配项，无分页）
export function getFundsByType(type: string): Promise<FundInfo[]> {
  return request.get('/api/funds/type', { params: { type } })
}
