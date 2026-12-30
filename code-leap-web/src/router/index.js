import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layouts/MainLayout.vue'
import { useUserStore } from '../stores/user'
import { isAdminPortal } from '../utils/portal'

export const routes = [
  { path: '/admin/login', name: 'admin-login', meta: { public: true, adminLogin: true }, component: () => import('../views/auth/LoginView.vue') },
  { path: '/login', name: 'login', meta: { public: true }, component: () => import('../views/auth/LoginView.vue') },
  { path: '/register', name: 'register', meta: { public: true }, component: () => import('../views/auth/RegisterView.vue') },
  { path: '/forgot-password', name: 'forgot-password', meta: { public: true }, component: () => import('../views/auth/ForgotPasswordView.vue') },
  {
    path: '/',
    component: MainLayout,
    children: [
      { path: '', name: 'problem-list', component: () => import('../views/problem/ProblemList.vue') },
      { path: 'problems/:id', name: 'problem-detail', component: () => import('../views/problem/ProblemDetail.vue') },
      { path: 'submissions', redirect: '/profile' },
      { path: 'submissions/:id', component: () => import('../views/judge/LegacySubmissionRedirect.vue') },
      { path: 'diagnosis', name: 'diagnosis', component: () => import('../views/diagnosis/DiagnosisList.vue') },
      { path: 'analytics', redirect: { path: '/', query: { view: 'analytics' } } },
      { path: 'recommendation', name: 'recommendation', redirect: { path: '/', query: { view: 'recommendation' } } },
      { path: 'profile', name: 'profile', component: () => import('../views/user/ProfileView.vue') },
      { path: 'admin', name: 'admin-dashboard', meta: { admin: true }, component: () => import('../views/admin/AdminDashboard.vue') },
      { path: 'admin/problems', name: 'admin-problems', meta: { admin: true }, component: () => import('../views/admin/ProblemManagement.vue') },
      { path: 'admin/tags', name: 'admin-tags', meta: { admin: true }, component: () => import('../views/admin/TagManagement.vue') },
      { path: 'admin/users', name: 'admin-users', meta: { admin: true }, component: () => import('../views/admin/UserManagement.vue') },
      { path: 'admin/monitor', name: 'admin-monitor', meta: { admin: true }, component: () => import('../views/admin/RuntimeMonitor.vue') },
    ],
  },
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior(to, from, savedPosition) {
    if (savedPosition) return savedPosition
    // 同一页面只同步分页 query 时保持当前位置，避免浏览器或路由把页面滚回顶部。
    if (to.path === from.path && (to.query.page !== undefined || from.query.page !== undefined)) return false
    return undefined
  },
})

// 守卫：有本地用户摘要时立即放行，由布局在后台校验；缺少摘要时才阻塞获取。
router.beforeEach(async (to) => {
  const adminPortal = isAdminPortal()
  if (adminPortal && !to.path.startsWith('/admin')) {
    return { name: 'admin-login' }
  }
  if (!adminPortal && to.path.startsWith('/admin')) {
    return { name: 'login' }
  }
  if (to.meta.public) return true
  const store = useUserStore()
  if (!store.isLogin && !(await store.restoreSession())) {
    return { name: adminPortal ? 'admin-login' : 'login', query: { redirect: to.fullPath } }
  }
  if (!store.user) {
    try {
      await store.fetchMe()
    } catch {
      return { name: adminPortal ? 'admin-login' : 'login', query: { redirect: to.fullPath } }
    }
  }
  if (to.meta.admin && !store.isAdmin) {
    if (adminPortal) {
      await store.logout()
      return { name: 'admin-login' }
    }
    return { name: 'problem-list' }
  }
  return true
})

export default router
