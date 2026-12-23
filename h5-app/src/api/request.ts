import axios from 'axios'
import type { AxiosInstance, AxiosRequestConfig } from 'axios'
import { showToast } from 'vant'
import { NGROK_SKIP_BROWSER_WARNING_HEADERS } from './httpHeaders'

export const TOKEN_KEY = 'h5_token'
export const USERNAME_KEY = 'h5_username'

/** 认证类接口：失败属于业务提示，不能当作会话失效处理 */
const AUTH_ENDPOINTS = ['/auth/login']

declare module 'axios' {
  export interface AxiosRequestConfig {
    /** 静默请求：不在拦截器里弹全局提示，由调用方自行展示错误 */
    silent?: boolean
  }
}

const service: AxiosInstance = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || '/api',
  timeout: 15000,
  headers: { ...NGROK_SKIP_BROWSER_WARNING_HEADERS },
})

service.interceptors.request.use((config) => {
  const token = localStorage.getItem(TOKEN_KEY)
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

/** 服务端常见英文状态短语，命中时改用中文兜底文案 */
const GENERIC_SERVER_MESSAGES = [
  'Unauthorized',
  'Bad Request',
  'Forbidden',
  'Not Found',
  'Conflict',
  'Internal Server Error',
  'Method Not Allowed',
]

/** 从异常中提取可读的中文提示，供拦截器和页面内联提示共用 */
export function extractErrorMessage(error: unknown): string {
  const err = error as {
    response?: { status?: number; data?: unknown }
    code?: string
    message?: string
  }
  const status = err?.response?.status
  const data = err?.response?.data as
    | { message?: string; detail?: string; error?: string }
    | string
    | undefined

  const serverMessage =
    typeof data === 'string' ? data : data?.message || data?.detail || data?.error
  if (serverMessage && !GENERIC_SERVER_MESSAGES.includes(serverMessage)) {
    return serverMessage
  }

  if (status === 400) return '请求参数有误'
  if (status === 401) return '用户名或密码错误'
  if (status === 403) return '没有权限执行该操作'
  if (status === 404) return '请求的资源不存在'
  if (status === 409) return '数据已变化或操作已处理，请刷新后重试'
  if (status === 429) return '操作过于频繁，请稍后再试'
  if (status && status >= 500) return '服务异常，请稍后重试'
  if (err?.code === 'ECONNABORTED') return '请求超时，请检查网络后重试'
  if (err?.code === 'ERR_NETWORK' || !err?.response) return '无法连接服务，请检查网络或服务状态'
  return err?.message || '请求失败'
}

service.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status as number | undefined
    const url: string = error.config?.url || ''
    const silent = error.config?.silent === true
    const isAuthApi = AUTH_ENDPOINTS.some((endpoint) => url.includes(endpoint))

    // 会话失效：清理凭证并回到登录页（登录接口的 401 属于密码错误，不走这里）
    if (status === 401 && !isAuthApi) {
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USERNAME_KEY)
      const base = (import.meta.env.BASE_URL || '/').replace(/\/$/, '')
      const loginPath = `${base}/login`
      if (!window.location.pathname.endsWith('/login')) {
        showToast({ type: 'fail', message: '登录状态已失效，请重新登录' })
        const fullPath = `${window.location.pathname}${window.location.search}${window.location.hash}`
        const redirect = base && fullPath.startsWith(base)
          ? fullPath.slice(base.length) || '/'
          : fullPath
        window.location.href = `${loginPath}?redirect=${encodeURIComponent(redirect)}`
      }
      return Promise.reject(error)
    }

    if (!silent) {
      showToast({ type: 'fail', message: extractErrorMessage(error) })
    }
    return Promise.reject(error)
  },
)

/** 类型安全、自动解包 data 的请求方法 */
export const request = {
  get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return service.get<T>(url, config).then((res) => res.data)
  },
  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return service.post<T>(url, data, config).then((res) => res.data)
  },
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return service.put<T>(url, data, config).then((res) => res.data)
  },
  delete<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return service.delete<T>(url, config).then((res) => res.data)
  },
}

export default service
