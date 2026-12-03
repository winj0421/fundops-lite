<template>
  <div class="monitor">
    <div class="page-head">
      <div>
        <h2 class="page-title">系统监控</h2>
        <div class="page-sub">
          数据来源：Spring Boot Actuator / Micrometer 真实指标，不做模拟填充
        </div>
      </div>
      <div class="head-actions">
        <span class="last-update">最近成功更新：{{ lastSuccessText }}</span>
        <el-switch v-model="autoRefresh" active-text="自动刷新 30s" />
        <el-button type="primary" :loading="loading" @click="loadAll">手动刷新</el-button>
      </div>
    </div>

    <el-alert
      v-if="errorMsg"
      :title="errorMsg"
      type="warning"
      show-icon
      :closable="false"
      class="stale-alert"
    />

    <!-- 顶部：系统运行状态 -->
    <h3 class="section-title">系统运行状态</h3>
    <el-row :gutter="16" class="section-row">
      <el-col v-for="item in serviceCards" :key="item.key" :xs="12" :sm="8" :md="4">
        <el-card shadow="hover" class="status-card">
          <div class="status-name">{{ item.name }}</div>
          <div class="status-line">
            <el-tag :type="tagType(item.status)" size="large">{{ item.status }}</el-tag>
            <span class="status-cn">{{ STATUS_TEXT[item.status] }}</span>
          </div>
          <div class="status-detail">{{ item.detail }}</div>
          <div class="status-source">{{ item.source }}</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 中部：应用核心运行指标 -->
    <div class="section-head">
      <h3 class="section-title">应用核心运行指标</h3>
      <el-tag size="small" type="info" effect="plain">
        数据源 GET /actuator/prometheus
      </el-tag>
    </div>
    <el-row :gutter="16">
      <el-col v-for="card in metricCards" :key="card.label" :xs="24" :sm="12" :md="8">
        <el-card shadow="never" class="metric-card">
          <div class="metric-label">{{ card.label }}</div>
          <div class="metric-value">{{ card.value }}</div>
          <el-progress
            v-if="card.percent != null"
            :percentage="card.percent"
            :stroke-width="6"
            :show-text="false"
            :color="progressColor(card.percent)"
            class="metric-progress"
          />
          <div v-if="card.sub" class="metric-sub">{{ card.sub }}</div>
          <div class="metric-source">{{ card.source }}</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- 底部：监控系统入口 -->
    <h3 class="section-title">监控系统入口</h3>
    <el-row :gutter="16">
      <el-col v-for="link in EXTERNAL_LINKS" :key="link.key" :xs="24" :md="8">
        <el-card shadow="never" class="link-card">
          <div class="link-head">
            <el-icon><Link /></el-icon>
            <span>{{ link.label }}</span>
          </div>
          <div class="link-desc">{{ link.desc }}</div>
          <template v-if="link.url">
            <div class="link-url">{{ link.url }}</div>
            <a class="link-open" :href="link.url" target="_blank" rel="noopener noreferrer">
              新窗口打开
            </a>
          </template>
          <div v-else class="link-empty">未配置地址</div>
        </el-card>
      </el-col>
    </el-row>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { getMonitorHealth, getMonitorMetrics, probeGrafana, probePrometheus, EXTERNAL_LINKS } from '@/api/monitor'
import type {
  HealthComponent,
  HealthInfo,
  MonitorMetrics,
  MonitorStatus,
  ServiceProbe
} from '@/types'

const STATUS_TEXT: Record<MonitorStatus, string> = {
  UP: '正常',
  DOWN: '异常',
  UNKNOWN: '无法确认',
  UNAVAILABLE: '服务不可访问或未配置'
}

const health = ref<HealthInfo | null>(null)
const healthLoaded = ref(false)
const metrics = ref<MonitorMetrics | null>(null)
const prometheus = ref<ServiceProbe | null>(null)
const grafana = ref<ServiceProbe | null>(null)
const lastSuccessAt = ref<Date | null>(null)
const errorMsg = ref('')
const loading = ref(false)
const autoRefresh = ref(true)

