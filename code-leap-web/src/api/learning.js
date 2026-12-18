import http from './http'

export const getProblemLearning = (problemId) => http.get(`/api/learning/problems/${problemId}`)
export const getLearningHint = (problemId, level) => http.get(`/api/learning/problems/${problemId}/hints/${level}`)
export const getLearningDashboard = () => http.get('/api/learning/dashboard')
export const listLearningDiagnoses = (params) => http.get('/api/learning/diagnoses', { params })
