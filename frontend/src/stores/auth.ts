import { defineStore } from 'pinia'
import { login as apiLogin } from '@/api/auth'
import {
  getToken, setToken, removeToken,
  getUsername, setUsername,
  getRole, setRole, clearAuth
} from '@/utils/storage'
import type { LoginRequest } from '@/types'

// 登录状态：刷新页面后从 localStorage 恢复
export const useAuthStore = defineStore('auth', {
  state: () => ({
    token: getToken(),
    username: getUsername(),
    role: getRole()
  }),
  getters: {
    isLoggedIn: (state) => !!state.token
  },
  actions: {
    async login(payload: LoginRequest) {
      const data = await apiLogin(payload)
      this.token = data.token
      this.username = data.username
      this.role = data.role
      setToken(data.token)
      setUsername(data.username)
      setRole(data.role)
      return data
    },
    logout() {
      this.token = ''
      this.username = ''
      this.role = ''
      clearAuth()
      removeToken()
    }
  }
})
