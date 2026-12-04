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

    <!-- Trace ID：最近一次 HTTP 响应返回的链路 ID，用于后端日志检索 -->
    <el-card shadow="never" class="trace-card">
      <div class="trace-head">
        <div class="trace-label">
          <el-icon><Connection /></el-icon>
          <span>最近请求 Trace ID</span>
        </div>
        <el-button size="small" type="primary" plain :disabled="!traceId" @click="copyTraceId">
          <el-icon><CopyDocument /></el-icon>
          复制
        </el-button>
      </div>
      <div class="trace-body">
        <code v-if="traceId" class="trace-id">{{ traceId }}</code>
        <span v-else class="trace-empty">暂无 Trace ID</span>
      </div>
      <div class="trace-foot">
        <span v-if="traceUpdatedText">更新于 {{ traceUpdatedText }}</span>
        <span>响应头 X-Trace-Id · 用于 grep 后端日志定位请求</span>
      </div>
    </el-card>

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

    <!-- Part 3B：时间窗口性能趋势（走后端 ADMIN 受控查询） -->
    <div class="section-head">
      <h3 class="section-title">性能趋势（Prometheus 时间序列）</h3>
      <div class="range-switch">
        <el-radio-group v-model="seriesRange" size="small">
          <el-radio-button value="15m">最近 15 分钟</el-radio-button>
          <el-radio-button value="1h">最近 1 小时</el-radio-button>
          <el-radio-button value="6h">最近 6 小时</el-radio-button>
        </el-radio-group>
        <el-tag size="small" type="info" effect="plain" class="range-source">
          数据源 GET /api/admin/monitor/*（后端白名单 PromQL，仅 ADMIN）
        </el-tag>
      </div>
    </div>

    <el-alert
      v-if="seriesError"
      :title="seriesError"
      type="warning"
      show-icon
      :closable="false"
      class="stale-alert"
    />

    <!-- HTTP 性能 -->
    <h4 class="chart-group-title">HTTP 性能</h4>
    <el-row :gutter="16">
      <el-col :xs="24" :sm="12" :md="8">
        <div class="chart-card">
          <div class="chart-title">请求速率（RPS）</div>
          <div class="chart-unit">次 / 秒</div>
          <div ref="chartHttpRps" class="chart-canvas"></div>
          <div class="chart-hint">rate(http_server_requests_seconds_count) · 窗口 {{ seriesRange }}</div>
        </div>
      </el-col>
      <el-col :xs="24" :sm="12" :md="8">
        <div class="chart-card">
          <div class="chart-title">错误率</div>
          <div class="chart-unit">百分比</div>
          <div ref="chartHttpError" class="chart-canvas"></div>
          <div class="chart-hint">(4xx+5xx / 总请求) 实时比率</div>
        </div>
      </el-col>
      <el-col :xs="24" :sm="12" :md="8">
        <div class="chart-card">
          <div class="chart-title">平均响应时间</div>
          <div class="chart-unit">毫秒 (ms)</div>
          <div ref="chartHttpAvg" class="chart-canvas"></div>
          <div class="chart-hint">sum(seconds_sum) / sum(seconds_count)</div>
        </div>
      </el-col>
    </el-row>
    <el-row :gutter="16" v-if="policy?.httpHistogramEnabled">
      <el-col :xs="24" :sm="12" :md="8">
        <div class="chart-card">
          <div class="chart-title">P95 / P99 延迟</div>
          <div class="chart-unit">毫秒 (ms)</div>
          <div ref="chartHttpP9599" class="chart-canvas"></div>
          <div class="chart-hint">histogram_quantile · 依赖 Micrometer histogram bucket</div>
        </div>
      </el-col>
    </el-row>
    <el-alert
      v-else
      title="HTTP histogram 未开启，P95 / P99 暂不可用。请在后端配置 management.metrics.distribution.percentiles-histogram.http.server.requests=true"
      type="info"
      show-icon
      :closable="false"
      class="histo-alert"
    />

    <!-- JVM 性能 -->
    <h4 class="chart-group-title">JVM 性能</h4>
    <el-row :gutter="16">
      <el-col :xs="24" :sm="12" :md="6">
        <div class="chart-card">
          <div class="chart-title">Heap 使用率</div>
          <div class="chart-unit">百分比</div>
          <div ref="chartJvmHeap" class="chart-canvas"></div>
          <div class="chart-hint">heap_used / heap_max × 100</div>
        </div>
      </el-col>
      <el-col :xs="24" :sm="12" :md="6">
        <div class="chart-card">
          <div class="chart-title">进程 CPU 使用率</div>
          <div class="chart-unit">百分比（单核）</div>
          <div ref="chartJvmCpu" class="chart-canvas"></div>
          <div class="chart-hint">process_cpu_usage × 100</div>
        </div>
      </el-col>
      <el-col :xs="24" :sm="12" :md="6">
        <div class="chart-card">
          <div class="chart-title">JVM 线程数</div>
          <div class="chart-unit">个</div>
          <div ref="chartJvmThreads" class="chart-canvas"></div>
          <div class="chart-hint">jvm_threads_live_threads（gauge）</div>
        </div>
      </el-col>
      <el-col :xs="24" :sm="12" :md="6">
        <div class="chart-card">
          <div class="chart-title">GC 活动（次数 / 秒）</div>
          <div class="chart-unit">次 / 秒</div>
          <div ref="chartJvmGc" class="chart-canvas"></div>
          <div class="chart-hint">rate(jvm_gc_pause_seconds_count)</div>
        </div>
      </el-col>
    </el-row>

    <!-- Redis -->
    <h4 class="chart-group-title">Redis</h4>
    <div class="section-note">
      Lettuce 命令速率来自 Spring Boot Redis 客户端内置埋点，应用实际调用 Redis 后自动出数据。
      业务缓存命中率依赖
      <code>MetricsService.cacheHit()</code> / <code>MetricsService.cacheMiss()</code>
      在订单等业务路径上的显式埋点——当前尚未接入，图表将保持空态，接入后自动生效。
      Redis INFO 级指标（内存/客户端/连接池/命中率）需额外部署 Redis Prometheus Exporter，不在本项目范围。
    </div>
    <el-row :gutter="16">
      <el-col :xs="24" :sm="12" :md="12">
        <div class="chart-card">
          <div class="chart-title">Lettuce 命令速率（按 operation）</div>
          <div class="chart-unit">次 / 秒</div>
          <div ref="chartRedisCmds" class="chart-canvas"></div>
          <div class="chart-hint">rate(lettuce_seconds_count{db_operation=~".+"}) · INFO 级指标（内存/客户端）需 Redis Exporter</div>
        </div>
      </el-col>
      <el-col :xs="24" :sm="12" :md="12">
        <div class="chart-card">
          <div class="chart-title">业务缓存命中率</div>
          <div class="chart-unit">百分比</div>
          <div ref="chartRedisHit" class="chart-canvas"></div>
          <div class="chart-hint">hit_total / (hit_total + miss_total) · 需业务埋点 fundops_cache_hit/miss_total</div>
        </div>
      </el-col>
    </el-row>

    <!-- RabbitMQ -->
    <h4 class="chart-group-title">RabbitMQ 队列快照</h4>
    <div class="rabbit-note">
      RabbitMQ Management HTTP API 返回瞬时快照（Ready / Unacked / Consumers），
      不提供时间序列；要做队列趋势需部署
      <a href="https://www.rabbitmq.com/prometheus.html" target="_blank" rel="noopener noreferrer">
        RabbitMQ Prometheus Exporter
      </a>
      。
    </div>
    <el-table
      :data="rabbitQueues"
      size="small"
      stripe
      v-loading="rabbitLoading"
      empty-text="队列未找到或 RabbitMQ Management 不可访问"
      class="rabbit-table"
    >
      <el-table-column prop="name" label="队列名" min-width="240" />
      <el-table-column prop="vhost" label="VHost" width="80" />
      <el-table-column prop="state" label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.state === 'running' ? 'success' : 'warning'" size="small">
            {{ row.state }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="messages_ready" label="Ready" width="100" />
      <el-table-column prop="messages_unacknowledged" label="Unacked" width="100" />
      <el-table-column prop="messages" label="总消息" width="100" />
      <el-table-column prop="consumers" label="消费者" width="90" />
      <el-table-column prop="memory_bytes" label="内存" width="120">
        <template #default="{ row }">
          {{ fmtBytes(row.memory_bytes) }}
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<script setup lang="ts">
import * as echarts from 'echarts/core'
import { LineChart } from 'echarts/charts'
import {
  GridComponent,
  LegendComponent,
  TooltipComponent,
  MarkPointComponent
} from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { useTraceStore } from '@/stores/trace'
import {
  EXTERNAL_LINKS,
  fetchHttpSeries,
  fetchJvmSeries,
  fetchMonitorPolicy,
  fetchRabbitQueue,
  fetchRedisSeries,
  getMonitorHealth,
  getMonitorMetrics,
  probeGrafana,
  probePrometheus
} from '@/api/monitor'
import type {
  ChartPoint,
  ChartSeries,
  HealthComponent,
  HealthInfo,
  MonitorMetrics,
  MonitorPolicy,
  MonitorRange,
  MonitorStatus,
  RabbitQueue,
  ServiceProbe
} from '@/types'

echarts.use([
  LineChart,
  GridComponent,
  LegendComponent,
  TooltipComponent,
  MarkPointComponent,
  CanvasRenderer
])

// 最近一次 HTTP 响应的 Trace ID（由 axios 拦截器统一写入 store）
const traceStore = useTraceStore()
const traceId = computed(() => traceStore.latestTraceId)
const traceUpdatedText = computed(() =>
  traceStore.lastUpdatedAt
    ? new Date(traceStore.lastUpdatedAt).toLocaleTimeString()
    : ''
)

async function copyTraceId() {
  if (!traceId.value) {
    ElMessage.warning('当前暂无 Trace ID，可先发起一次请求')
    return
  }
  try {
    await navigator.clipboard.writeText(traceId.value)
    ElMessage.success('Trace ID 已复制')
  } catch {
    // 降级：用临时 textarea 兼容非 HTTPS / 旧浏览器
    const ta = document.createElement('textarea')
    ta.value = traceId.value
    ta.style.position = 'fixed'
    ta.style.opacity = '0'
    document.body.appendChild(ta)
    ta.select()
    try {
      document.execCommand('copy')
      ElMessage.success('Trace ID 已复制')
    } catch {
      ElMessage.error('复制失败，请手动选中复制')
    }
    document.body.removeChild(ta)
  }
}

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

// ---------- Part 3B 时间序列状态 ----------
const seriesRange = ref<MonitorRange>('15m')
const policy = ref<MonitorPolicy | null>(null)
const seriesError = ref('')
const httpSeries = ref<Record<string, ChartSeries[]>>({})
const jvmSeries = ref<Record<string, ChartSeries[]>>({})
const redisSeries = ref<Record<string, ChartSeries[]>>({})
const rabbitQueues = ref<RabbitQueue[]>([])
const rabbitLoading = ref(false)

// ECharts 容器 refs + 实例缓存
const chartHttpRps = ref<HTMLDivElement>()
const chartHttpError = ref<HTMLDivElement>()
const chartHttpAvg = ref<HTMLDivElement>()
const chartHttpP9599 = ref<HTMLDivElement>()
const chartJvmHeap = ref<HTMLDivElement>()
const chartJvmCpu = ref<HTMLDivElement>()
const chartJvmThreads = ref<HTMLDivElement>()
const chartJvmGc = ref<HTMLDivElement>()
const chartRedisCmds = ref<HTMLDivElement>()
const chartRedisHit = ref<HTMLDivElement>()
const chartInstances = new Map<string, echarts.ECharts>()

function getOrCreateChart(key: string, el: HTMLElement | undefined): echarts.ECharts | null {
  if (!el) return null
  let inst = chartInstances.get(key)
  if (!inst) {
    inst = echarts.init(el)
    chartInstances.set(key, inst)
  }
  return inst
}

function disposeAllCharts() {
  for (const inst of chartInstances.values()) inst.dispose()
  chartInstances.clear()
}

function fmtTime(ts: number): string {
  const d = new Date(ts)
  return `${d.getHours().toString().padStart(2, '0')}:${d
    .getMinutes()
    .toString()
    .padStart(2, '0')}:${d.getSeconds().toString().padStart(2, '0')}`
}

function buildLineOption(
  series: ChartSeries[],
  unit: string,
  yAxisFormat?: (v: number) => string
): echarts.EChartsCoreOption {
  return {
    grid: { top: 20, right: 12, bottom: 32, left: 48 },
    tooltip: {
      trigger: 'axis',
      formatter: (params: unknown) => {
        const ps = params as Array<{ axisValueLabel: string; seriesName: string; value: number }>
        if (!ps || ps.length === 0) return ''
        const lines = ps.map((p) => {
          const v = yAxisFormat ? yAxisFormat(p.value) : p.value.toFixed(2)
          return `<div>${p.seriesName}: <b>${v} ${unit}</b></div>`
        })
        return `<div style="font-weight:600;margin-bottom:4px">${ps[0].axisValueLabel}</div>${lines.join('')}`
      }
    },
    legend:
      series.length > 1
        ? { top: 0, right: 8, itemWidth: 10, itemHeight: 8, textStyle: { fontSize: 11 } }
        : undefined,
    xAxis: {
      type: 'time',
      axisLabel: { fontSize: 10, formatter: (v: number) => fmtTime(v) }
    },
    yAxis: {
      type: 'value',
      scale: true,
      axisLabel: {
        fontSize: 10,
        formatter: (v: number) => (yAxisFormat ? yAxisFormat(v) : Number(v).toFixed(2))
      },
      splitLine: { lineStyle: { type: 'dashed', color: '#f0f0f0' } }
    },
    series: series.map((s, i) => ({
      name: s.name,
      type: 'line',
      smooth: true,
      showSymbol: false,
      lineStyle: { width: 1.5 },
      color: ['#3b82f6', '#f59e0b', '#10b981', '#ef4444', '#8b5cf6', '#14b8a6'][i % 6],
      data: s.data
    }))
  } as echarts.EChartsCoreOption
}

function buildEmptyOption(hint: string): echarts.EChartsCoreOption {
  return {
    grid: { top: 10, right: 10, bottom: 10, left: 10 },
    xAxis: { show: false },
    yAxis: { show: false },
    series: [],
    graphic: {
      type: 'text',
      left: 'center',
      top: 'middle',
      style: { text: hint, fill: '#c0c4cc', fontSize: 12 }
    }
  } as echarts.EChartsCoreOption
}

function renderCharts() {
  // HTTP
  const rps = Object.values(httpSeries.value.requests_per_sec ?? [])
  const rpsChart = getOrCreateChart('rps', chartHttpRps.value)
  rpsChart?.setOption(
    rps.length ? buildLineOption(rps, '次/秒') : buildEmptyOption('暂无 HTTP 请求速率数据')
  )

  const err = httpSeries.value.error_ratio ?? []
  const errChart = getOrCreateChart('err', chartHttpError.value)
  errChart?.setOption(
    err.length
      ? buildLineOption(err, '%', (v) => (v * 100).toFixed(2))
      : buildEmptyOption('暂无 HTTP 错误率数据')
  )

  const avg = httpSeries.value.avg_latency_sec ?? []
  const avgMs: ChartSeries[] = avg.map((s) => ({
    name: s.name,
    data: s.data.map<ChartPoint>(([t, v]) => [t, v == null ? null : v * 1000])
  }))
  const avgChart = getOrCreateChart('avg', chartHttpAvg.value)
  avgChart?.setOption(
    avg.length ? buildLineOption(avgMs, 'ms') : buildEmptyOption('暂无 HTTP 平均响应时间数据')
  )

  const p95 = httpSeries.value.p95_latency_sec ?? []
  const p99 = httpSeries.value.p99_latency_sec ?? []
  const p9599: ChartSeries[] = [...p95, ...p99].map((s) => ({
    name: s.name,
    data: s.data.map<ChartPoint>(([t, v]) => [t, v == null ? null : v * 1000])
  }))
  const p9599Chart = getOrCreateChart('p9599', chartHttpP9599.value)
  // 分别处理：只要 P95 或 P99 任意一个有真实序列就展示，避免其中一个缺失导致整体空态
  p9599Chart?.setOption(
    p95.length > 0 || p99.length > 0
      ? buildLineOption(p9599, 'ms')
      : buildEmptyOption('P95 / P99 暂无数据（需要 histogram bucket 积累）')
  )

  // JVM
  const heapUsed = jvmSeries.value.heap_used_bytes ?? []
  const heapMax = jvmSeries.value.heap_max_bytes ?? []
  // 把 heap_used / heap_max 合成百分比
  const heapByTime = new Map<number, number[]>()
  for (const s of heapUsed)
    for (const [t, v] of s.data) if (v != null) heapByTime.set(t, [...(heapByTime.get(t) ?? []), v])
  for (const s of heapMax)
    for (const [t, v] of s.data) if (v != null) heapByTime.set(t, [...(heapByTime.get(t) ?? []), v])
  const heapPct: ChartSeries[] = heapUsed.map((s) => ({
    name: 'heap 使用率',
    data: s.data.map<ChartPoint>(([t, used]) => {
      const entry = heapByTime.get(t)
      const max = entry?.[1]
      if (used == null || max == null || max <= 0) return [t, null]
      return [t, (used / max) * 100]
    })
  }))
  const heapChart = getOrCreateChart('heap', chartJvmHeap.value)
  heapChart?.setOption(
    heapPct.length ? buildLineOption(heapPct, '%') : buildEmptyOption('暂无 Heap 使用数据')
  )

  const cpu = jvmSeries.value.process_cpu_usage ?? []
  const cpuPct: ChartSeries[] = cpu.map((s) => ({
    name: s.name,
    data: s.data.map<ChartPoint>(([t, v]) => [t, v == null ? null : v * 100])
  }))
  const cpuChart = getOrCreateChart('cpu', chartJvmCpu.value)
  cpuChart?.setOption(
    cpu.length ? buildLineOption(cpuPct, '%') : buildEmptyOption('暂无 CPU 使用数据')
  )

  const threads = jvmSeries.value.threads_live ?? []
  const threadsChart = getOrCreateChart('threads', chartJvmThreads.value)
  threadsChart?.setOption(
    threads.length ? buildLineOption(threads, '个') : buildEmptyOption('暂无线程数据')
  )

  const gc = jvmSeries.value.gc_count_per_sec ?? []
  const gcChart = getOrCreateChart('gc', chartJvmGc.value)
  gcChart?.setOption(gc.length ? buildLineOption(gc, '次/秒') : buildEmptyOption('暂无 GC 活动数据'))

  // Redis
  const cmds = Object.values(redisSeries.value.commands_per_sec ?? {})
  const cmdsChart = getOrCreateChart('redisCmds', chartRedisCmds.value)
  // Lettuce rate(range) 在整个 range 无样本时 Prometheus 返回空 result，不是 0；显式空态
  cmdsChart?.setOption(
    cmds.length ? buildLineOption(cmds, '次/秒') : buildEmptyOption('暂无 Lettuce 命令数据（应用启动后尚未实际调用 Redis）')
  )

  const hit = redisSeries.value.cache_hit_ratio ?? []
  const hitPct: ChartSeries[] = hit.map((s) => ({
    name: s.name,
    data: s.data.map<ChartPoint>(([t, v]) => [t, v == null ? null : v * 100])
  }))
  const hitChart = getOrCreateChart('redisHit', chartRedisHit.value)
  // 分母为 0 或 hit/miss 都无样本时，range endpoint 返回空 result；不要将空态当作 0% 展示
  hitChart?.setOption(
    hit.length ? buildLineOption(hitPct, '%') : buildEmptyOption('暂无业务缓存命中率数据（订单路径埋点未接入）')
  )
}

async function loadSeries() {
  try {
    if (!policy.value) {
      policy.value = await fetchMonitorPolicy()
    }
    const [httpR, jvmR, redisR, rabbitR] = await Promise.allSettled([
      fetchHttpSeries(seriesRange.value),
      fetchJvmSeries(seriesRange.value),
      fetchRedisSeries(seriesRange.value),
      fetchRabbitQueue()
    ])
    const failed: string[] = []
    if (httpR.status === 'fulfilled') httpSeries.value = httpR.value
    else failed.push('HTTP 时间序列')
    if (jvmR.status === 'fulfilled') jvmSeries.value = jvmR.value
    else failed.push('JVM 时间序列')
    if (redisR.status === 'fulfilled') redisSeries.value = redisR.value
    else failed.push('Redis 时间序列')
    rabbitLoading.value = true
    if (rabbitR.status === 'fulfilled') rabbitQueues.value = rabbitR.value.queues ?? []
    else failed.push('RabbitMQ 队列快照')
    rabbitLoading.value = false

    if (failed.length) {
      seriesError.value = `${failed.join('、')}获取失败（需 ADMIN 角色 + Prometheus 可达）`
    } else {
      seriesError.value = ''
    }

    await nextTick()
    renderCharts()
  } catch (err: unknown) {
    const msg = err instanceof Error ? err.message : String(err)
    seriesError.value = `时间序列加载失败：${msg} · 需 ADMIN 角色`
    rabbitLoading.value = false
  }
}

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

  // Part 3B 时间序列同样在这里刷新
  await loadSeries()

  loading.value = false
  inFlight = false
}

let ro: ResizeObserver | null = null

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

watch(seriesRange, () => {
  loadSeries()
})

onMounted(() => {
  loadAll()
  syncTimer()
  ro = new ResizeObserver(() => {
    for (const inst of chartInstances.values()) inst.resize()
  })
  for (const el of [
    chartHttpRps.value,
    chartHttpError.value,
    chartHttpAvg.value,
    chartHttpP9599.value,
    chartJvmHeap.value,
    chartJvmCpu.value,
    chartJvmThreads.value,
    chartJvmGc.value,
    chartRedisCmds.value,
    chartRedisHit.value
  ]) {
    if (el) ro.observe(el)
  }
})

onBeforeUnmount(() => {
  stopTimer()
  disposeAllCharts()
  ro?.disconnect()
  ro = null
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
.trace-card {
  margin-bottom: 16px;
  border-left: 3px solid #409eff;
  :deep(.el-card__body) {
    padding: 14px 18px;
  }
}
.trace-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}
.trace-label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: #1f2d3d;
  .el-icon {
    color: #409eff;
  }
}
.trace-body {
  margin-bottom: 6px;
}
.trace-id {
  font-family: 'SF Mono', 'Consolas', monospace;
  font-size: 15px;
  letter-spacing: 0.5px;
  color: #67c23a;
  background: #f0f9eb;
  padding: 4px 10px;
  border-radius: 4px;
  word-break: break-all;
}
.trace-empty {
  font-size: 14px;
  color: #909399;
  font-style: italic;
}
.trace-foot {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: #909399;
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

// ---------- Part 3B 图表样式 ----------
.section-note {
  margin: 6px 0 12px;
  padding: 8px 12px;
  background: #f5f7fa;
  border-left: 3px solid #909399;
  font-size: 12px;
  color: #606266;
  line-height: 1.7;
}
.section-note code {
  padding: 1px 5px;
  background: #e4e7ed;
  border-radius: 3px;
  font-size: 11px;
  font-family: Consolas, Monaco, monospace;
  color: #303133;
}
.range-switch {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.range-source {
  flex-shrink: 0;
}
.chart-group-title {
  margin: 20px 0 10px;
  font-size: 14px;
  font-weight: 600;
  color: #1f2d3d;
  padding-left: 10px;
  border-left: 3px solid #3b82f6;
}
.chart-card {
  border: 1px solid #ebeef5;
  border-radius: 8px;
  padding: 12px 14px 10px;
  margin-bottom: 16px;
  background: #fff;
  height: 240px;
  display: flex;
  flex-direction: column;
  box-sizing: border-box;
}
.chart-title {
  font-size: 13px;
  font-weight: 600;
  color: #1f2d3d;
}
.chart-unit {
  font-size: 11px;
  color: #909399;
  margin-top: 2px;
}
.chart-canvas {
  flex: 1;
  min-height: 0;
  margin-top: 4px;
}
.chart-hint {
  margin-top: 4px;
  font-size: 10px;
  color: #c0c4cc;
  word-break: break-all;
  line-height: 1.4;
}
.histo-alert {
  margin-bottom: 16px;
}
.rabbit-note {
  margin-bottom: 10px;
  font-size: 12px;
  color: #606266;
  line-height: 1.6;
}
.rabbit-note a {
  color: #2563eb;
  text-decoration: none;
}
.rabbit-table {
  margin-bottom: 16px;
}
</style>
