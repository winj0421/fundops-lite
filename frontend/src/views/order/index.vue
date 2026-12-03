<template>
  <div class="order-page">
    <!-- 工具栏 -->
    <el-card shadow="never" class="toolbar-card">
      <div class="toolbar">
        <div class="toolbar-left">
          <span class="page-title">申购订单</span>
          <el-tag type="info" effect="plain" size="small">共 {{ total }} 条</el-tag>
        </div>
        <div class="toolbar-right">
          <el-button type="primary" @click="openCreate">模拟申购</el-button>
        </div>
      </div>
      <div class="capability-tip">
        {{
          isAdmin
            ? '管理员视图：展示全部用户订单（GET /api/orders）；后端暂未提供按订单状态筛选的接口。'
            : '列表为当前登录用户的订单（GET /api/orders）；后端暂未提供按订单状态筛选的接口。'
        }}
      </div>
    </el-card>

    <!-- 列表 -->
    <el-card shadow="never" class="table-card">
      <div v-if="listError" class="error-block">
        <el-alert
          type="error"
          :closable="false"
          show-icon
          title="订单列表加载失败"
          description="请确认后端服务是否正常后重试。"
        />
        <el-button class="retry-btn" @click="loadOrders">重新加载</el-button>
      </div>

      <template v-else>
        <el-table
          :data="orders"
          v-loading="loading"
          border
          stripe
          empty-text="暂无订单"
          @row-click="handleRowClick"
        >
          <el-table-column prop="orderNo" label="订单号" min-width="190" show-overflow-tooltip />
          <el-table-column v-if="isAdmin" prop="userId" label="用户 ID" width="100" />
          <el-table-column label="基金" min-width="190" show-overflow-tooltip>
            <template #default="{ row }">{{ fundText(row) }}</template>
          </el-table-column>
          <el-table-column label="申购金额" width="120" align="right">
            <template #default="{ row }">¥{{ Number(row.amount).toFixed(2) }}</template>
          </el-table-column>
          <el-table-column label="订单状态" width="110" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTag(row.status)">{{ statusText(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" min-width="160">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="更新时间" min-width="160">
            <template #default="{ row }">{{ formatTime(row.updateTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" align="center" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="openDetail(row.orderNo)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager">
          <el-pagination
            background
            layout="total, sizes, prev, pager, next, jumper"
            :total="total"
            :current-page="page"
            :page-size="size"
            :page-sizes="[5, 10, 20, 50]"
            @current-change="handlePageChange"
            @size-change="handleSizeChange"
          />
        </div>
      </template>
    </el-card>

    <!-- 创建订单弹窗 -->
    <el-dialog v-model="createVisible" title="模拟申购" width="540px" :close-on-click-modal="false">
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        title="这是模拟申购业务"
        description="不接入真实支付或资金账户；订单状态以后端处理结果为准（可打开详情刷新查看）。"
        class="sim-alert"
      />
      <el-form label-width="90px" class="create-form">
        <el-form-item label="选择基金" required>
          <el-select
            v-model="form.fundId"
            placeholder="请选择基金"
            filterable
            class="full-width"
          >
            <el-option
              v-for="f in funds"
              :key="f.id"
              :label="`${f.fundCode} ${f.fundName}`"
              :value="f.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item v-if="selectedFund" label="基金信息">
          <div class="fund-info">
            <span>代码：{{ selectedFund.fundCode }}</span>
            <span>名称：{{ selectedFund.fundName }}</span>
            <span>单位净值：{{ Number(selectedFund.nav).toFixed(4) }}</span>
          </div>
        </el-form-item>
        <el-form-item label="申购金额" required>
          <el-input-number
            v-model="form.amount"
            :min="0.01"
            :max="1000000"
            :precision="2"
            :step="100"
            controls-position="right"
            class="full-width"
          />
          <div class="field-hint">单笔 0.01 ~ 1,000,000 元</div>
        </el-form-item>
      </el-form>

      <div class="idem-box">
        <div class="idem-label">幂等键</div>
        <div class="idem-value">{{ pendingKey || '提交时自动生成' }}</div>
        <div class="idem-hint">
          相同参数重复提交会复用同一幂等键，后端据此保证不会重复下单；若网络超时，可直接重试。
        </div>
      </div>

      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" :disabled="submitting" @click="submitCreate">
          {{ submitting ? '提交中…' : '提交申购' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" title="订单详情" size="440px" destroy-on-close>
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <el-descriptions :column="1" border>
            <el-descriptions-item label="订单号">{{ detail.orderNo }}</el-descriptions-item>
            <el-descriptions-item label="订单 ID">{{ detail.id }}</el-descriptions-item>
            <el-descriptions-item label="用户 ID">{{ detail.userId }}</el-descriptions-item>
            <el-descriptions-item label="基金">
              {{ fundText(detail) }}（ID {{ detail.fundId }}）
            </el-descriptions-item>
            <el-descriptions-item label="申购金额">
              ¥{{ Number(detail.amount).toFixed(2) }}
            </el-descriptions-item>
            <el-descriptions-item label="当前状态">
              <el-tag size="small" :type="statusTag(detail.status)">
                {{ statusText(detail.status) }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ formatTime(detail.createTime) }}</el-descriptions-item>
            <el-descriptions-item label="更新时间">{{ formatTime(detail.updateTime) }}</el-descriptions-item>
          </el-descriptions>
          <div class="detail-actions">
            <el-button size="small" :loading="detailLoading" @click="refreshDetail">刷新状态</el-button>
            <span class="detail-source">来源：GET /api/orders/{{ detail.orderNo }}</span>
          </div>
        </template>
        <el-empty v-else-if="!detailLoading" description="未获取到订单详情" />
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElNotification } from 'element-plus'
import { getAllFunds } from '@/api/fund'
import { createOrder, getMyOrders, getOrderByNo } from '@/api/order'
import { useAuthStore } from '@/stores/auth'
import type { FundInfo, FundOrder } from '@/types'

