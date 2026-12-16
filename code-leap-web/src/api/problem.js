import http from './http'

export const listProblems = (params) => http.get('/api/problem/list', { params })
export const getProblem = (id) => http.get(`/api/problem/${id}`)
export const listTags = () => http.get('/api/problem/tags')
export const listProblemTestCases = (problemId) => http.get(`/api/problem/${problemId}/test-cases`)

export const createProblem = (data) => http.post('/api/admin/problems', data)
export const updateProblem = (id, data) => http.put(`/api/admin/problems/${id}`, data)
export const deleteProblem = (id) => http.delete(`/api/admin/problems/${id}`)

export const listTestCases = (problemId) => http.get(`/api/admin/problems/${problemId}/test-cases`)
export const addTestCase = (problemId, data) => http.post(`/api/admin/problems/${problemId}/test-cases`, data)
export const updateTestCase = (problemId, caseId, data) =>
  http.put(`/api/admin/problems/${problemId}/test-cases/${caseId}`, data)
export const deleteTestCase = (problemId, caseId) =>
  http.delete(`/api/admin/problems/${problemId}/test-cases/${caseId}`)
export const importTestCases = (problemId, text) =>
  http.post(`/api/admin/problems/${problemId}/test-cases/import`, { text })

export const createTag = (data) => http.post('/api/admin/tags', data)
export const updateTag = (id, data) => http.put(`/api/admin/tags/${id}`, data)
export const deleteTag = (id) => http.delete(`/api/admin/tags/${id}`)
