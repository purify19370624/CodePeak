import http from './http'

export const getActivityHeatmap = () => http.get('/api/activity/heatmap')
