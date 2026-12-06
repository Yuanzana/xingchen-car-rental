const TOKEN_KEY = 'cr_token'
const USER_KEY = 'cr_user'

export const getToken = () => localStorage.getItem(TOKEN_KEY) || ''
export const setToken = (t) => localStorage.setItem(TOKEN_KEY, t)
export const clearToken = () => localStorage.removeItem(TOKEN_KEY)

export const getUser = () => {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY) || 'null')
  } catch (e) {
    return null
  }
}
export const setUser = (user) => localStorage.setItem(USER_KEY, JSON.stringify(user))
export const clearUser = () => localStorage.removeItem(USER_KEY)

/**
 * 登录态失效（401）：清理本地凭证并回到登录页。带上 expired 标记，登录页据此说明原因——
 * 账号被禁用、密码被重置、角色变更（如车商审核通过）都会让旧 token 立即失效。
 */
export function redirectToLogin() {
  clearToken()
  clearUser()
  if (!location.pathname.startsWith('/login')) location.href = '/login?expired=1'
}

export function roleHome(role) {
  if (role === 'ADMIN') return '/admin'
  if (role === 'MERCHANT') return '/merchant'
  return '/'
}

export async function api(path, { method = 'GET', body, query } = {}) {
  let url = path
  if (query) {
    const pairs = Object.entries(query).filter(([, v]) => v !== '' && v !== null && v !== undefined)
    const qs = new URLSearchParams(pairs).toString()
    if (qs) url += '?' + qs
  }
  const headers = {}
  if (body) headers['Content-Type'] = 'application/json'
  if (getToken()) headers.Authorization = `Bearer ${getToken()}`

  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 15000)
  let resp
  try {
    resp = await fetch(url, {
      method,
      headers,
      body: body ? JSON.stringify(body) : undefined,
      signal: controller.signal
    })
  } catch (e) {
    throw new Error(e.name === 'AbortError' ? '请求超时，请稍后重试' : '网络异常，请检查连接')
  } finally {
    clearTimeout(timer)
  }
  if (resp.status === 401) {
    redirectToLogin()
    throw new Error('登录已失效，请重新登录')
  }
  let json
  try {
    json = await resp.json()
  } catch (e) {
    throw new Error('服务返回异常：HTTP ' + resp.status)
  }
  if (json.code !== 0) throw new Error(json.msg || '请求失败')
  return json.data
}

/**
 * 浏览器端 SSE：EventSource 不支持 POST + Authorization，所以用 fetch + ReadableStream 手工解析。
 * options.signal 供外部中断（切换会话 / 离开页面）；被外部中断时静默结束，不抛错。
 */
export async function chatStream(payload, onEvent, { signal } = {}) {
  const controller = new AbortController()
  let interrupted = false
  const onInterrupt = () => {
    interrupted = true
    controller.abort()
  }
  if (signal) signal.addEventListener('abort', onInterrupt)
  const timer = setTimeout(() => controller.abort(), 120000)
  let reader = null
  try {
    let resp
    try {
      resp = await fetch('/api/ai/chat/stream', {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          Authorization: `Bearer ${getToken()}`
        },
        body: JSON.stringify(payload),
        signal: controller.signal
      })
    } catch (e) {
      if (interrupted) return
      throw new Error(e.name === 'AbortError' ? '对话超时，请重试' : '网络异常，请检查连接')
    } finally {
      clearTimeout(timer)
    }
    if (resp.status === 401) {
      redirectToLogin()
      throw new Error('登录已过期，请重新登录')
    }
    if (!resp.ok || !resp.body) {
      let msg = `HTTP ${resp.status}`
      try {
        const data = await resp.json()
        msg = data.msg || msg
      } catch (e) {
        /* 非 JSON 错误响应 */
      }
      throw new Error(msg)
    }

    reader = resp.body.getReader()
    const decoder = new TextDecoder('utf-8')
    let buffer = ''

    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })

      let idx
      while ((idx = buffer.indexOf('\n\n')) >= 0) {
        const raw = buffer.slice(0, idx)
        buffer = buffer.slice(idx + 2)
        dispatch(raw, onEvent)
      }
    }
  } catch (e) {
    if (interrupted) return
    if (reader) throw new Error('连接中断，请重试')
    throw e
  } finally {
    if (signal) signal.removeEventListener('abort', onInterrupt)
    if (reader) reader.cancel().catch(() => {})
  }
}

function dispatch(raw, onEvent) {
  let event = 'message'
  const dataLines = []
  for (const line of raw.split('\n')) {
    if (line.startsWith('event:')) event = line.slice(6).trim()
    else if (line.startsWith('data:')) dataLines.push(line.slice(5).trim())
  }
  if (!dataLines.length) return
  const text = dataLines.join('\n')
  let data = text
  try {
    data = JSON.parse(text)
  } catch (e) {
    /* 纯文本事件保持原样 */
  }
  onEvent(event, data)
}
