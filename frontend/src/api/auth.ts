/** 文件职责：封装对应后端接口的请求、响应类型和错误传播。 */
import type { CurrentUser, LoginResult } from '../types/auth'
import { authorizedFetch, readApiData } from './http'

export async function login(username: string, password: string) {
  const response = await fetch('/api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password }),
  })
  return readApiData<LoginResult>(response)
}

export async function register(username: string, password: string, nickname: string) {
  const response = await fetch('/api/auth/register', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password, nickname }),
  })
  return readApiData<CurrentUser>(response)
}

export async function getCurrentUser() {
  const response = await authorizedFetch('/api/auth/me')
  return readApiData<CurrentUser>(response)
}

export async function logout() {
  const response = await authorizedFetch('/api/auth/logout', { method: 'POST' })
  return readApiData<null>(response)
}
