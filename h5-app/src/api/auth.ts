import { request } from './request'

export interface AuthResult {
  token: string
  username: string
}

export interface CaptchaResult {
  captchaId: string
  image: string
  expiresInSeconds: number
}

// 登录失败属于业务提示，由页面内联展示，避免和全局提示重复弹出
const SILENT = { silent: true }

export function getCaptcha(): Promise<CaptchaResult> {
  return request.get<CaptchaResult>('/auth/captcha', SILENT)
}

export function login(
  username: string,
  password: string,
  captchaId: string,
  captchaCode: string,
): Promise<AuthResult> {
  return request.post<AuthResult>(
    '/auth/login',
    { username, password, captchaId, captchaCode },
    SILENT,
  )
}

export interface AuthProfile {
  userId: number | null
  username: string
  nickname: string
  deptId: number | null
  roles: string[]
  permissions: string[]
}

export function me(): Promise<AuthProfile> {
  return request.get<AuthProfile>('/auth/me')
}

export function logout(): Promise<void> {
  return request.post<void>('/auth/logout')
}

export interface LoginDevice {
  id: number
  deviceName: string
  browser: string
  operatingSystem: string
  ipAddress: string
  loginLocation: string
  loginTime: string
}

export interface LoginDevicePage {
  items: LoginDevice[]
  total: number
  page: number
  size: number
}

export function listLoginDevices(
  page = 0,
  size = 8,
): Promise<LoginDevicePage> {
  return request.get<LoginDevicePage>('/auth/login-devices/list', {
    params: { page, size },
  })
}
