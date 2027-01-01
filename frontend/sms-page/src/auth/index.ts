// @author 池老师：池老师出品
/// 统一认证客户端（sms-page，短信转发独立页面）
/// 复用 invest-admin 的 clientId 与本地令牌存储，与投资管理后台共享登录状态
/// 对接 invest-auth：邮箱验证码登录 + 账号密码登录（LDAP/邮箱）+ token 本地存储 + 请求自动携带 + 401 跳登录

/// 本系统 clientId（必须与 auth 注册表中的 'invest-admin' 一致）
export const CLIENT_ID = 'invest-admin'

/// 认证中心 API 前缀（本地走 Vite 代理；发布时由 VITE_AUTH_API_BASE 指向后端）
const AUTH_API = (import.meta.env.VITE_AUTH_API_BASE || '/invest/auth/api') + '/auth'

/// 宏业务 API 前缀（本地走 Vite 代理；发布时由 VITE_MACRO_API_BASE 指向后端）
export const MACRO_API_BASE = import.meta.env.VITE_MACRO_API_BASE || '/invest/macro/api'

/// 发布平台分享码：GitHub Pages 跨域调用 WorkBuddy 应用域名后端时，需用 sharecode 查询参数通过平台门禁
export const SHARE_CODE = import.meta.env.VITE_SHARECODE || ''

/// 给接口地址追加 sharecode 查询参数（未配置分享码时保持原样，已存在则替换为当前分享码）
export const withShareCode = (url: string): string => {
  // 未配置分享码直接返回原地址，本地开发零影响
  if (!SHARE_CODE) return url
  // 借助 URL 解析器按绝对地址处理查询串
  try {
    // 解析完整地址（相对地址以当前站点为基准）
    const u = new URL(url, location.origin)
    // 强制写入当前平台分享码
    u.searchParams.set('sharecode', SHARE_CODE)
    // 原本就是绝对地址时返回完整地址
    return /^https?:\/\//i.test(url) ? u.toString() : u.pathname + u.search + u.hash
  } catch (_) {
    // 解析失败时退化为简单拼接
    return url + (url.includes('?') ? '&' : '?') + `sharecode=${encodeURIComponent(SHARE_CODE)}`
  }
}

/// 给全局 fetch 的入参追加分享码（兼容字符串、URL 与 Request 三种形式）
const withShareCodeInput = (input: RequestInfo | URL): RequestInfo | URL => {
  // 未配置分享码时原样返回
  if (!SHARE_CODE) return input
  // 字符串地址直接追加参数
  if (typeof input === 'string') return withShareCode(input)
  // URL 对象转字符串后追加参数
  if (input instanceof URL) return withShareCode(input.toString())
  // Request 对象直接透传，当前页面均以字符串地址调用
  return input
}

const TOKEN_KEY = 'invest-admin-access-token'
const REFRESH_KEY = 'invest-admin-refresh-token'
const USER_KEY = 'invest-admin-user'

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

/// ---------- 认证 API ----------
async function post<T>(path: string, body: unknown): Promise<R<T>> {
  const res = await fetch(`${AUTH_API}/${path}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body)
  })
  return res.json()
}

/// 发送验证码（scene: EMAIL / PHONE）
export const sendCode = (scene: 'EMAIL' | 'PHONE', target: string) =>
  post<void>('send-code', { clientId: CLIENT_ID, scene, target })

/// 验证码登录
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
export const completeProfile = async (username: string, password: string): Promise<R<void>> => {
  const token = getToken()
  const res = await fetch(`${AUTH_API}/user/set-password`, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}`, 'X-Auth-Token': `Bearer ${token}` } : {})
    },
    body: JSON.stringify({ username, password })
  })
  return res.json()
}

/// 登出（服务端令牌入黑名单）
export const logout = async () => {
  const token = getToken()
  if (token) {
    try {
      await fetch(`${AUTH_API}/logout`, {
        method: 'POST',
        headers: { 'Authorization': `Bearer ${token}`, 'X-Auth-Token': `Bearer ${token}` }
      })
    } catch (_) {
      // 网络异常也清除本地 token
    }
  }
  clearTokens()
}

/// ---------- 请求头注入：包装原生 fetch ----------
/// 自动为所有 fetch 请求添加 Authorization；401 时清除 token 并跳转登录页
export function authFetch(url: RequestInfo | URL, init: RequestInit = {}): Promise<Response> {
  const token = getToken()
  const headers = new Headers(init.headers)
  if (token) {
    headers.set('Authorization', `Bearer ${token}`)
    headers.set('X-Auth-Token', `Bearer ${token}`)
  }
  const nextInit: RequestInit = { ...init, headers }
  return fetch(withShareCodeInput(url), nextInit).then((res) => {
    if (res.status === 401) {
      clearTokens()
      /// 跟随 Vite base，兼容本地与 GitHub Pages 子路径
      const loginUrl = `${import.meta.env.BASE_URL}login`
      if (location.pathname + location.hash !== loginUrl) {
        location.href = loginUrl
      }
    }
    return res
  })
}

/// 用包装后的 fetch 覆盖全局，使现有页面的 fetch 调用无需改动即自动携带 token
export function installAuthFetch() {
  const nativeFetch = window.fetch.bind(window)
  window.fetch = ((input: RequestInfo | URL, init?: RequestInit) => {
    const token = getToken()
    const headers = new Headers(init?.headers)
    if (token) {
      headers.set('Authorization', `Bearer ${token}`)
      headers.set('X-Auth-Token', `Bearer ${token}`)
    }
    return nativeFetch(withShareCodeInput(input), { ...init, headers }).then((res) => {
      if (res.status === 401) {
        clearTokens()
        /// 跟随 Vite base，兼容本地与 GitHub Pages 子路径
        const loginUrl = `${import.meta.env.BASE_URL}login`
        if (location.pathname !== loginUrl) {
          location.href = loginUrl
        }
      }
      return res
    })
  }) as typeof fetch
}
