<template>
  <el-container class="layout-container">
    <!-- 左侧深蓝导航栏 -->
    <el-aside width="220px" class="layout-aside">
      <div class="logo">
        <el-icon :size="22" color="#60a5fa"><TrendCharts /></el-icon>
        <span class="logo-text">FundOps Lite</span>
      </div>
      <el-menu
        :default-active="activeMenu"
        background-color="#0f1e3d"
        text-color="#a6b4cf"
        active-text-color="#ffffff"
        router
        class="layout-menu"
      >
        <el-menu-item v-for="item in menuList" :key="item.path" :index="item.path">
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.title }}</span>
        </el-menu-item>
      </el-menu>
    </el-aside>

    <el-container>
      <!-- 顶部导航栏 -->
      <el-header class="layout-header">
        <div class="header-left">
          <span class="sys-title">基金运营管理平台</span>
        </div>
        <div class="header-right">
          <el-dropdown @command="onCommand">
            <span class="user-info">
              <el-icon><UserFilled /></el-icon>
              <span class="username">{{ authStore.username || '未登录' }}</span>
              <el-tag size="small" type="info" effect="plain" class="role-tag">
                {{ authStore.role || '-' }}
              </el-tag>
              <el-icon><ArrowDown /></el-icon>
            </span>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="logout">
                  <el-icon><SwitchButton /></el-icon>退出登录
                </el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </el-header>

      <!-- 主工作区 -->
      <el-main class="layout-main">
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </el-main>
    </el-container>
  </el-container>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const authStore = useAuthStore()

const activeMenu = computed(() => route.path)

// 从路由表生成菜单（取 layout 的 children），并按当前角色过滤
const menuList = computed(() => {
  const layout = router.options.routes.find((r) => r.path === '/')
  const children = layout?.children || []
  return children
    .filter((c) => c.meta?.title)
    .filter((c) => {
      const roles = c.meta?.roles as string[] | undefined
      if (!roles || roles.length === 0) return true
      return roles.includes(authStore.role)
    })
    .map((c) => ({
      path: `/${c.path}`,
      title: c.meta?.title as string,
      icon: (c.meta?.icon as string) || 'Menu'
    }))
})

async function onCommand(cmd: string) {
  if (cmd === 'logout') {
    await ElMessageBox.confirm('确认退出登录？', '提示', {
      type: 'warning',
      confirmButtonText: '退出',
      cancelButtonText: '取消'
    })
    authStore.logout()
    router.push('/login')
  }
}
</script>

<style scoped lang="scss">
.layout-container {
  height: 100vh;
}
.layout-aside {
  background: #0f1e3d;
  color: #fff;
  display: flex;
  flex-direction: column;
}
.logo {
  height: 60px;
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  border-bottom: 1px solid rgba(255, 255, 255, 0.08);
}
.logo-text {
  font-size: 18px;
  font-weight: 600;
  color: #fff;
  letter-spacing: 0.5px;
}
.layout-menu {
  border-right: none;
  flex: 1;
}
.layout-menu :deep(.el-menu-item.is-active) {
  background: #1d4ed8 !important;
}
.layout-header {
  background: #fff;
  border-bottom: 1px solid #e4e7ed;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
}
.sys-title {
  font-size: 16px;
  font-weight: 600;
  color: #1f2d3d;
}
.header-right {
  display: flex;
  align-items: center;
}
.user-info {
  display: flex;
  align-items: center;
  gap: 6px;
  cursor: pointer;
  color: #606266;
}
.username {
  font-size: 14px;
}
.role-tag {
  margin-left: 4px;
}
.layout-main {
  background: #f5f7fa;
  padding: 20px;
  overflow-y: auto;
}
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.2s ease;
}
.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>
