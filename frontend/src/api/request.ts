import axios, { type AxiosInstance, type InternalAxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { getToken, clearAuth } from '@/utils/storage'
import { useTraceStore } from '@/stores/trace'

// 统一请求实例：开发环境走 vite 代理（/api、/actuator → localhost:8080）
const service: AxiosInstance = axios.create({
  baseURL: '/',
  timeout: 15000
})

// 从响应头读取后端返回的 Trace ID，写入全局 store 供监控页展示
function captureTraceId(headers?: Record<string, string>) {
  if (!headers) return
  const traceId = headers['x-trace-id'] || headers['X-Trace-Id']
  if (traceId) {
    useTraceStore().setTraceId(traceId)
  }
}

// 请求拦截：自动携带 JWT
service.interceptors.request.use(
  (config: InternalAxiosRequestConfig) => {
    const token = getToken()
    if (token) {
      config.headers.Authorization = `Bearer ${token}`
    }
    return config
  },
  (error) => Promise.reject(error)
)

// 响应拦截：区分业务接口（Result 结构）与 Actuator 原始结构
service.interceptors.response.use(
  (response) => {
    captureTraceId(response.headers as Record<string, string>)
    const url = response.config.url || ''
    // Actuator 端点（健康检查/指标）不走 Result 统一结构，直接返回原始数据
    if (url.startsWith('/actuator')) {
      return response.data
    }
    const body = response.data
    // 后端统一返回 { code, message, data }，code !== 200 视为业务失败
    if (body && typeof body === 'object' && 'code' in body && body.code !== 200) {
      ElMessage.error(body.message || '请求失败')
      return Promise.reject(body)
    }
    return body ? body.data : body
  },
  (error) => {
    // 失败响应也可能携带 Trace ID（如 4xx/5xx 的异常请求）
    captureTraceId(error.response?.headers as Record<string, string> | undefined)
    const status = error.response?.status
    const url = error.config?.url || ''
    const backendMsg = error.response?.data?.message
    const isLoginRequest = url.includes('/api/auth/login')

    if (status === 401) {
      if (isLoginRequest) {
        // 登录接口的 401 = 凭据错误：展示后端具体文案，不清状态、不跳转
        ElMessage.error(backendMsg || '用户名或密码错误')
      } else {
        // 其他 401 = 登录失效：清 token 并跳登录页（hash 路由）
        clearAuth()
        ElMessage.error(backendMsg || '登录已失效，请重新登录')
        window.location.hash = '#/login'
      }
    } else if (status === 403) {
      // 登录接口的 403 通常是账号停用；其余是权限不足，均优先展示后端文案
      ElMessage.error(backendMsg || (isLoginRequest ? '账号已停用' : '无权限访问该资源'))
    } else {
      ElMessage.error(backendMsg || error.message || '网络异常')
    }
    return Promise.reject(error)
  }
)

export default service

