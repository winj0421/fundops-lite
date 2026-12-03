<template>
  <div class="fund-page">
    <!-- 查询工具栏 -->
    <el-card shadow="never" class="toolbar-card">
      <div class="toolbar">
        <div class="toolbar-left">
          <span class="field-label">基金类型</span>
          <el-select
            v-model="typeFilter"
            placeholder="全部类型"
            clearable
            class="type-select"
          >
            <el-option v-for="t in typeOptions" :key="t" :label="t" :value="t" />
          </el-select>
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </div>
        <el-tag type="info" effect="plain" size="small">共 {{ total }} 条</el-tag>
      </div>
      <div class="capability-tip">
        后端当前仅提供按基金类型筛选（GET /api/funds/type）；按代码/名称搜索、按状态筛选暂无接口。
      </div>
    </el-card>

    <!-- 列表 -->
    <el-card shadow="never" class="table-card">
      <div v-if="listError" class="error-block">
        <el-alert
          type="error"
          :closable="false"
          show-icon
          title="基金列表加载失败"
          description="请确认后端服务是否正常后重试。"
        />
        <el-button class="retry-btn" @click="loadList">重新加载</el-button>
      </div>

      <template v-else>
        <el-table
          :data="funds"
          v-loading="loading"
          border
          stripe
          empty-text="暂无数据"
          @row-click="handleRowClick"
        >
          <el-table-column prop="fundCode" label="基金代码" width="110" />
          <el-table-column prop="fundName" label="基金名称" min-width="180" show-overflow-tooltip />
          <el-table-column label="基金类型" width="110" align="center">
            <template #default="{ row }">
              <el-tag size="small" effect="plain">{{ row.fundType }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="单位净值" width="110" align="right">
            <template #default="{ row }">{{ Number(row.nav).toFixed(4) }}</template>
          </el-table-column>
          <el-table-column label="基金状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '正常' : '停用' }}
              </el-tag>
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
              <el-button link type="primary" @click.stop="openDetail(row.id)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pager">
          <el-pagination
            v-if="!typeFilter"
            background
            layout="total, sizes, prev, pager, next, jumper"
            :total="total"
            :current-page="page"
            :page-size="size"
            :page-sizes="[5, 10, 20, 50]"
            @current-change="handlePageChange"
            @size-change="handleSizeChange"
          />
          <span v-else class="pager-note">
            类型筛选使用 GET /api/funds/type，该接口不支持服务端分页，已展示全部 {{ total }} 条。
          </span>
        </div>
      </template>
    </el-card>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" title="基金详情" size="420px" destroy-on-close>
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <el-descriptions :column="1" border>
            <el-descriptions-item label="基金 ID">{{ detail.id }}</el-descriptions-item>
            <el-descriptions-item label="基金代码">{{ detail.fundCode }}</el-descriptions-item>
            <el-descriptions-item label="基金名称">{{ detail.fundName }}</el-descriptions-item>
            <el-descriptions-item label="基金类型">{{ detail.fundType }}</el-descriptions-item>
            <el-descriptions-item label="单位净值">
              {{ Number(detail.nav).toFixed(4) }}
            </el-descriptions-item>
            <el-descriptions-item label="基金状态">
              <el-tag size="small" :type="detail.status === 1 ? 'success' : 'info'">
                {{ detail.status === 1 ? '正常' : '停用' }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">
              {{ formatTime(detail.createTime) }}
            </el-descriptions-item>
            <el-descriptions-item label="更新时间">
              {{ formatTime(detail.updateTime) }}
            </el-descriptions-item>
          </el-descriptions>
          <div class="detail-source">
            数据来源：GET /api/funds/{{ detail.id }}（后端 Redis 缓存）
          </div>
        </template>
        <el-empty v-else-if="!detailLoading" description="未获取到基金详情" />
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { getAllFunds, getFundById, getFundsByPage, getFundsByType } from '@/api/fund'
import type { FundInfo } from '@/types'

const loading = ref(false)
const listError = ref(false)
const funds = ref<FundInfo[]>([])
const total = ref(0)
const page = ref(1)
const size = ref(10)

const typeFilter = ref('')
const typeOptions = ref<string[]>([])

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<FundInfo | null>(null)

function formatTime(t?: string): string {
  if (!t) return '—'
  return t.replace('T', ' ').slice(0, 19)
}

// 类型选项来自真实接口 /api/funds 去重，不硬编码
async function loadTypeOptions() {
  try {
    const all = await getAllFunds()
    const set = new Set<string>()
    ;(all || []).forEach((f) => {
      if (f.fundType) set.add(f.fundType)
    })
    typeOptions.value = Array.from(set)
  } catch {
    typeOptions.value = []
  }
}

async function loadList() {
  loading.value = true
  listError.value = false
  try {
    if (typeFilter.value) {
      // 类型筛选：后端 /api/funds/type 不分页，直接展示全部匹配结果
      const data = await getFundsByType(typeFilter.value)
      funds.value = data || []
      total.value = funds.value.length
    } else {
      const data = await getFundsByPage(page.value, size.value)
      const totalPages = data.totalPages || 1
      if (page.value > totalPages) {
        // 当前页越界（数据减少）时回到最后一页重新请求
        page.value = totalPages
        const fixed = await getFundsByPage(page.value, size.value)
        funds.value = fixed.records || []
        total.value = fixed.total
      } else {
        funds.value = data.records || []
        total.value = data.total
      }
    }
  } catch {
    listError.value = true
    funds.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function handleSearch() {
  page.value = 1
  loadList()
}

function handleReset() {
  typeFilter.value = ''
  page.value = 1
  size.value = 10
  loadList()
}

function handlePageChange(p: number) {
  page.value = p
  loadList()
}

function handleSizeChange(s: number) {
  size.value = s
  page.value = 1
  loadList()
}

function handleRowClick(row: FundInfo) {
  openDetail(row.id)
}

async function openDetail(id: number) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getFundById(id)
  } catch {
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

onMounted(() => {
  loadTypeOptions()
  loadList()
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
  flex-wrap: wrap;
}
.field-label {
  font-size: 14px;
  color: #606266;
}
.type-select {
  width: 180px;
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
.pager-note {
  font-size: 12px;
  color: #909399;
}
.error-block {
  padding: 8px 0;
}
.retry-btn {
  margin-top: 12px;
}
.detail-body {
  min-height: 120px;
}
.detail-source {
  margin-top: 16px;
  font-size: 12px;
  color: #909399;
}
</style>
