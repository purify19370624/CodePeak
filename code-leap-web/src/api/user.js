import http from './http'

export const register = (data) => http.post('/api/user/register', data)
export const login = (data) => http.post('/api/user/login', data, { skipAuthRefresh: true })
export const sendEmailCode = (data) => http.post('/api/user/email/code', data, { skipAuthRefresh: true })
export const verifyEmailChange = (data) => http.post('/api/user/email/change/verify', data)
export const changeEmail = (data) => http.put('/api/user/email', data)
export const resetPassword = (data) => http.post('/api/user/password/reset', data, { skipAuthRefresh: true })
export const logout = (config = {}) => http.post('/api/user/logout', null, config)
export const getMe = () => http.get('/api/user/me')
export const updateProfile = (data) => http.put('/api/user/profile', data)
export const uploadAvatar = (file) => {
  const data = new FormData()
  data.append('file', file)
  return http.post('/api/user/avatar', data, { timeout: 120000 })
}
export const removeAvatar = () => http.delete('/api/user/avatar')
export const changePassword = (data) => http.put('/api/user/password', data)

export const listUsers = (params) => http.get('/api/admin/users', { params })
export const listRoles = () => http.get('/api/admin/roles')
export const setUserStatus = (id, status) =>
  http.put(`/api/admin/users/${id}/status`, null, { params: { status } })
export const assignRoles = (id, roleCodes) => http.put(`/api/admin/users/${id}/roles`, { roleCodes })
export const deleteUser = (id) => http.delete(`/api/admin/users/${id}`)
