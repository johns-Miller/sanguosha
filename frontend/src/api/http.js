import axios from 'axios'
import { getToken } from '../utils/auth'

/** 统一的 /api 客户端：自动带登录令牌，业务错误（code !== 0）转成异常 */
export const http = axios.create({ baseURL: '/api', timeout: 15000 })

http.interceptors.request.use((cfg) => {
  const token = getToken()
  if (token) cfg.headers['X-Sgs-Token'] = token
  return cfg
})

http.interceptors.response.use(
  (res) => {
    const body = res?.data
    if (body && typeof body.code === 'number' && body.code !== 0) {
      return Promise.reject(new Error(body.message || '请求失败'))
    }
    return res
  },
  (err) => {
    const msg = err?.response?.data?.message || err.message || '网络异常'
    return Promise.reject(new Error(msg))
  }
)