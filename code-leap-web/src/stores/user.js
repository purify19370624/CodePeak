import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { getMe, login as loginApi, logout as logoutApi } from '../api/user'
import { refreshSession } from '../api/http'

const TOKEN_KEY = 'token'
const USER_KEY = 'codeleap_user'

function readStoredUser() {
  try {
    const value = JSON.parse(localStorage.getItem(USER_KEY) || 'null')
    return value && typeof value === 'object' && !Array.isArray(value) ? value : null
  } catch {
    return null
  }
}

function tokenExpiresAt(value) {
  try {
    const payload = value.split('.')[1]
    const normalized = payload.replace(/-/g, '+').replace(/_/g, '/')
    const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '=')
    return JSON.parse(atob(padded)).exp * 1000
  } catch {
    return 0
  }
}

export const useUserStore = defineStore('user', () => {
  const initialToken = localStorage.getItem(TOKEN_KEY) || ''
  const token = ref(initialToken)
  const user = ref(initialToken ? readStoredUser() : null)
  let refreshTimer = null

  const isLogin = computed(() => !!token.value)
  const isAdmin = computed(() => user.value?.roles?.includes('ADMIN') ?? false)

  async function login(form) {
    const data = await loginApi(form)
    applySession(data)
  }

  function applySession(data) {
    token.value = data.token
    localStorage.setItem(TOKEN_KEY, data.token)
    if (data.user) {
      user.value = data.user
      localStorage.setItem(USER_KEY, JSON.stringify(data.user))
    }
    scheduleRefresh(data.token)
  }

  function scheduleRefresh(value) {
    clearTimeout(refreshTimer)
    const expiresAt = tokenExpiresAt(value)
    if (!expiresAt) return
    const delay = Math.max(expiresAt - Date.now() - 60_000, 0)
    refreshTimer = setTimeout(() => {
      refreshSession()
        .then((data) => applySession(data))
        .catch(() => {})
    }, delay)
  }

  async function restoreSession() {
    if (token.value) return true
    try {
      const data = await refreshSession()
      applySession(data)
      return true
    } catch {
      clearSession()
      return false
    }
  }

  async function fetchMe() {
    updateUser(await getMe())
  }

  function updateUser(data) {
    user.value = data
    localStorage.setItem(USER_KEY, JSON.stringify(data))
  }

  function clearSession() {
    token.value = ''
    user.value = null
    clearTimeout(refreshTimer)
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  }

  async function logout() {
    try {
      await logoutApi({ silent: true, skipAuthRefresh: true })
    } finally {
      clearSession()
    }
  }

  window.addEventListener('codeleap:session-refreshed', (event) => applySession(event.detail))
  if (token.value) scheduleRefresh(token.value)

  return { token, user, isLogin, isAdmin, login, restoreSession, fetchMe, updateUser, logout }
})
