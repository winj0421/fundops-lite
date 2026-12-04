import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import Layout from '@/layout/index.vue'

// 路由表：第一批只实现运营总览，其余为占位页
const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '登录', public: true }
  },
  {
    path: '/',
    component: Layout,
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '运营总览', icon: 'Odometer' }
      },
      {
        path: 'funds',
        name: 'Funds',
        component: () => import('@/views/fund/index.vue'),
        meta: { title: '基金管理', icon: 'TrendCharts' }
      },
      {
        path: 'users',
        name: 'Users',
        component: () => import('@/views/user/index.vue'),
        meta: { title: '用户管理', icon: 'User', roles: ['ADMIN'] }
      },
      {
        path: 'orders',
        name: 'Orders',
        component: () => import('@/views/order/index.vue'),
        meta: { title: '申购订单', icon: 'ShoppingCart' }
      },
      {
        path: 'monitor',
        name: 'Monitor',
        component: () => import('@/views/monitor/index.vue'),
        meta: { title: '系统监控', icon: 'Monitor', roles: ['ADMIN'] }
      },
      {
        path: 'alerts',
        name: 'Alerts',
        component: () => import('@/views/alerts/index.vue'),
        meta: { title: '告警中心', icon: 'Bell', roles: ['ADMIN'] }
      },
      {
        path: 'logs',
        name: 'Logs',
        component: () => import('@/views/placeholder/index.vue'),
        meta: { title: '运行日志', icon: 'Document' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard'
  }
]

const router = createRouter({
  history: createWebHashHistory(),
  routes
})

// 登录守卫
router.beforeEach((to) => {
  const authStore = useAuthStore()
  if (to.meta.public) {
    // 已登录再访问登录页 → 直接进首页
    if (authStore.isLoggedIn && to.path === '/login') {
      return '/dashboard'
    }
    return true
  }
  // 受保护页面：未登录拦截到登录页，并记录来源
  if (!authStore.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  // 角色守卫：仅前端体验层拦截，真正的安全边界在后端接口鉴权
  const roles = to.meta.roles as string[] | undefined
  if (roles && roles.length > 0 && !roles.includes(authStore.role)) {
    ElMessage.warning('无权限访问该页面')
    return '/dashboard'
  }
  return true
})

router.afterEach((to) => {
  const title = (to.meta.title as string) || 'FundOps Lite'
  document.title = `${title} - FundOps Lite 基金运营管理平台`
})

export default router
