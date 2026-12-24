import axios from 'axios'

// 空 baseURL：开发走 vite 代理，生产走 nginx 同源转发 /api
const http = axios.create({ baseURL: '', timeout: 15000 })
let refreshRequest = null

function clearSessionAndRedirect() {
  localStorage.removeItem('token')
  localStorage.removeItem('codeleap_user')
  if (window.location.pathname !== '/login') window.location.href = '/login'
}

async function requestSessionRefresh() {
  if (!refreshRequest) {
    refreshRequest = axios.post('/api/user/refresh', null, { timeout: 15000 })
      .then((response) => {
        if (response.data?.code !== 0 || !response.data?.data?.token) {
          throw new Error(response.data?.message || '登录已过期')
        }
        const session = response.data.data
        localStorage.setItem('token', session.token)
        window.dispatchEvent(new CustomEvent('codeleap:session-refreshed', { detail: session }))
        return session
      })
      .finally(() => {
        refreshRequest = null
      })
  }
  return refreshRequest
}

export const refreshSession = () => requestSessionRefresh()

async function refreshAccessToken() {
  const session = await requestSessionRefresh()
  return session.token
}

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  // 后端统一响应 { code, message, data }：code 非 0 视为失败
  (res) => {
    if (res.config?.responseType === 'blob') return res.data
    const { code, message, data } = res.data
    if (code === 0) return data
    if (!res.config?.silent) ElMessage.error(message)
    return Promise.reject(new Error(message))
  },
  async (err) => {
    const status = err.response?.status
    const config = err.config || {}
    if (status === 401 && !config._retry && !config.skipAuthRefresh) {
      config._retry = true
      try {
        const token = await refreshAccessToken()
        config.headers = config.headers || {}
        config.headers.Authorization = `Bearer ${token}`
        return await http.request(config)
      } catch {
        clearSessionAndRedirect()
        return Promise.reject(err)
      }
    }
    if (status === 401 && !config.skipAuthRefresh) {
      clearSessionAndRedirect()
    }
    if (!err.config?.silent) ElMessage.error(err.response?.data?.message ?? '网络错误')
    return Promise.reject(err)
  },
)

export default http
