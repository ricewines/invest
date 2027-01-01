/// 统一认证客户端（accounting-page）
/// 对接 invest-auth：邮箱验证码登录 + 账号密码登录（LDAP/邮箱）+ token 本地存储 + axios 自动携带 + 401 跳登录

import axios from 'axios'

/// 本系统 clientId（必须与 auth 注册表中的 'invest-accounting' 一致）
export const CLIENT_ID = 'invest-accounting'

/// 认证中心 API 前缀（本地走 Vite 代理；发布时由 VITE_AUTH_API_BASE 指向后端）
const AUTH_API = (import.meta.env.VITE_AUTH_API_BASE || '/invest/auth/api') + '/auth'

/// 发布平台分享码：GitHub Pages 跨域调用 WorkBuddy 应用域名后端时，需用 sharecode 查询参数通过平台门禁
export const SHARE_CODE = import.meta.env.VITE_SHARECODE || ''

/// 给 axios 请求配置追加 sharecode 查询参数（未配置分享码时保持原样）
const withShareCodeConfig = <T extends { params?: any }>(config: T): T => {
  // 仅在配置了分享码时追加，避免本地开发多出无意义参数
  if (SHARE_CODE) {
    // 合并已有参数并写入 sharecode，已存在时以当前分享码为准
    config.params = { ...(config.params || {}), sharecode: SHARE_CODE }
  }
  // 返回处理后的配置继续发起请求
  return config
}

const TOKEN_KEY = 'invest-accounting-access-token'
const REFRESH_KEY = 'invest-accounting-refresh-token'
const USER_KEY = 'invest-accounting-user'

export interface TokenPair {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
  userId: number
  clientId: string
  /// 资料是否已完善：false 表示邮箱注册后尚未设置用户名与密码，需跳转完善资料页
  profileCompleted?: boolean
}

export interface R<T> {
  code: number
  msg: string
  data: T
}

/// ---------- token 本地存储 ----------
export const getToken = (): string | null => localStorage.getItem(TOKEN_KEY)
export const getRefreshToken = (): string | null => localStorage.getItem(REFRESH_KEY)

export const saveTokens = (pair: TokenPair) => {
  localStorage.setItem(TOKEN_KEY, pair.accessToken)
  localStorage.setItem(REFRESH_KEY, pair.refreshToken)
  localStorage.setItem(USER_KEY, JSON.stringify({
    userId: pair.userId,
    clientId: pair.clientId,
    profileCompleted: pair.profileCompleted !== false
  }))
}

/// 是否已完善用户名与密码（旧缓存无该字段时按已完成处理）
export const isProfileCompleted = (): boolean => {
  try {
    const raw = localStorage.getItem(USER_KEY)
    if (!raw) return true
    return JSON.parse(raw).profileCompleted !== false
  } catch (_) {
    return true
  }
}

/// 完善资料成功后更新本地标记
export const markProfileCompleted = () => {
  try {
    const raw = localStorage.getItem(USER_KEY)
    const user = raw ? JSON.parse(raw) : {}
    user.profileCompleted = true
    localStorage.setItem(USER_KEY, JSON.stringify(user))
  } catch (_) {
    // 忽略本地存储异常
  }
}

export const clearTokens = () => {
  localStorage.removeItem(TOKEN_KEY)
  localStorage.removeItem(REFRESH_KEY)
  localStorage.removeItem(USER_KEY)
}

/// ---------- 认证 API（独立 axios 实例，避免触发业务请求拦截器） ----------
const authHttp = axios.create({ baseURL: AUTH_API })
// 认证请求统一追加平台分享码查询参数与业务令牌头
authHttp.interceptors.request.use((config) => {
  // 已登录时把令牌同时写入 X-Auth-Token（发布平台会覆盖 Authorization 头）
  const token = getToken()
  if (token) {
    config.headers.set('Authorization', `Bearer ${token}`)
    config.headers.set('X-Auth-Token', `Bearer ${token}`)
  }
  // 追加平台分享码查询参数
  return withShareCodeConfig(config)
})

const post = <T>(path: string, body: unknown): Promise<R<T>> =>
  authHttp.post<R<T>>(path, body).then((res) => res.data)

export const sendCode = (scene: 'EMAIL' | 'PHONE', target: string) =>
  post<void>('send-code', { clientId: CLIENT_ID, scene, target })

export const login = (scene: 'EMAIL' | 'PHONE', target: string, code: string) =>
  post<TokenPair>('login', { clientId: CLIENT_ID, scene, target, code })

/// 发送邮箱验证码（邮箱身份数据来自邮箱表；LDAP 用户需先绑定邮箱）
export const sendEmailCode = (email: string) => sendCode('EMAIL', email)

/// 邮箱验证码登录
export const loginByEmailCode = (email: string, code: string) => login('EMAIL', email, code)

/// 账号密码登录：account 支持 LDAP 用户名、本地用户名或已绑定邮箱
export const loginByPassword = (account: string, password: string) =>
  post<TokenPair>('login/password', { clientId: CLIENT_ID, account, password })

/// 邮箱验证码注册：注册成功后返回 profileCompleted=false，需进入完善资料页设置用户名与密码
export const registerByEmail = (email: string, code: string) =>
  post<TokenPair>('register/email', { clientId: CLIENT_ID, email, code })

/// 完善资料（设置用户名与密码，写入 OpenLDAP 目录）：凭访问令牌确认身份
export const completeProfile = (username: string, password: string): Promise<R<void>> => {
  const token = getToken()
  return authHttp.post<R<void>>('user/set-password', { username, password }, {
    headers: token ? { Authorization: `Bearer ${token}`, 'X-Auth-Token': `Bearer ${token}` } : {}
  }).then((res) => res.data)
}

export const logout = async () => {
  const token = getToken()
  if (token) {
    try {
      await authHttp.post('/logout', null, { headers: { Authorization: `Bearer ${token}`, 'X-Auth-Token': `Bearer ${token}` } })
    } catch (_) {
      // 忽略网络异常，本地 token 仍清除
    }
  }
  clearTokens()
}

/// 跳登录页（跟随 Vite base，兼容本地与 GitHub Pages 子路径）
export const goLogin = () => {
  clearTokens()
  /// 用构建时注入的 BASE_URL 拼接登录页地址
  const loginUrl = `${import.meta.env.BASE_URL}login`
  if (location.pathname !== loginUrl) {
    location.href = loginUrl
  }
}

/// ---------- 安装业务请求的 token 拦截器 ----------
/// 对全局 axios 实例：请求自动带 Authorization；响应 401 清 token 并跳登录
export function installAuthInterceptors() {
  axios.interceptors.request.use((config) => {
    const token = getToken()
    if (token) {
      config.headers.set('Authorization', `Bearer ${token}`)
      config.headers.set('X-Auth-Token', `Bearer ${token}`)
    }
    // 业务接口同样追加平台分享码查询参数
    return withShareCodeConfig(config)
  })

  axios.interceptors.response.use(
    (response) => response,
    (error) => {
      if (error?.response?.status === 401) {
        goLogin()
      }
      return Promise.reject(error)
    }
  )
}
