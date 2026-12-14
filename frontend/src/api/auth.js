import { http } from './http'

export const register = (data) => http.post('/auth/register', data)
export const login = (data) => http.post('/auth/login', data)
export const me = () => http.get('/auth/me')
export const relief = () => http.post('/user/relief')
export const records = (limit = 20) => http.get('/user/records', { params: { limit } })
export const beanLogs = (limit = 30) => http.get('/user/bean-logs', { params: { limit } })