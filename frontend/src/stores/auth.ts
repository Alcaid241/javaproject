/** 文件职责：提供 stores\auth.ts 对应的前端基础能力。 */
import { defineStore } from 'pinia'
import { ref } from 'vue'
import * as authApi from '../api/auth'
import { clearAccessToken, getAccessToken, saveAccessToken } from '../api/http'
import type { CurrentUser } from '../types/auth'

export const useAuthStore = defineStore('auth', () => {
  const user = ref<CurrentUser | null>(null)
  const initialized = ref(false)

  async function initialize(force = false) {
    if (initialized.value && !force) {
      return
    }

    try {
      if (getAccessToken()) {
        user.value = await authApi.getCurrentUser()
      }
    } catch {
      clearAccessToken()
      user.value = null
    } finally {
      initialized.value = true
    }
  }

  async function login(username: string, password: string, remember: boolean) {
    const result = await authApi.login(username, password)
    saveAccessToken(result.accessToken, remember)
    user.value = result.user
    initialized.value = true
  }

  async function register(username: string, password: string, nickname: string) {
    await authApi.register(username, password, nickname)
  }

  async function logout() {
    try {
      if (getAccessToken()) {
        await authApi.logout()
      }
    } finally {
      clearAccessToken()
      user.value = null
      initialized.value = true
    }
  }

  return { user, initialized, initialize, login, register, logout }
})