let timer: number | null = null
let inFlight = false

const lastSuccessText = computed(() =>
  lastSuccessAt.value
    ? lastSuccessAt.value.toLocaleString('zh-CN', { hour12: false })
    : '暂无'
)

function componentStatus(status?: string): MonitorStatus {
  if (status === 'UP') return 'UP'
  if (status === 'DOWN' || status === 'OUT_OF_SERVICE') return 'DOWN'
  return 'UNKNOWN'
}

function componentDetail(comp?: HealthComponent): string {
  if (!comp) return 'Actuator 未返回该组件，无法确认'
  const details = comp.details || {}
  const parts = Object.entries(details)
    .slice(0, 2)
    .map(([key, value]) => `${key}=${String(value)}`)
  return parts.length ? parts.join(' · ') : `status=${comp.status}`
}

interface ServiceCardItem {
  key: string
  name: string
  status: MonitorStatus
  detail: string
  source: string
}

const serviceCards = computed<ServiceCardItem[]>(() => {
  const h = health.value
  const noHealth = !healthLoaded.value
  return [
    {
      key: 'app',
      name: 'FundOps Lite 应用',
      status: noHealth ? 'UNKNOWN' : componentStatus(h?.status),
      detail: noHealth ? '健康检查未获取，无法确认' : `整体状态：${h?.status ?? '未知'}`,
      source: 'GET /actuator/health'
    },
    {
      key: 'mysql',
      name: 'MySQL 数据库',
      status: noHealth ? 'UNKNOWN' : componentStatus(h?.components?.db?.status),
      detail: noHealth ? '健康检查未获取，无法确认' : componentDetail(h?.components?.db),
      source: 'health.components.db'
    },
    {
      key: 'redis',
      name: 'Redis',
      status: noHealth ? 'UNKNOWN' : componentStatus(h?.components?.redis?.status),
      detail: noHealth ? '健康检查未获取，无法确认' : componentDetail(h?.components?.redis),
      source: 'health.components.redis'
    },
    {
      key: 'rabbit',
      name: 'RabbitMQ',
      status: noHealth ? 'UNKNOWN' : componentStatus(h?.components?.rabbit?.status),
      detail: noHealth ? '健康检查未获取，无法确认' : componentDetail(h?.components?.rabbit),
      source: 'health.components.rabbit'
    },
    {
      key: 'prometheus',
      name: 'Prometheus',
      status: prometheus.value?.status ?? 'UNKNOWN',
      detail: prometheus.value?.detail ?? '探测中…',
      source: '/-/healthy + /api/v1/targets'
    },
    {
      key: 'grafana',
      name: 'Grafana',
      status: grafana.value?.status ?? 'UNKNOWN',
      detail: grafana.value?.detail ?? '探测中…',
      source: 'GET /api/health'
    }
  ]
})

interface MetricCardItem {
  label: string
  value: string
  sub?: string
  source: string
  percent?: number | null
}

