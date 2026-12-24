import http from './http'

export const getActivityHeatmap = (year) => http.get('/api/activity/heatmap', {
  params: year == null ? undefined : { year },
})
export const getProblemProgress = () => http.get('/api/activity/problem-progress')
