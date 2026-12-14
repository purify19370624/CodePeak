import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { getMe, login as loginApi } from '../api/user'

export const useUserStore = defineStore('user', () => {
  const token = ref(localStorage.getItem('token') || '')
  const user = ref(null)

  const isLogin = computed(() => !!token.value)
  const isAdmin = computed(() => user.value?.roles?.includes('ADMIN') ?? false)

  async function login(form) {
    const data = await loginApi(form)
    token.value = data.token
    localStorage.setItem('token', data.token)
    user.value = data.user
  }

  async function fetchMe() {
    user.value = await getMe()
  }

  // JWT 无状态，退出只需丢掉本地 token；改密码后服务端会让旧 token 失效
  function logout() {
    token.value = ''
    user.value = null
    localStorage.removeItem('token')
  }

  return { token, user, isLogin, isAdmin, login, fetchMe, logout }
})
