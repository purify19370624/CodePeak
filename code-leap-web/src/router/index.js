import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layouts/MainLayout.vue'
import { useUserStore } from '../stores/user'

export const routes = [
  { path: '/login', name: 'login', meta: { public: true }, component: () => import('../views/auth/LoginView.vue') },
  { path: '/register', name: 'register', meta: { public: true }, component: () => import('../views/auth/RegisterView.vue') },
  {
    path: '/',
    component: MainLayout,
    children: [
      { path: '', name: 'problem-list', component: () => import('../views/problem/ProblemList.vue') },
      { path: 'problems/:id', name: 'problem-detail', component: () => import('../views/problem/ProblemDetail.vue') },
      { path: 'submissions/:id', name: 'judge-submission', component: () => import('../views/judge/SubmissionResult.vue') },
      { path: 'diagnosis', name: 'diagnosis', component: () => import('../views/diagnosis/DiagnosisList.vue') },
      { path: 'analytics', name: 'analytics', component: () => import('../views/analytics/AnalyticsOverview.vue') },
      { path: 'recommendation', name: 'recommendation', component: () => import('../views/recommendation/RecommendationList.vue') },
      { path: 'profile', name: 'profile', component: () => import('../views/user/ProfileView.vue') },
      { path: 'admin/problems', name: 'admin-problems', meta: { admin: true }, component: () => import('../views/admin/ProblemManagement.vue') },
      { path: 'admin/tags', name: 'admin-tags', meta: { admin: true }, component: () => import('../views/admin/TagManagement.vue') },
      { path: 'admin/users', name: 'admin-users', meta: { admin: true }, component: () => import('../views/admin/UserManagement.vue') },
    ],
  },
]

const router = createRouter({ history: createWebHistory(), routes })

// 守卫：没 token 去登录；有 token 没用户信息就先拉一次（刷新后的场景）；管理员页要 ADMIN
router.beforeEach(async (to) => {
  if (to.meta.public) return true
  const store = useUserStore()
  if (!store.isLogin) return { name: 'login', query: { redirect: to.fullPath } }
  if (!store.user) {
    try {
      await store.fetchMe()
    } catch {
      store.logout()
      return { name: 'login', query: { redirect: to.fullPath } }
    }
  }
  if (to.meta.admin && !store.isAdmin) return { name: 'problem-list' }
  return true
})

export default router
