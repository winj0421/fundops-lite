import { createRouter, createWebHashHistory, type RouteRecordRaw } from 'vue-router'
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
        component: () => import('@/views/placeholder/index.vue'),
        meta: { title: '基金管理', icon: 'TrendCharts' }
      },
      {
        path: 'users',
        name: 'Users',
        component: () => import('@/views/placeholder/index.vue'),
        meta: { title: '用户管理', icon: 'User' }
      },
      {
        path: 'orders',
        name: 'Orders',
        component: () => import('@/views/placeholder/index.vue'),
        meta: { title: '申购订单', icon: 'ShoppingCart' }
      },
      {
        path: 'monitor',
        name: 'Monitor',
        component: () => import('@/views/placeholder/index.vue'),
        meta: { title: '系统监控', icon: 'Monitor' }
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
  return true
})

router.afterEach((to) => {
  const title = (to.meta.title as string) || 'FundOps Lite'
  document.title = `${title} - FundOps Lite 基金运营管理平台`
})

export default router
