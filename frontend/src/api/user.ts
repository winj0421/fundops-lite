import request from './request'
import type { UserInfo } from '@/types'

// 后端 /api/users 目前直接返回 UserInfo 实体（含 password 哈希），
// 这里统一转成安全视图，确保密码字段不会进入页面状态。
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

// GET /api/users/search?username=  按用户名精确查询（后端为 = 匹配，非模糊）
export async function searchUsersByUsername(username: string): Promise<UserInfo[]> {
  const raw = await request.get<never, RawUser[]>('/api/users/search', {
    params: { username }
  })
  return (raw || []).map(toSafeUser)
}

// GET /api/users/{id}  按用户 ID 查询
export async function getUserById(id: number): Promise<UserInfo> {
  const raw = await request.get<never, RawUser>(`/api/users/${id}`)
  return toSafeUser(raw)
}
