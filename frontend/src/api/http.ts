/** 文件职责：封装对应后端接口的请求、响应类型和错误传播。 */
const TOKEN_KEY = 'xiaozhi_access_token'

export function getAccessToken() {
  return localStorage.getItem(TOKEN_KEY) ?? sessionStorage.getItem(TOKEN_KEY)
}

export function saveAccessToken(token: string, remember: boolean) {
  clearAccessToken()
  const storage = remember ? localStorage : sessionStorage
  storage.setItem(TOKEN_KEY, token)
}

export function clearAccessToken() {
  localStorage.removeItem(TOKEN_KEY)
  sessionStorage.removeItem(TOKEN_KEY)
}

export async function authorizedFetch(input: RequestInfo | URL, init: RequestInit = {}) {
  const headers = new Headers(init.headers)
  const token = getAccessToken()

  if (token) {
    headers.set('Authorization', `Bearer ${token}`)
  }

  const response = await fetch(input, { ...init, headers })

  if (response.status === 401) {
    clearAccessToken()

    if (window.location.pathname !== '/login') {
      const redirect = encodeURIComponent(window.location.pathname)
      window.location.assign(`/login?redirect=${redirect}`)
    }
  }

  return response
}

export async function readApiData<T>(response: Response): Promise<T> {
  const payload = await response.json() as {
    code: number
    message: string
    data: T
  }

  if (!response.ok) {
    throw new Error(payload.message || `请求失败：${response.status}`)
  }

  return payload.data
}
