import request from './request'
import type { HealthInfo } from '@/types'

// GET /actuator/health  后端公开端点，返回各组件健康状态
export function getHealth(): Promise<HealthInfo> {
  return request.get('/actuator/health')
}
