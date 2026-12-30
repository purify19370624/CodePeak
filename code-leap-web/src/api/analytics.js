import http from './http'

export const getLearningAnalytics = (params = {}) => http.get('/api/analytics/overview', { params })
export const getLearningRecommendations = () => http.get('/api/analytics/recommendations')
export const getLearningAdviceHistory = () => http.get('/api/analytics/ai-advice/history')
export const deleteLearningAdvice = (id) => http.delete(`/api/analytics/ai-advice/history/${encodeURIComponent(id)}`, { silent: true })
export const generateLearningAdvice = () => http.post('/api/analytics/ai-advice', null, {
  timeout: 90000,
  silent: true,
})
