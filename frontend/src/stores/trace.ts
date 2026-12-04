import { defineStore } from 'pinia'

// 最近一次 HTTP 响应返回的 Trace ID，由 axios 响应拦截器统一写入
// 不存储 JWT / 密码 / 完整请求头等敏感信息
export const useTraceStore = defineStore('trace', {
  state: () => ({
    latestTraceId: '' as string,
    lastUpdatedAt: 0 as number
  }),
  actions: {
    setTraceId(id?: string | null) {
      // 响应头可能缺失或为空，此时不覆盖为假值
      if (!id) return
      this.latestTraceId = id
      this.lastUpdatedAt = Date.now()
    },
    clear() {
      this.latestTraceId = ''
      this.lastUpdatedAt = 0
    }
  }
})
