import http from './http'

export const submitJudge = (data) => http.post('/api/judge/submit', data)
export const getJudge = (id, config = {}) => http.get(`/api/judge/${id}`, config)
export const waitForJudge = (id, config = {}) => http.get(`/api/judge/${id}/wait`, {
  timeout: 26000,
  ...config,
  params: { timeoutSeconds: 20, ...(config.params || {}) },
})
export const getJudgeHistory = (params) => http.get('/api/judge/history', { params })
