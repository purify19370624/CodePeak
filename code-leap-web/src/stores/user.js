import { defineStore } from 'pinia'
import { ref } from 'vue'

// 用户态占位：登录接口落地后在这里接 token 与用户信息
export const useUserStore = defineStore('user', () => {
  const token = ref('')
  return { token }
})
