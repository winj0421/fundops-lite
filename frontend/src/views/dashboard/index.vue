<template>
  <div class="dashboard">
    <!-- 数据概览卡片 -->
    <el-row :gutter="16" class="stat-row">
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="hover" class="stat-card" v-loading="loading">
          <div class="stat-label">基金总数</div>
          <div class="stat-value">{{ fundError ? '—' : fundTotal }}</div>
          <div class="stat-sub">
            {{ fundError ? '接口待接入' : '来源 GET /api/funds' }}
          </div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="hover" class="stat-card" v-loading="loading">
          <div class="stat-label">我的订单总数</div>
          <div class="stat-value">{{ orderError ? '—' : orderTotal }}</div>
          <div class="stat-sub">
            {{ orderError ? '接口待接入' : '来源 GET /api/orders' }}
          </div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="hover" class="stat-card" v-loading="loading">
          <div class="stat-label">后端服务</div>
          <div class="stat-value">
            <el-tag :type="healthTag(health?.status)" size="large">
              {{ healthError ? '未知' : health?.status || '未知' }}
            </el-tag>
          </div>
          <div class="stat-sub">来源 GET /actuator/health</div>
        </el-card>
      </el-col>
      <el-col :xs="12" :sm="12" :md="6">
        <el-card shadow="hover" class="stat-card" v-loading="loading">
          <div class="stat-label">缓存 / 消息中间件</div>
          <div class="stat-value health-tags">
            <el-tag size="small" :type="healthTag(health?.components?.redis?.status)">
              Redis {{ health?.components?.redis?.status || '—' }}
            </el-tag>
            <el-tag size="small" :type="healthTag(health?.components?.rabbit?.status)">
              RabbitMQ {{ health?.components?.rabbit?.status || '—' }}
            </el-tag>
          </div>
          <div class="stat-sub">来源 GET /actuator/health</div>
        </el-card>
      </el-col>
    </el-row>

    <el-row :gutter="16">
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="panel">
          <template #header>
            <div class="panel-header">
              <span>基金类型分布</span>
              <el-tag size="small" type="info" effect="plain">真实数据 /api/funds</el-tag>
            </div>
          </template>
          <div v-if="fundError" class="empty-tip">暂无数据（接口待接入）</div>
          <div v-else ref="chartRef" class="chart"></div>
        </el-card>
      </el-col>
      <el-col :xs="24" :md="12">
        <el-card shadow="never" class="panel">
          <template #header>
            <div class="panel-header">
              <span>最近订单（最近 5 条）</span>
              <el-tag size="small" type="info" effect="plain">真实数据 /api/orders</el-tag>
            </div>
          </template>
          <el-table
            :data="recentOrders"
            size="small"
            v-loading="loading"
            empty-text="暂无数据"
            height="320"
          >
            <el-table-column prop="orderNo" label="订单号" min-width="170" show-overflow-tooltip />
            <el-table-column label="金额" width="100" align="right">
              <template #default="{ row }">¥{{ Number(row.amount).toFixed(2) }}</template>
            </el-table-column>
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag size="small" :type="statusTag(row.status)">{{ statusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="创建时间" min-width="150">
              <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
            </el-table-column>
          </el-table>
        </el-card>
      </el-col>
    </el-row>

    <el-card shadow="never" class="panel" style="margin-top: 16px">
      <template #header>
        <div class="panel-header">
          <span>组件健康状态明细</span>
          <el-tag size="small" type="info" effect="plain">真实数据 /actuator/health</el-tag>
        </div>
      </template>
      <el-descriptions v-if="health && !healthError" :column="3" border size="small">
        <el-descriptions-item
          v-for="(comp, key) in health.components"
          :key="key"
          :label="String(key)"
        >
          <el-tag :type="healthTag(comp?.status)">{{ comp?.status || '未知' }}</el-tag>
        </el-descriptions-item>
      </el-descriptions>
      <div v-else class="empty-tip">暂无数据（接口待接入）</div>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, ref, nextTick } from 'vue'
import * as echarts from 'echarts'
import { getAllFunds } from '@/api/fund'
import { getMyOrders } from '@/api/order'
import { getHealth } from '@/api/health'
import type { FundInfo, FundOrder, HealthInfo } from '@/types'

const loading = ref(false)
const fundError = ref(false)
const orderError = ref(false)
const healthError = ref(false)

const funds = ref<FundInfo[]>([])
const fundTotal = ref(0)
const recentOrders = ref<FundOrder[]>([])
const orderTotal = ref(0)
const health = ref<HealthInfo | null>(null)

// ECharts
const chartRef = ref<HTMLElement>()
let chart: echarts.ECharts | null = null

const STATUS_TEXT: Record<string, string> = {
  PENDING: '待处理',
  PROCESSING: '处理中',
  SUCCESS: '成功',
  FAILED: '失败',
  CANCELLED: '已取消'
}
function statusText(s: string): string {
  return STATUS_TEXT[s] || s
}
function statusTag(s: string): 'success' | 'danger' | 'warning' | 'info' | '' {
  switch (s) {
    case 'SUCCESS':
      return 'success'
    case 'FAILED':
      return 'danger'
    case 'PENDING':
      return 'warning'
    default:
      return 'info'
  }
}
function healthTag(s?: string): 'success' | 'danger' | 'warning' | 'info' {
  if (s === 'UP') return 'success'
  if (s === 'DOWN' || s === 'OUT_OF_SERVICE') return 'danger'
  if (!s) return 'info'
  return 'warning'
}
function formatTime(t?: string): string {
  if (!t) return '—'
  return t.replace('T', ' ').slice(0, 19)
}

function renderChart() {
  if (!chart) return
  const counts: Record<string, number> = {}
  funds.value.forEach((f) => {
    const key = f.fundType || '未知'
    counts[key] = (counts[key] || 0) + 1
  })
  const data = Object.entries(counts).map(([name, value]) => ({ name, value }))
  chart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c} ({d}%)' },
    legend: { bottom: 0, left: 'center' },
    color: ['#2563eb', '#10b981', '#f59e0b', '#ef4444', '#8b5cf6', '#06b6d4'],
    series: [
      {
        name: '基金类型',
        type: 'pie',
        radius: ['42%', '68%'],
        avoidLabelOverlap: true,
        label: { show: true, formatter: '{b}\n{d}%' },
        data
      }
    ]
  })
}

