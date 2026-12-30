import http from './http'

export const getPersonalizedRecommendations = () => http.get('/api/recommendations')
