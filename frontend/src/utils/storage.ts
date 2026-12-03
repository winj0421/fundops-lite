// 本地存储工具：仅存 token / 用户名 / 角色，不存密码与 JWT Secret
const TOKEN_KEY = 'fundops_token'
const USERNAME_KEY = 'fundops_username'
const ROLE_KEY = 'fundops_role'

export function getToken(): string {
  return localStorage.getItem(TOKEN_KEY) || ''
}
export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token)
}
export function removeToken(): void {
  localStorage.removeItem(TOKEN_KEY)
}

export function getUsername(): string {
  return localStorage.getItem(USERNAME_KEY) || ''
}
export function setUsername(name: string): void {
  localStorage.setItem(USERNAME_KEY, name)
}
export function getRole(): string {
  return localStorage.getItem(ROLE_KEY) || ''
}
export function setRole(role: string): void {
  localStorage.setItem(ROLE_KEY, role)
}

export function clearAuth(): void {
  removeToken()
  localStorage.removeItem(USERNAME_KEY)
  localStorage.removeItem(ROLE_KEY)
}
