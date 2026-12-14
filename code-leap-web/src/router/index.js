import { createRouter, createWebHistory } from 'vue-router'
import MainLayout from '../layouts/MainLayout.vue'

export const routes = [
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
    ],
  },
]

const router = createRouter({ history: createWebHistory(), routes })

export default router
