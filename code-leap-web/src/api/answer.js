import http from './http'

export const getAnswerAccess = (problemId) => http.get(`/api/answer/${problemId}/access`)
export const getReferenceAnswer = (problemId) => http.get(`/api/answer/${problemId}`)
export const getProblemSolutions = (problemId, params) =>
  http.get(`/api/answer/${problemId}/solutions`, { params })
export const getProblemSolution = (solutionId) => http.get(`/api/answer/solutions/${solutionId}`)
export const publishProblemSolution = (problemId, data) =>
  http.post(`/api/answer/${problemId}/solutions`, data)
export const toggleProblemSolutionLike = (solutionId) =>
  http.post(`/api/answer/solutions/${solutionId}/like`)
export const getSolutionInteractionStats = () => http.get('/api/answer/stats')

export const getAdminAnswer = (problemId) => http.get(`/api/admin/problems/${problemId}/answer`)
export const updateAdminAnswer = (problemId, referenceAnswer) =>
  http.put(`/api/admin/problems/${problemId}/answer`, { referenceAnswer })
