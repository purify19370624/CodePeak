import http from './http'

export const getAnswerAccess = (problemId) => http.get(`/api/answer/${problemId}/access`)
export const getReferenceAnswer = (problemId) => http.get(`/api/answer/${problemId}`)

export const getAdminAnswer = (problemId) => http.get(`/api/admin/problems/${problemId}/answer`)
export const updateAdminAnswer = (problemId, referenceAnswer) =>
  http.put(`/api/admin/problems/${problemId}/answer`, { referenceAnswer })
