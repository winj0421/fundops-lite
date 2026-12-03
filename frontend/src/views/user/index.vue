<template>
  <div class="user-page">
    <!-- 工具栏 -->
    <el-card shadow="never" class="toolbar-card">
      <div class="toolbar">
        <div class="toolbar-left">
          <span class="page-title">用户管理</span>
          <el-tag type="info" effect="plain" size="small">用户总数：接口未提供</el-tag>
        </div>
        <div class="toolbar-right">
          <el-input
            v-model="keyword"
            placeholder="输入完整用户名（精确匹配）"
            clearable
            class="search-input"
            @keyup.enter="handleSearch"
          />
          <el-button type="primary" @click="handleSearch">查询</el-button>
          <el-button @click="handleReset">重置</el-button>
        </div>
      </div>
      <div class="capability-tip">
        后端当前仅提供「按用户名精确查询」与「按 ID 查询」两个接口；暂无用户列表/分页、按姓名/手机号/角色/状态筛选、启用停用与角色调整接口。
      </div>
    </el-card>

    <!-- 结果表格 -->
    <el-card shadow="never" class="table-card">
      <div v-if="listError" class="error-block">
        <el-alert
          type="error"
          :closable="false"
          show-icon
          title="用户查询失败"
          description="请确认后端服务是否正常后重试。"
        />
        <el-button class="retry-btn" @click="handleSearch">重新查询</el-button>
      </div>

      <template v-else>
        <el-table
          v-if="searched"
          :data="users"
          v-loading="loading"
          border
          stripe
          empty-text="未找到该用户"
          @row-click="handleRowClick"
        >
          <el-table-column prop="id" label="用户 ID" width="90" />
          <el-table-column prop="username" label="用户名" min-width="140" />
          <el-table-column label="真实姓名" min-width="130">
            <template #default="{ row }">{{ row.realName || '—' }}</template>
          </el-table-column>
          <el-table-column label="手机号" min-width="130">
            <template #default="{ row }">{{ row.phone || '—' }}</template>
          </el-table-column>
          <el-table-column label="角色" width="100" align="center">
            <template #default="{ row }">
              <el-tag
                size="small"
                effect="plain"
                :type="row.role === 'ADMIN' ? 'danger' : 'info'"
              >
                {{ row.role }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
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
              <el-button link type="primary" @click.stop="openDetail(row.id)">详情</el-button>
            </template>
          </el-table-column>
        </el-table>

        <el-empty
          v-else
          description="输入完整用户名后点击查询（后端当前仅支持用户名精确查询，无用户列表接口）"
        />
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
              >
                {{ detail.role }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="状态">
              <el-tag size="small" :type="detail.status === 1 ? 'success' : 'info'">
                {{ detail.status === 1 ? '正常' : '停用' }}
              </el-tag>
            </el-descriptions-item>
            <el-descriptions-item label="创建时间">
              {{ formatTime(detail.createTime) }}
            </el-descriptions-item>
          </el-descriptions>
          <div class="detail-source">
            数据来源：GET /api/users/{{ detail.id }}（密码等敏感字段已剔除，不展示）
          </div>
        </template>
        <el-empty v-else-if="!detailLoading" description="未获取到用户详情" />
      </div>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getUserById, searchUsersByUsername } from '@/api/user'
import type { UserInfo } from '@/types'

const keyword = ref('')
const loading = ref(false)
const listError = ref(false)
const searched = ref(false)
const users = ref<UserInfo[]>([])

const detailVisible = ref(false)
const detailLoading = ref(false)
const detail = ref<UserInfo | null>(null)

function formatTime(t?: string): string {
  if (!t) return '—'
  return t.replace('T', ' ').slice(0, 19)
}

async function handleSearch() {
  const name = keyword.value.trim()
  if (!name) {
    ElMessage.warning('请输入完整用户名（后端为精确匹配）')
    return
  }
  loading.value = true
  listError.value = false
  searched.value = true
  try {
    users.value = await searchUsersByUsername(name)
  } catch {
    listError.value = true
    users.value = []
  } finally {
    loading.value = false
  }
}

function handleReset() {
  keyword.value = ''
  users.value = []
  searched.value = false
  listError.value = false
}

function handleRowClick(row: UserInfo) {
  openDetail(row.id)
}

async function openDetail(id: number) {
  detailVisible.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getUserById(id)
  } catch {
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}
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
.toolbar-right {
  display: flex;
  align-items: center;
  gap: 8px;
}
.page-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2d3d;
}
.search-input {
  width: 240px;
}
.capability-tip {
  margin-top: 10px;
  font-size: 12px;
  color: #909399;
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
.detail-body {
  min-height: 120px;
}
.detail-source {
  margin-top: 16px;
  font-size: 12px;
  color: #909399;
}
</style>
