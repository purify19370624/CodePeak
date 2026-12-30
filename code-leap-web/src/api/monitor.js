import http from './http'

// 错误由监控页就地展示，避免轮询失败时反复弹出全局提示。
export const getRuntimeMonitor = () => http.get('/api/admin/monitor/overview', { silent: true })
