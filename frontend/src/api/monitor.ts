import axios from 'axios'
import request from './request'
import type {
  AlertItem,
  AlertRule,
  ChartPoint,
  ChartSeries,
  HealthInfo,
  MonitorMetrics,
  MonitorPolicy,
  MonitorRange,
  PromMatrixSample,
  RabbitMonitorData,
  ServiceProbe
} from '@/types'

// 外部监控入口：地址来自环境变量或本地默认值，不包含任何用户名/密码/Token
const env = import.meta.env as Record<string, string | undefined>
export interface ExternalLink {
  key: string
  label: string
  url: string
  desc: string
}
export const EXTERNAL_LINKS: ExternalLink[] = [
  {
    key: 'grafana',
    label: 'Grafana Dashboard',
    url: env.VITE_GRAFANA_URL ?? 'http://localhost:3000/d/fundops-overview',
    desc: 'FundOps Lite 总览仪表盘（外部系统，新窗口打开）'
  },
  {
    key: 'prometheus',
    label: 'Prometheus',
    url: env.VITE_PROMETHEUS_URL ?? 'http://localhost:9090',
    desc: '指标采集与查询（外部系统，新窗口打开）'
  },
  {
    key: 'rabbitmq',
    label: 'RabbitMQ Management',
    url: env.VITE_RABBITMQ_MGMT_URL ?? 'http://localhost:15672',
    desc: '消息队列管理后台（外部系统，新窗口打开）'
  }
]

// 无拦截器的原始实例：仅用于外部监控服务探测，避免业务响应结构干扰
const raw = axios.create({ baseURL: '/', timeout: 5000 })

// 读取健康检查：组件异常时 Actuator 会返回 HTTP 503，仍带完整组件状态，
// 因此这里接收 2xx~5xx 响应体，区分「组件 DOWN」与「接口不可达」。
export async function getMonitorHealth(): Promise<HealthInfo> {
  const res = await raw.get('/actuator/health', {
    timeout: 6000,
    validateStatus: (status) => status >= 200 && status < 600
  })
  const data = res.data as HealthInfo | undefined
  if (!data || typeof data !== 'object' || !data.status) {
    throw new Error('健康检查返回结构异常')
  }
  return data
}

// 后端 Actuator 暴露的 Prometheus 文本指标（公开端点）→ 解析为页面指标
export async function getMonitorMetrics(): Promise<MonitorMetrics> {
  const text = await request.get('/actuator/prometheus', { responseType: 'text' })
  return parsePrometheusMetrics(String(text ?? ''))
}

// 探测 Prometheus 服务与 fundops-lite 采集目标（开发环境经 /prometheus 代理）
export async function probePrometheus(): Promise<ServiceProbe> {
  try {
    const res = await raw.get('/prometheus/-/healthy', { responseType: 'text', timeout: 4000 })
    const body = typeof res.data === 'string' ? res.data : ''
    // 防止静态服务器把未知路径回退成 HTML 造成误判为 UP
    if (res.status !== 200 || !body.includes('Healthy')) {
      return { status: 'DOWN', detail: '健康检查返回异常内容' }
    }
  } catch {
    return { status: 'UNAVAILABLE', detail: '外部服务不可达或未配置（/prometheus 代理）' }
  }

  try {
    const res = await raw.get('/prometheus/api/v1/targets?state=active', { timeout: 4000 })
    const data = res.data as {
      data?: {
        activeTargets?: Array<{
          labels?: Record<string, string>
          health?: string
          lastScrape?: string
        }>
      }
    }
    const target = data?.data?.activeTargets?.find(
      (t) => t.labels?.job === 'fundops-lite' || t.labels?.application === 'fundops-lite'
    )
    if (!target) {
      return { status: 'UP', detail: '服务正常，但未找到 fundops-lite 采集目标' }
    }
    const targetHealth = String(target.health || 'unknown').toUpperCase()
    const scrapeTime = target.lastScrape
      ? new Date(target.lastScrape).toLocaleTimeString('zh-CN', { hour12: false })
      : '—'
    return {
      status: targetHealth === 'UP' ? 'UP' : 'DOWN',
      detail: `采集目标 fundops-lite：${targetHealth}，最近抓取 ${scrapeTime}`
    }
  } catch {
    return { status: 'UP', detail: '服务正常，采集目标状态获取失败' }
  }
}

