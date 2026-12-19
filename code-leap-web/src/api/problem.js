import http from './http'

const DETAIL_CACHE_TTL = 30000
const detailCache = new Map()
const detailRequests = new Map()
const testCaseCache = new Map()
const testCaseRequests = new Map()

function cachedRequest(cache, requests, key, loader) {
  const cached = cache.get(key)
  if (cached && cached.expiresAt > Date.now()) return Promise.resolve(cached.value)
  const pending = requests.get(key)
  if (pending) return pending
  const request = loader()
    .then((value) => {
      cache.set(key, { value, expiresAt: Date.now() + DETAIL_CACHE_TTL })
      return value
    })
    .finally(() => requests.delete(key))
  requests.set(key, request)
  return request
}

export const listProblems = (params) => http.get('/api/problem/list', { params })
export const getProblem = (id) => cachedRequest(
  detailCache,
  detailRequests,
  String(id),
  () => http.get(`/api/problem/${id}`),
)
export const listTags = () => http.get('/api/problem/tags')
export const getDailyProblem = () => http.get('/api/problem/daily')
export const listFavoriteFolders = () => http.get('/api/problem/favorite-folders')
export const createFavoriteFolder = (name) => http.post('/api/problem/favorite-folders', { name })
export const addFavoriteToFolder = (folderId, problemId) => http.post(`/api/problem/favorite-folders/${folderId}/problems/${problemId}`)
export const removeFavoriteFromFolder = (folderId, problemId) => http.delete(`/api/problem/favorite-folders/${folderId}/problems/${problemId}`)
export const listProblemTestCases = (problemId) => cachedRequest(
  testCaseCache,
  testCaseRequests,
  String(problemId),
  () => http.get(`/api/problem/${problemId}/test-cases`),
)

export const createProblem = (data) => http.post('/api/admin/problems', data)
export const updateProblem = (id, data) => http.put(`/api/admin/problems/${id}`, data)
export const deleteProblem = (id) => http.delete(`/api/admin/problems/${id}`)
export const listAdminProblems = (params) => http.get('/api/admin/problems', { params })
export const getAdminProblem = (id) => http.get(`/api/admin/problems/${id}`)
export const listProblemVersions = (id) => http.get(`/api/admin/problems/${id}/versions`)
export const createProblemVersion = (id) =>
  http.post(`/api/admin/problems/${id}/versions`, null, { timeout: 180000 })
export const publishProblemVersion = (id, versionId) =>
  http.post(`/api/admin/problems/${id}/versions/${versionId}/publish`)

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
