import request from './request'
import type { LoginRequest, LoginResponse } from '@/types'

// POST /api/auth/login
export function login(data: LoginRequest): Promise<LoginResponse> {
  return request.post('/api/auth/login', data)
}