// 探测 Grafana 服务（开发环境经 /grafana 代理，不携带任何凭据）
export async function probeGrafana(): Promise<ServiceProbe> {
  try {
    const res = await raw.get('/grafana/api/health', { timeout: 4000 })
    const data = res.data as { database?: string; version?: string } | string
    if (typeof data !== 'object' || !data || data.database !== 'ok') {
      return { status: 'DOWN', detail: '健康检查返回异常（数据库状态非 ok）' }
    }
    return {
      status: 'UP',
      detail: `Grafana ${data.version ?? ''} · /api/health`.trim()
    }
  } catch {
    return { status: 'UNAVAILABLE', detail: '外部服务不可达或未配置（/grafana 代理）' }
  }
}

interface PromSample {
  name: string
  value: number
  labels: Record<string, string>
}

function parseLabels(rawLabels: string): Record<string, string> {
  const labels: Record<string, string> = {}
  const re = /([a-zA-Z_][a-zA-Z0-9_]*)="((?:[^"\\]|\\.)*)"/g
  let m: RegExpExecArray | null
  while ((m = re.exec(rawLabels)) !== null) {
    labels[m[1]] = m[2].replace(/\\/g, '')
  }
  return labels
}

// 解析 Prometheus 文本格式（仅取页面所需指标，NaN/Inf 样本丢弃）
export function parsePrometheusMetrics(text: string): MonitorMetrics {
  const samples: PromSample[] = []
  for (const rawLine of text.split('\n')) {
    const line = rawLine.trim()
    if (!line || line.startsWith('#')) continue
    const m = line.match(/^([a-zA-Z_:][a-zA-Z0-9_:]*)(?:\{([^}]*)\})?\s+(\S+)/)
    if (!m) continue
    const value = Number(m[3])
    if (!Number.isFinite(value)) continue
    samples.push({ name: m[1], value, labels: parseLabels(m[2] || '') })
  }

  const sum = (predicate: (s: PromSample) => boolean): number | null => {
    let total = 0
    let count = 0
    for (const s of samples) {
      if (predicate(s)) {
        total += s.value
        count++
      }
    }
    return count > 0 ? total : null
  }
  const first = (name: string): number | null => {
    const sample = samples.find((s) => s.name === name)
    return sample ? sample.value : null
  }

  const heapUsed = sum((s) => s.name === 'jvm_memory_used_bytes' && s.labels.area === 'heap')
  const heapMax = sum(
    (s) => s.name === 'jvm_memory_max_bytes' && s.labels.area === 'heap' && s.value > 0
  )
  const gcTime = sum((s) => s.name === 'jvm_gc_pause_seconds_sum')
  const httpTotal = sum((s) => s.name === 'http_server_requests_seconds_count')
  const httpErrors = sum(
    (s) =>
      s.name === 'http_server_requests_seconds_count' &&
      (s.labels.outcome === 'CLIENT_ERROR' || s.labels.outcome === 'SERVER_ERROR')
  )
  const httpDuration = sum((s) => s.name === 'http_server_requests_seconds_sum')

  return {
    heapUsed,
    heapMax,
    heapUsage: heapUsed != null && heapMax && heapMax > 0 ? heapUsed / heapMax : null,
    threads: first('jvm_threads_live_threads'),
    gcCount: sum((s) => s.name === 'jvm_gc_pause_seconds_count'),
    gcTimeMs: gcTime == null ? null : gcTime * 1000,
    processCpuUsage: first('process_cpu_usage'),
    uptimeSeconds: first('process_uptime_seconds'),
    httpTotal,
    httpErrors,
    httpAvgMs:
      httpTotal != null && httpTotal > 0 && httpDuration != null
        ? (httpDuration / httpTotal) * 1000
        : null
  }
}

// ================================================================
// Part 3B：ADMIN 受控时间序列接口（走 Spring Boot 后端代理 Prometheus）
// 这些接口都带 JWT，无需前端直连 Prometheus
// ================================================================

