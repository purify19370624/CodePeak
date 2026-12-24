import { computed, onUnmounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { sendEmailCode } from '../api/user'

export const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export function useEmailCode(purpose) {
  const countdown = ref(0)
  const sending = ref(false)
  let timer = null

  const buttonText = computed(() => {
    if (sending.value) return '发送中…'
    if (countdown.value > 0) return `${countdown.value}s 后重发`
    return '获取验证码'
  })

  function stopTimer() {
    if (timer) clearInterval(timer)
    timer = null
  }

  async function requestCode(rawEmail, extra = {}) {
    const email = (rawEmail || '').trim().toLowerCase()
    if (!EMAIL_PATTERN.test(email)) {
      ElMessage.warning('请输入正确的邮箱地址')
      return false
    }
    sending.value = true
    try {
      await sendEmailCode({ email, purpose, ...extra })
      countdown.value = 60
      stopTimer()
      timer = setInterval(() => {
        countdown.value -= 1
        if (countdown.value <= 0) stopTimer()
      }, 1000)
      const message = purpose === 'REGISTER'
        ? '验证码已发送，请查收邮箱'
        : purpose === 'CHANGE_PASSWORD'
          ? '验证码已发送至当前绑定邮箱'
          : purpose === 'CHANGE_EMAIL'
            ? '验证码已发送，请查收邮箱'
          : '若该邮箱已注册，验证码将发送至邮箱'
      ElMessage.success(message)
      return true
    } catch {
      return false
    } finally {
      sending.value = false
    }
  }

  onUnmounted(stopTimer)

  return { countdown, sending, buttonText, requestCode }
}
