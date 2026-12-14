import axios from 'axios'
import { ElMessage } from 'element-plus'

// 空 baseURL：开发走 vite 代理，生产走 nginx 同源转发 /api
const http = axios.create({ baseURL: '', timeout: 15000 })

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

http.interceptors.response.use(
  // 后端统一响应 { code, message, data }：code 非 0 视为失败
  (res) => {
    const { code, message, data } = res.data
    if (code === 0) return data
    ElMessage.error(message)
    return Promise.reject(new Error(message))
  },
  (err) => {
    const status = err.response?.status
    // token 过期或已失效：清掉本地态回登录页，免得页面一直 401
    if (status === 401) {
      localStorage.removeItem('token')
      if (window.location.pathname !== '/login') window.location.href = '/login'
    }
    ElMessage.error(err.response?.data?.message ?? '网络错误')
    return Promise.reject(err)
  },
)

export default http