/** 把后端返回的 Prometheus matrix result 扁平成 { seriesKey: [[timeMs, value]...] } */
export function flattenMatrix(
  data: unknown
): Record<string, ChartPoint[]> {
  const out: Record<string, ChartPoint[]> = {}
  if (!data || typeof data !== 'object') return out
  const result = (data as { result?: PromMatrixSample[] }).result
  if (!Array.isArray(result)) return out
  for (const series of result) {
    const name = labelFallback(series.metric)
    const pts: ChartPoint[] = []
    for (const pt of series.values || []) {
      const timeMs = Math.floor(Number(pt[0]) * 1000)
      const v = Number(pt[1])
      if (!Number.isFinite(v)) pts.push([timeMs, null])
      else pts.push([timeMs, v])
    }
    out[name] = pts
  }
  return out
}

function labelFallback(metric: Record<string, string>): string {
  if (metric.uri) return metric.uri
  if (metric.db_operation) return metric.db_operation
  if (metric.outcome) return metric.outcome
  if (metric.method && metric.status) return `${metric.method} ${metric.status}`
  const label = metric.application || metric.name || 'series'
  return label
}

/** 把多个扁平化矩阵合并成 ECharts series（共享时间轴） */
export function toEChartsSeries(
  flat: Record<string, ChartPoint[]>,
  nameHint?: (key: string) => string
): ChartSeries[] {
  return Object.entries(flat).map(([key, pts]) => ({
    name: nameHint ? nameHint(key) : key,
    data: pts
  }))
}

/**
 * 把 Prometheus step-based 时间序列对齐到统一时间轴，
 * 并对缺失的 step 补 null（避免前端直接连线穿越 gap）。
 */
export function alignOnCommonAxis(
  flat: Record<string, ChartPoint[]>
): ChartSeries[] {
  // 收集所有时间点，取并集
  const allTimes = new Set<number>()
  for (const pts of Object.values(flat)) {
    for (const p of pts) allTimes.add(p[0])
  }
  const sortedTimes = Array.from(allTimes).sort((a, b) => a - b)
  if (sortedTimes.length === 0) return []

  return Object.entries(flat).map(([key, pts]) => {
    const map = new Map<number, number | null>(pts.map((p) => [p[0], p[1]]))
    const aligned: ChartPoint[] = sortedTimes.map((t) => [t, map.get(t) ?? null])
    return { name: key, data: aligned }
  })
}

// ---------- API callers ----------

export async function fetchMonitorPolicy(): Promise<MonitorPolicy> {
  return request.get('/api/admin/monitor/policy') as unknown as MonitorPolicy
}

async function fetchSeriesBody(range: MonitorRange, endpoint: string) {
  return (await request.get(endpoint, {
    params: { range }
  })) as unknown as Record<string, unknown>
}

async function transformSeries(
  range: MonitorRange,
  endpoint: string
): Promise<Record<string, ChartSeries[]>> {
  const body = await fetchSeriesBody(range, endpoint)
  const out: Record<string, ChartSeries[]> = {}
  for (const key of Object.keys(body)) {
    if (key === 'range' || key === 'generatedAt') continue
    out[key] = toEChartsSeries(flattenMatrix(body[key]))
  }
  return out
}

export async function fetchHttpSeries(range: MonitorRange) {
  return transformSeries(range, '/api/admin/monitor/http')
}

export async function fetchJvmSeries(range: MonitorRange) {
  return transformSeries(range, '/api/admin/monitor/jvm')
}

export async function fetchRedisSeries(range: MonitorRange) {
  return transformSeries(range, '/api/admin/monitor/redis')
}

export async function fetchRabbitQueue(): Promise<RabbitMonitorData> {
  return request.get('/api/admin/monitor/rabbitmq') as unknown as RabbitMonitorData
}

// ================================================================
// Part 3C C3：告警中心 API（两个只读接口，ADMIN 专属）
// 不直接访问 Alertmanager / Prometheus，统一走后端代理
// ================================================================

export async function fetchAlerts(): Promise<AlertItem[]> {
  return request.get('/api/admin/monitor/alerts') as unknown as AlertItem[]
}

export async function fetchAlertRules(): Promise<AlertRule[]> {
  return request.get('/api/admin/monitor/alerts/rules') as unknown as AlertRule[]
}
