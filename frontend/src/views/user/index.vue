<template>
  <div class="user-page">
    <!-- 工具栏 -->
    <el-card shadow="never" class="toolbar-card">
      <div class="toolbar">
        <div class="toolbar-left">
          <span class="page-title">用户管理</span>
        </div>
        <div class="toolbar-right">
          <el-input
            v-model="keyword"
            placeholder="搜索用户名 / 真实姓名 / 手机号"
            clearable
            class="search-input"
            @keyup.enter="onSearch"
            @clear="onSearch"
          />
          <el-button type="primary" @click="onSearch">查询</el-button>
          <el-button @click="onReset">重置</el-button>
        </div>
      </div>
    </el-card>

    <!-- 用户列表 + 分页 -->
    <el-card shadow="never" class="table-card">
      <div v-if="listError" class="error-block">
        <el-alert
          type="error"
          :closable="false"
          show-icon
          title="用户列表加载失败"
          description="请确认后端服务是否正常后重试。"
        />
        <el-button class="retry-btn" @click="loadList">重新加载</el-button>
      </div>

      <template v-else>
        <el-table
          :data="users"
          v-loading="loading"
          border
          stripe
          empty-text="没有匹配的用户"
          height="calc(100vh - 260px)"
          @row-click="openDetail"
        >
          <el-table-column prop="id" label="ID" width="70" />
          <el-table-column prop="username" label="用户名" min-width="140" />
          <el-table-column label="真实姓名" min-width="130">
            <template #default="{ row }">{{ row.realName || '—' }}</template>
          </el-table-column>
          <el-table-column label="手机号" min-width="130">
            <template #default="{ row }">{{ row.phone || '—' }}</template>
          </el-table-column>
          <el-table-column label="角色" width="90" align="center">
            <template #default="{ row }">
              <el-tag
                size="small"
                effect="plain"
                :type="row.role === 'ADMIN' ? 'danger' : 'info'"
              >{{ row.role }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 1 ? 'success' : 'info'">
                {{ row.status === 1 ? '正常' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" min-width="160">
            <template #default="{ row }">{{ formatTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="90" align="center" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click.stop="openDetail(row)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="page"
            v-model:page-size="size"
            :page-sizes="[10, 20, 50]"
            :total="total"
            layout="total, sizes, prev, pager, next, jumper"
            background
            @size-change="loadList"
            @current-change="loadList"
          />
        </div>
      </template>
    </el-card>

    <!-- 详情抽屉 -->
    <el-drawer v-model="detailVisible" title="用户详情" size="420px" destroy-on-close>
      <div v-loading="detailLoading" class="detail-body">
        <template v-if="detail">
          <el-descriptions :column="1" border>
            <el-descriptions-item label="用户 ID">{{ detail.id }}</el-descriptions-item>
            <el-descriptions-item label="用户名">{{ detail.username }}</el-descriptions-item>
            <el-descriptions-item label="真实姓名">{{ detail.realName || '—' }}</el-descriptions-item>
            <el-descriptions-item label="手机号">{{ detail.phone || '—' }}</el-descriptions-item>
            <el-descriptions-item label="角色">
              <el-tag
                size="small"
                effect="plain"
                :type="detail.role === 'ADMIN' ? 'danger' : 'info'"
              >{{ detail.role }}</el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag size="small" :type="detail.status === 1 ? 'success' : 'info'">
                {{ detail.status === 1 ? '正常' : '停用' }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">{{ formatTime(detail.createTime) }}</el-descriptions-item>
          </el-descriptions>
        </template>
        <el-empty v-else-if="!detailLoading" description="未获取到用户详情" />
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { pageUsers, getUserById } from '@/api/user'
import type { UserInfo } from '@/types'

const keyword = ref('')
const loading = ref(false)
const listError = ref(false)

const users = ref<UserInfo[]>([])
const page = ref(1)
const size = ref(10)
const total = ref(0)

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<UserInfo | null>(null)

function formatTime(t?: string): string {
  if (!t) return '—'
  return t.replace('T', ' ').slice(0, 19)
}

async function loadList() {
  loading.value = true
  listError.value = false
  try {
    const result = await pageUsers(keyword.value, page.value, size.value)
    users.value = result.records
    total.value = result.total
  } catch {
    listError.value = true
    users.value = []
    total.value = 0
  } finally {
    loading.value = false
  }
}

function onSearch() {
  page.value = 1
  loadList()
}

function onReset() {
  keyword.value = ''
  page.value = 1
  size.value = 10
  loadList()
}

async function openDetail(row: UserInfo) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getUserById(row.id)
  } catch {
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

onMounted(loadList)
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
.page-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2d3d;
}
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.search-input {
  width: 280px;
}
.table-card {
  border-radius: 8px;
}
.error-block {
  padding: 8px 0;
}
.retry-btn {
  margin-top: 12px;
}
.pagination-bar {
  display: flex;
  justify-content: flex-end;
  margin-top: 12px;
}
.detail-body {
  min-height: 120px;
}
</style>