const metricCards = computed<MetricCardItem[]>(() => {
  const m = metrics.value
  return [
    {
      label: 'JVM Heap 已用 / 最大',
      value: m ? `${fmtBytes(m.heapUsed)} / ${fmtBytes(m.heapMax)}` : '暂无数据',
      sub: m?.heapUsage != null ? `堆内存使用率 ${fmtPercent(m.heapUsage)}` : '使用率暂无数据',
      percent: m?.heapUsage != null ? Number((m.heapUsage * 100).toFixed(1)) : null,
      source: 'jvm_memory_used_bytes / max_bytes（瞬时值）'
    },
    {
      label: 'JVM 线程数',
      value: fmtNum(m?.threads, '个'),
      source: 'jvm_threads_live_threads（瞬时值）'
    },
    {
      label: '进程 CPU 使用率',
      value: m?.processCpuUsage != null ? `${(m.processCpuUsage * 100).toFixed(2)} %` : '暂无数据',
      source: 'process_cpu_usage（瞬时值，占单核比例）'
    },
    {
      label: 'GC 暂停次数（累计）',
      value: fmtNum(m?.gcCount, '次'),
      source: 'jvm_gc_pause_seconds_count（进程启动以来累计）'
    },
    {
      label: 'GC 暂停总耗时（累计）',
      value: fmtMs(m?.gcTimeMs),
      source: 'jvm_gc_pause_seconds_sum（进程启动以来累计）'
    },
    {
      label: 'HTTP 请求总量（累计）',
      value: fmtNum(m?.httpTotal, '次'),
      source: 'http_server_requests_seconds_count（进程启动以来累计）'
    },
    {
      label: 'HTTP 错误请求（累计）',
      value: fmtNum(m?.httpErrors, '次'),
      sub: '包含 4xx / 5xx 响应',
      source: 'http_server_requests_seconds_count{outcome=4xx/5xx}'
    },
    {
      label: 'HTTP 平均响应时间（累计）',
      value: fmtMs(m?.httpAvgMs),
      source: 'sum(duration) / sum(count)（累计平均，非实时 QPS）'
    },
    {
      label: '进程运行时长',
      value: fmtDuration(m?.uptimeSeconds),
      source: 'process_uptime_seconds（进程启动以来累计）'
    }
  ]
})

function tagType(status: MonitorStatus): 'success' | 'danger' | 'warning' | 'info' {
  if (status === 'UP') return 'success'
  if (status === 'DOWN') return 'danger'
  if (status === 'UNAVAILABLE') return 'warning'
  return 'info'
}

function progressColor(percent: number): string {
  if (percent >= 90) return '#ef4444'
  if (percent >= 75) return '#f59e0b'
  return '#2563eb'
}

function fmtBytes(value: number | null | undefined): string {
  if (value == null) return '暂无数据'
  const units = ['B', 'KB', 'MB', 'GB', 'TB']
  let n = value
  let i = 0
  while (n >= 1024 && i < units.length - 1) {
    n /= 1024
    i++
  }
  return `${n.toFixed(i === 0 ? 0 : 1)} ${units[i]}`
}

function fmtNum(value: number | null | undefined, unit: string): string {
  return value == null ? '暂无数据' : `${Math.round(value).toLocaleString('zh-CN')} ${unit}`
}

function fmtMs(value: number | null | undefined): string {
  if (value == null) return '暂无数据'
  return value < 1000 ? `${value.toFixed(0)} ms` : `${(value / 1000).toFixed(2)} s`
}

function fmtPercent(value: number): string {
  return `${(value * 100).toFixed(1)} %`
}

function fmtDuration(seconds: number | null | undefined): string {
  if (seconds == null) return '暂无数据'
  const total = Math.floor(seconds)
  const days = Math.floor(total / 86400)
  const hours = Math.floor((total % 86400) / 3600)
  const minutes = Math.floor((total % 3600) / 60)
  const secs = total % 60
  if (days > 0) return `${days} 天 ${hours} 小时`
  if (hours > 0) return `${hours} 小时 ${minutes} 分`
  if (minutes > 0) return `${minutes} 分 ${secs} 秒`
  return `${secs} 秒`
}