const authStore = useAuthStore()
const isAdmin = computed(() => authStore.role === 'ADMIN')

const loading = ref(false)
const listError = ref(false)
const orders = ref<FundOrder[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)

// 基金映射：用于把订单上的 fundId 关联成代码/名称（真实 /api/funds 数据）
const funds = ref<FundInfo[]>([])
const fundMap = computed(() => {
  const map = new Map<number, FundInfo>()
  funds.value.forEach((f) => map.set(f.id, f))
  return map
})

// 创建表单
const createVisible = ref(false)
const submitting = ref(false)
const form = ref<{ fundId: number | null; amount: number | null }>({ fundId: null, amount: null })
// 幂等键只在“同一份表单内容”内复用，参数变化才换新键
const pendingKey = ref('')
const pendingFingerprint = ref('')

const selectedFund = computed(() =>
  form.value.fundId ? fundMap.value.get(form.value.fundId) ?? null : null
)

// 详情
const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<FundOrder | null>(null)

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
function statusTag(s: string): 'success' | 'danger' | 'warning' | 'info' {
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
function formatTime(t?: string): string {
  if (!t) return '—'
  return t.replace('T', ' ').slice(0, 19)
}
function fundLabel(fundId: number): string {
  const f = fundMap.value.get(fundId)
  return f ? `${f.fundCode} ${f.fundName}` : `基金 #${fundId}`
}

// 优先使用后端 DTO 返回的真实基金代码/名称，缺失时回退到本地基金映射
function fundText(order: FundOrder): string {
  if (order.fundCode || order.fundName) {
    return `${order.fundCode || ''} ${order.fundName || ''}`.trim()
  }
  return fundLabel(order.fundId)
}

async function loadFunds() {
  try {
    funds.value = (await getAllFunds()) || []
  } catch {
    funds.value = []
  }
}

async function loadOrders() {
  loading.value = true
  listError.value = false
  try {
    const data = await getMyOrders(page.value, size.value)
    const totalPages = data.totalPages || 1
    if (page.value > totalPages) {
      page.value = totalPages
      const fixed = await getMyOrders(page.value, size.value)
      orders.value = fixed.records || []
      total.value = fixed.total
    } else {
      orders.value = data.records || []
      total.value = data.total
    }
  } catch {
    listError.value = true
    orders.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handlePageChange(p: number) {
  page.value = p
  loadOrders()
}

function handleSizeChange(s: number) {
  size.value = s
  page.value = 1
  loadOrders()
}

function handleRowClick(row: FundOrder) {
  openDetail(row.orderNo)
}

// ---- 创建订单 ----
function genKey(): string {
  const uuid =
    typeof crypto !== 'undefined' && 'randomUUID' in crypto
      ? crypto.randomUUID()
      : `${Date.now()}-${Math.random().toString(36).slice(2, 12)}`
  return `web-${uuid}`
}

function openCreate() {
  form.value = { fundId: null, amount: null }
  pendingKey.value = ''
  pendingFingerprint.value = ''
  createVisible.value = true
}

// 同一份表单内容沿用同一幂等键；参数变了视为新的业务请求
function keyForCurrentForm(): string {
  const fingerprint = `${form.value.fundId}|${form.value.amount}`
  if (!pendingKey.value || pendingFingerprint.value !== fingerprint) {
    pendingKey.value = genKey()
    pendingFingerprint.value = fingerprint
  }
  return pendingKey.value
}

function validateForm(): boolean {
  if (!form.value.fundId) {
    ElMessage.warning('请选择基金')
    return false
  }
  const amount = form.value.amount
  if (amount === null || Number.isNaN(amount) || amount < 0.01) {
    ElMessage.warning('申购金额必须大于 0')
    return false
  }
  if (amount > 1000000) {
    ElMessage.warning('单笔申购金额不能超过 100 万元')
    return false
  }
  return true
}

async function submitCreate() {
  if (submitting.value) return
  if (!validateForm()) return

  const idempotencyKey = keyForCurrentForm()
  submitting.value = true
  try {
    const order = await createOrder({
      fundId: form.value.fundId as number,
      amount: form.value.amount as number,
      idempotencyKey
    })
    ElNotification({
      title: '申购成功',
      message: `订单号：${order.orderNo}（状态：${statusText(order.status)}）`,
      type: 'success',
      duration: 8000
    })
    // 成功后清理本次幂等键，下一次申购使用新键
    pendingKey.value = ''
    pendingFingerprint.value = ''
    createVisible.value = false
    form.value = { fundId: null, amount: null }
    page.value = 1
    await loadOrders()
  } catch {
    // 失败/超时：保留 pendingKey 与表单，用户可用同一幂等键安全重试
    ElMessage.warning('提交未成功，可直接重试（将复用同一幂等键，不会重复下单）')
  } finally {
    submitting.value = false
  }
}

// ---- 详情 ----
async function openDetail(orderNo: string) {
  detailVisible.value = true
  await fetchDetail(orderNo)
}

async function fetchDetail(orderNo: string) {
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getOrderByNo(orderNo)
  } catch {
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

function refreshDetail() {
  if (detail.value) {
    fetchDetail(detail.value.orderNo)
  }
}

onMounted(() => {
  loadFunds()
  loadOrders()
})
</script>

<style scoped lang="scss">
.toolbar-card {
  border-radius: 8px;
  margin-bottom: 16px;
}
.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}
.toolbar-left {
  display: flex;
  align-items: center;
  gap: 10px;
}
.page-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2d3d;
}
.capability-tip {
  margin-top: 10px;
  font-size: 12px;
  color: #909399;
}
.table-card {
  border-radius: 8px;
}
.pager {
  margin-top: 16px;
  display: flex;
  justify-content: flex-end;
}
.error-block {
  padding: 8px 0;
}
.retry-btn {
  margin-top: 12px;
}
.sim-alert {
  margin-bottom: 16px;
}
.create-form {
  margin-bottom: 4px;
}
.full-width {
  width: 100%;
}
.fund-info {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
  color: #606266;
}
.field-hint {
  font-size: 12px;
  color: #909399;
  line-height: 1.6;
}
.idem-box {
  background: #f5f7fa;
  border: 1px solid #e4e7ed;
  border-radius: 6px;
  padding: 10px 12px;
}
.idem-label {
  font-size: 12px;
  color: #909399;
}
.idem-value {
  font-family: Consolas, Monaco, monospace;
  font-size: 12px;
  color: #1f2d3d;
  word-break: break-all;
  margin: 4px 0;
}
.idem-hint {
  font-size: 12px;
  color: #909399;
  line-height: 1.6;
}
.detail-body {
  min-height: 120px;
}
.detail-actions {
  margin-top: 16px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  flex-wrap: wrap;
}
.detail-source {
  font-size: 12px;
  color: #c0c4cc;
}
</style>