async function loadAll() {
  loading.value = true
  // 三个接口相互独立，任一失败不影响其他展示
  const [fundsRes, ordersRes, healthRes] = await Promise.allSettled([
    getAllFunds(),
    getMyOrders(1, 5),
    getHealth()
  ])
  if (fundsRes.status === 'fulfilled') {
    funds.value = fundsRes.value || []
    fundTotal.value = funds.value.length
  } else {
    fundError.value = true
  }
  if (ordersRes.status === 'fulfilled') {
    orderTotal.value = ordersRes.value?.total ?? 0
    recentOrders.value = ordersRes.value?.records || []
  } else {
    orderError.value = true
  }
  if (healthRes.status === 'fulfilled') {
    health.value = healthRes.value
  } else {
    healthError.value = true
  }
  loading.value = false
  await nextTick()
  renderChart()
}

function handleResize() {
  chart?.resize()
}

onMounted(() => {
  if (chartRef.value) {
    chart = echarts.init(chartRef.value)
  }
  window.addEventListener('resize', handleResize)
  loadAll()
})

onUnmounted(() => {
  window.removeEventListener('resize', handleResize)
  chart?.dispose()
  chart = null
})
</script>

<style scoped lang="scss">
.stat-row {
  margin-bottom: 16px;
}
.stat-card {
  border-radius: 8px;
  margin-bottom: 16px;
}
.stat-label {
  font-size: 13px;
  color: #909399;
  margin-bottom: 8px;
}
.stat-value {
  font-size: 28px;
  font-weight: 600;
  color: #1f2d3d;
  line-height: 1.3;
}
.health-tags {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: flex-start;
}
.stat-sub {
  margin-top: 8px;
  font-size: 12px;
  color: #c0c4cc;
}
.panel {
  border-radius: 8px;
  margin-bottom: 16px;
}
.panel-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  width: 100%;
}
.chart {
  height: 320px;
  width: 100%;
}
.empty-tip {
  height: 320px;
  display: flex;
  align-items: center;
  justify-content: center;
  color: #909399;
  font-size: 14px;
}
</style>