async function loadAll() {
  if (inFlight) return
  inFlight = true
  loading.value = true

  const [healthRes, metricsRes, promRes, grafanaRes] = await Promise.allSettled([
    getMonitorHealth(),
    getMonitorMetrics(),
    probePrometheus(),
    probeGrafana()
  ])

  const failed: string[] = []
  if (healthRes.status === 'fulfilled') {
    health.value = healthRes.value
    healthLoaded.value = true
  } else {
    failed.push('健康检查')
  }
  if (metricsRes.status === 'fulfilled') {
    metrics.value = metricsRes.value
  } else {
    failed.push('运行指标')
  }
  if (promRes.status === 'fulfilled') prometheus.value = promRes.value
  if (grafanaRes.status === 'fulfilled') grafana.value = grafanaRes.value

  if (failed.length === 0) {
    lastSuccessAt.value = new Date()
    errorMsg.value = ''
  } else {
    // 保留上次成功数据，并明确标注为过期数据
    const suffix = lastSuccessAt.value
      ? `，当前展示 ${lastSuccessText.value} 的数据（已过期）`
      : '，暂无可用数据'
    errorMsg.value = `${failed.join('、')}获取失败${suffix}`
  }

  loading.value = false
  inFlight = false
}

function stopTimer() {
  if (timer !== null) {
    window.clearInterval(timer)
    timer = null
  }
}

function syncTimer() {
  stopTimer()
  if (!autoRefresh.value) return
  timer = window.setInterval(() => {
    // 页面不可见时暂停轮询，避免无效请求
    if (document.visibilityState === 'hidden') return
    loadAll()
  }, 30000)
}

watch(autoRefresh, syncTimer)

onMounted(() => {
  loadAll()
  syncTimer()
})

onUnmounted(() => {
  stopTimer()
})
</script>

<style scoped lang="scss">
.page-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
  flex-wrap: wrap;
}
.page-title {
  margin: 0;
  font-size: 20px;
  font-weight: 600;
  color: #1f2d3d;
}
.page-sub {
  margin-top: 6px;
  font-size: 12px;
  color: #909399;
}
.head-actions {
  display: flex;
  align-items: center;
  gap: 14px;
}
.last-update {
  font-size: 12px;
  color: #606266;
}
.stale-alert {
  margin-bottom: 16px;
}
.section-title {
  margin: 0 0 12px;
  font-size: 15px;
  font-weight: 600;
  color: #1f2d3d;
}
.section-head {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 8px;
  margin-bottom: 12px;
}
.section-head .section-title {
  margin: 0;
}
.section-row {
  margin-bottom: 4px;
}
.status-card {
  border-radius: 8px;
  margin-bottom: 16px;
  height: 152px;
}
.status-name {
  font-size: 14px;
  font-weight: 600;
  color: #1f2d3d;
  margin-bottom: 10px;
}
.status-line {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.status-cn {
  font-size: 12px;
  color: #606266;
}
.status-detail {
  font-size: 12px;
  color: #606266;
  line-height: 1.5;
  min-height: 34px;
  word-break: break-all;
}
.status-source {
  margin-top: 6px;
  font-size: 11px;
  color: #c0c4cc;
  word-break: break-all;
}
.metric-card {
  border-radius: 8px;
  margin-bottom: 16px;
  height: 148px;
}
.metric-label {
  font-size: 13px;
  color: #909399;
  margin-bottom: 8px;
}
.metric-value {
  font-size: 22px;
  font-weight: 600;
  color: #1f2d3d;
  line-height: 1.3;
  word-break: break-all;
}
.metric-progress {
  margin-top: 10px;
}
.metric-sub {
  margin-top: 6px;
  font-size: 12px;
  color: #606266;
}
.metric-source {
  margin-top: 6px;
  font-size: 11px;
  color: #c0c4cc;
  word-break: break-all;
}
.link-card {
  border-radius: 8px;
  margin-bottom: 16px;
}
.link-head {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2d3d;
}
.link-desc {
  margin-top: 8px;
  font-size: 12px;
  color: #909399;
}
.link-url {
  margin-top: 10px;
  font-size: 12px;
  color: #2563eb;
  word-break: break-all;
}
.link-open {
  display: inline-block;
  margin-top: 10px;
  font-size: 13px;
  color: #2563eb;
  text-decoration: none;
}
.link-open:hover {
  text-decoration: underline;
}
.link-empty {
  margin-top: 10px;
  font-size: 13px;
  color: #c0c4cc;
}
</style>
