import request from './request'
import type { UserInfo, PageResult } from '@/types'

// 后端 /api/users 返回 UserVO（已剔除 password），
// 这里统一做一次字段映射，保持前端 UserInfo 类型安全。
type RawUser = Record<string, unknown>

function toSafeUser(raw: RawUser): UserInfo {
  return {
    id: Number(raw.id),
    username: String(raw.username ?? ''),
    realName: (raw.realName as string) ?? null,
    role: String(raw.role ?? ''),
    status: Number(raw.status ?? 0),
    phone: (raw.phone as string) ?? null,
    createTime: String(raw.createTime ?? '')
  }
}

// GET /api/users  分页查询用户列表
// keyword 为空时返回全部用户；否则按用户名 / 真实姓名 / 手机号 模糊匹配
export async function pageUsers(
  keyword: string,
  page: number,
  size: number
): Promise<PageResult<UserInfo>> {
  const params: Record<string, unknown> = { page, size }
  const kw = (keyword ?? '').trim()
  if (kw) params.keyword = kw

  const raw = await request.get<never, PageResult<RawUser>>('/api/users', { params })
  const records = (raw?.records ?? []).map(toSafeUser)
  return {
    page: raw?.page ?? page,
    size: raw?.size ?? size,
    total: raw?.total ?? 0,
    totalPages: raw?.totalPages ?? 0,
    records
  }
}

// GET /api/users/{id}  按用户 ID 查询
export async function getUserById(id: number): Promise<UserInfo> {
  const raw = await request.get<never, RawUser>(`/api/users/${id}`)
  return toSafeUser(raw)
}
