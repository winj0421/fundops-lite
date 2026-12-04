<template>
  <div class="alerts">
    <!-- 页面头 -->
    <div class="page-head">
      <div>
        <h2 class="page-title">告警中心</h2>
        <div class="page-sub">
          数据源：Alertmanager 当前告警 + Prometheus 已加载告警规则，不做模拟填充
        </div>
      </div>
      <div class="head-actions">
        <span class="last-update">最近成功更新：{{ lastSuccessText }}</span>
        <el-switch v-model="autoRefresh" active-text="自动刷新 30s" />
        <el-button type="primary" :loading="loading" @click="loadAll">手动刷新</el-button>
      </div>
    </div>

    <!-- 整体错误提示：两个 API 至少一个失败时显示 -->
    <el-alert
      v-if="errorMsg"
      :title="errorMsg"
      type="warning"
      show-icon
      :closable="false"
      class="stale-alert"
    />

    <!-- ========== 告警概览 ========== -->
    <h3 class="section-title">告警概览</h3>
    <el-row :gutter="16" class="overview-row">
      <el-col :xs="8" :md="8">
        <el-card shadow="hover" class="overview-card">
          <div class="overview-label">当前告警总数</div>
          <div class="overview-value">{{ alerts.length }}</div>
          <div class="overview-sub">数据源 Alertmanager /api/v2/alerts</div>
        </el-card>
      </el-col>
      <el-col :xs="8" :md="8">
        <el-card shadow="hover" class="overview-card critical">
          <div class="overview-label">Critical</div>
          <div class="overview-value">{{ countBySeverity('critical') }}</div>
          <div class="overview-sub">严重级别告警</div>
        </el-card>
      </el-col>
      <el-col :xs="8" :md="8">
        <el-card shadow="hover" class="overview-card warning">
          <div class="overview-label">Warning</div>
          <div class="overview-value">{{ countBySeverity('warning') }}</div>
          <div class="overview-sub">警告级别告警</div>
        </el-card>
      </el-col>
    </el-row>

    <!-- ========== 当前告警列表 ========== -->
    <div class="section-head">
      <h3 class="section-title">当前告警</h3>
      <el-tag size="small" type="info" effect="plain">
        Alertmanager 原始状态: active / suppressed / unprocessed
      </el-tag>
    </div>

    <el-table
      :data="alerts"
      v-loading="loading"
      stripe
      :empty-text="alertsTrustworthy ? '当前没有告警' : '数据加载失败，请检查网络或稍后重试'"
      class="alert-table"
    >
      <el-table-column prop="alertname" label="告警名称" min-width="220">
        <template #default="{ row }">
          <strong>{{ row.alertname }}</strong>
        </template>
      </el-table-column>
      <el-table-column prop="severity" label="级别" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="severityTagType(row.severity)" size="small" effect="dark">
            {{ row.severity }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="component" label="组件" width="120" align="center" />
      <el-table-column prop="status" label="状态" width="130" align="center">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)" size="small" effect="plain">
            {{ STATUS_TEXT[row.status] ?? row.status }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="startsAt" label="开始时间" width="180">
        <template #default="{ row }">
          {{ formatTime(row.startsAt) }}
        </template>
      </el-table-column>
      <el-table-column prop="summary" label="摘要" min-width="200" show-overflow-tooltip />
      <el-table-column label="详情" width="90" align="center" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="showAlertDetail(row)">查看</el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- ========== 告警规则列表 ========== -->
    <div class="section-head">
      <h3 class="section-title">告警规则</h3>
      <el-tag size="small" type="info" effect="plain">
        数据源 Prometheus /api/v1/rules（实时读取，不硬编码）
      </el-tag>
    </div>

    <el-table
      :data="rules"
      v-loading="loading"
      stripe
      empty-text="Prometheus 未加载告警规则"
      class="rule-table"
    >
      <el-table-column prop="name" label="规则名称" min-width="220">
        <template #default="{ row }">
          <strong>{{ row.name }}</strong>
        </template>
      </el-table-column>
      <el-table-column prop="state" label="规则状态" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="ruleStateTagType(row.state)" size="small" effect="plain">
            {{ RULE_STATE_TEXT[row.state] ?? row.state }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="severity" label="Severity" width="110" align="center">
        <template #default="{ row }">
          <el-tag :type="severityTagType(row.severity)" size="small" effect="dark">
            {{ row.severity }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="component" label="组件" width="120" align="center" />
      <el-table-column prop="for" label="持续" width="110" align="center">
        <template #default="{ row }">
          {{ formatDuration(row.for) }}
        </template>
      </el-table-column>
      <el-table-column prop="expr" label="PromQL" min-width="280">
        <template #default="{ row }">
          <el-tooltip :content="row.expr" placement="top-start">
            <code class="expr-code">{{ truncate(row.expr, 80) }}</code>
          </el-tooltip>
        </template>
      </el-table-column>
      <el-table-column prop="summary" label="告警说明" min-width="200" show-overflow-tooltip />
    </el-table>

    <!-- ========== 告警详情弹窗 ========== -->
    <el-dialog
      v-model="detailVisible"
      :title="selectedAlert?.alertname ?? '告警详情'"
      width="640px"
      destroy-on-close
    >
      <template v-if="selectedAlert">
        <el-descriptions :column="1" border size="default">
          <el-descriptions-item label="级别">
            <el-tag :type="severityTagType(selectedAlert.severity)" size="small" effect="dark">
              {{ selectedAlert.severity }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="组件">{{ selectedAlert.component }}</el-descriptions-item>
          <el-descriptions-item label="状态">
            {{ STATUS_TEXT[selectedAlert.status] ?? selectedAlert.status }}
            <span class="muted">(Alertmanager 原始值)</span>
          </el-descriptions-item>
          <el-descriptions-item label="Fingerprint">
            <code>{{ selectedAlert.fingerprint }}</code>
          </el-descriptions-item>
          <el-descriptions-item label="开始时间">{{ formatTime(selectedAlert.startsAt) }}</el-descriptions-item>
          <el-descriptions-item label="摘要">{{ selectedAlert.summary || '—' }}</el-descriptions-item>
          <el-descriptions-item label="描述">
            <div class="alert-desc">{{ selectedAlert.description || '—' }}</div>
          </el-descriptions-item>
          <el-descriptions-item label="Labels">
            <div class="labels-block">
              <el-tag
                v-for="(v, k) in selectedAlert.labels"
                :key="k"
                size="small"
                effect="plain"
                class="label-tag"
              >
                {{ k }}={{ v }}
              </el-tag>
            </div>
          </el-descriptions-item>
        </el-descriptions>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { fetchAlerts, fetchAlertRules } from '@/api/monitor'
import type { AlertItem, AlertRule } from '@/types'

// ---- 状态 ----
const alerts = ref<AlertItem[]>([])
const rules = ref<AlertRule[]>([])
const loading = ref(false)
const autoRefresh = ref(true)
const lastSuccessAt = ref<Date | null>(null)
const errorMsg = ref('')
// 标记当前 alerts 数据是否可信（true = 曾成功加载，空数组代表「确实没有告警」）
const alertsTrustworthy = ref(false)

let inFlight = false

// ---- 详情弹窗 ----
const detailVisible = ref(false)
const selectedAlert = ref<AlertItem | null>(null)

// ---- Alertmanager 原始状态 → 中文 ----
const STATUS_TEXT: Record<string, string> = {
  active: '激活中',
  suppressed: '已抑制',
  unprocessed: '尚未处理'
}
// Prometheus 规则状态 → 中文
const RULE_STATE_TEXT: Record<string, string> = {
  ok: '正常',
  firing: '触发中',
  pending: '待触发'
}

// ---- 辅助 ----
const lastSuccessText = computed(() =>
  lastSuccessAt.value
    ? lastSuccessAt.value.toLocaleString('zh-CN', { hour12: false })
    : '暂无'
)

function countBySeverity(sev: string): number {
  return alerts.value.filter(
    (a) => (a.severity || '').toLowerCase() === sev.toLowerCase()
  ).length
}

function severityTagType(sev: string): '' | 'danger' | 'warning' | 'info' {
  const s = (sev || '').toLowerCase()
  if (s === 'critical') return 'danger'
  if (s === 'warning') return 'warning'
  return 'info'
}

function statusTagType(status: string): '' | 'success' | 'danger' | 'warning' | 'info' {
  switch ((status || '').toLowerCase()) {
    case 'active': return 'danger'
    case 'suppressed': return 'warning'
    case 'unprocessed': return 'info'
    default: return 'info'
  }
}

function ruleStateTagType(state: string): '' | 'success' | 'danger' | 'warning' | 'info' {
  switch ((state || '').toLowerCase()) {
    case 'ok': return 'success'
    case 'firing': return 'danger'
    case 'pending': return 'warning'
    default: return 'info'
  }
}

function formatTime(iso: string): string {
  try {
    const d = new Date(iso)
    return d.toLocaleString('zh-CN', { hour12: false })
  } catch {
    return iso || '—'
  }
}

function formatDuration(seconds: number): string {
  if (!seconds || seconds <= 0) return '—'
  if (seconds < 60) return `${seconds}s`
  if (seconds < 3600) return `${Math.round(seconds / 60)}m`
  const h = Math.floor(seconds / 3600)
  const m = Math.round((seconds % 3600) / 60)
  return m > 0 ? `${h}h ${m}m` : `${h}h`
}

function truncate(s: string, n: number): string {
  if (!s) return ''
  return s.length > n ? s.slice(0, n) + '…' : s
}

function showAlertDetail(row: AlertItem) {
  selectedAlert.value = row
  detailVisible.value = true
}

// ---- 核心刷新（照 monitor 页面模式）----
async function loadAll() {
  if (inFlight) return
  inFlight = true
  loading.value = true

  const [alertsRes, rulesRes] = await Promise.allSettled([
    fetchAlerts(),
    fetchAlertRules()
  ])

  const failed: string[] = []
  let allOk = true

  if (alertsRes.status === 'fulfilled') {
    alerts.value = alertsRes.value ?? []
    alertsTrustworthy.value = true
  } else {
    allOk = false
    // 失败时：如果之前从未成功过，数据不可信（防止空数组伪装成「无告警」）
    // 如果之前成功过，保留上次可信数据，alertsTrustworthy 维持 true
    failed.push('当前告警')
  }

  if (rulesRes.status === 'fulfilled') {
    rules.value = rulesRes.value ?? []
  } else {
    allOk = false
    failed.push('告警规则')
  }

  if (allOk) {
    lastSuccessAt.value = new Date()
    errorMsg.value = ''
  } else {
    // 保留上一次成功数据，明确提示「过期」，不伪装成空列表
    const suffix = lastSuccessAt.value
      ? `，当前展示 ${lastSuccessText.value} 的数据（已过期）`
      : '，暂无可用数据'
    const err = (alertsRes.status === 'rejected' && alertsRes.reason?.message)
      || (rulesRes.status === 'rejected' && rulesRes.reason?.message)
      || ''
    errorMsg.value = `${failed.join('、')}获取失败${suffix}${err ? `：${err}` : ''}`
  }

  loading.value = false
  inFlight = false
}

// ---- 自动刷新定时器 ----
let timerId: number | null = null
function syncTimer() {
  if (timerId) {
    window.clearInterval(timerId)
    timerId = null
  }
  if (!autoRefresh.value) return
  timerId = window.setInterval(() => {
    // 页面不可见时暂停轮询
    if (document.visibilityState === 'hidden') return
    loadAll()
  }, 30_000)
}

watch(autoRefresh, syncTimer)

onMounted(() => {
  loadAll()
  syncTimer()
})

onBeforeUnmount(() => {
  if (timerId) window.clearInterval(timerId)
  timerId = null
})
</script>

<style scoped lang="scss">
.alerts {
  .page-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin-bottom: 16px;
    .page-title { margin: 0; font-size: 20px; }
    .page-sub { margin-top: 4px; font-size: 12px; color: #909399; }
    .head-actions { display: flex; align-items: center; gap: 12px; }
    .last-update { font-size: 12px; color: #909399; }
  }

  .stale-alert { margin-bottom: 16px; }

  .section-title {
    font-size: 15px;
    font-weight: 600;
    color: #303133;
    margin: 24px 0 12px;
    padding-left: 8px;
    border-left: 3px solid #409eff;
  }

  .section-head {
    display: flex;
    align-items: center;
    justify-content: space-between;
    margin: 24px 0 12px;
    .section-title { margin: 0; }
  }

  // --- 概览卡片 ---
  .overview-row { margin-bottom: 8px; }
  .overview-card {
    text-align: center;
    .overview-label { font-size: 13px; color: #909399; margin-bottom: 8px; }
    .overview-value { font-size: 32px; font-weight: 700; color: #303133; }
    .overview-sub { font-size: 12px; color: #c0c4cc; margin-top: 4px; }
    &.critical .overview-value { color: #f56c6c; }
    &.warning .overview-value { color: #e6a23c; }
  }

  .alert-table, .rule-table { margin-top: 4px; }

  // --- 弹窗 ---
  .alert-desc { white-space: pre-wrap; line-height: 1.6; }
  .labels-block { display: flex; flex-wrap: wrap; gap: 4px; }
  .label-tag { font-family: Consolas, Menlo, monospace; }
  .expr-code {
    font-family: Consolas, Menlo, monospace;
    font-size: 12px;
    color: #606266;
    background: #f5f7fa;
    padding: 2px 6px;
    border-radius: 3px;
  }
  .muted { color: #909399; font-size: 12px; margin-left: 4px; }
}
</style>
