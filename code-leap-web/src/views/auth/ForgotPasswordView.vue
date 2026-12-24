<template>
  <AuthShell title="找回密码" description="通过注册邮箱验证码设置新密码。">
    <el-form :model="form" :rules="rules" ref="formRef" label-position="top" class="auth-form" @submit.prevent="submit">
      <el-form-item label="注册邮箱" prop="email">
        <el-input v-model="form.email" size="large" autocomplete="email" placeholder="输入注册邮箱" />
      </el-form-item>
      <el-form-item label="邮箱验证码" prop="code">
        <div class="code-row">
          <el-input
            v-model="form.code"
            size="large"
            inputmode="numeric"
            maxlength="6"
            autocomplete="one-time-code"
            placeholder="6 位验证码"
          />
          <button
            class="send-code-button"
            type="button"
            :disabled="sending || countdown > 0"
            @click="requestCode(form.email)"
          >
            {{ buttonText }}
          </button>
        </div>
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input v-model="form.newPassword" size="large" type="password" show-password autocomplete="new-password" placeholder="至少 6 位" />
      </el-form-item>
      <el-form-item label="确认新密码" prop="confirm">
        <el-input v-model="form.confirm" size="large" type="password" show-password autocomplete="new-password" placeholder="再次输入新密码" />
      </el-form-item>
      <el-button class="submit-button" type="primary" size="large" native-type="submit" :loading="loading">
        重置密码
      </el-button>
      <div class="form-switch">
        <router-link to="/login">返回登录</router-link>
      </div>
    </el-form>
  </AuthShell>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { resetPassword } from '../../api/user'
import AuthShell from '../../components/AuthShell.vue'
import { EMAIL_PATTERN, useEmailCode } from '../../composables/useEmailCode'

const router = useRouter()
const formRef = ref()
const loading = ref(false)
const form = reactive({ email: '', code: '', newPassword: '', confirm: '' })
const { countdown, sending, buttonText, requestCode } = useEmailCode('RESET_PASSWORD')

const rules = {
  email: [
    { required: true, message: '请输入注册邮箱', trigger: 'blur' },
    { pattern: EMAIL_PATTERN, message: '邮箱格式不正确', trigger: 'blur' },
  ],
  code: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '请输入 6 位验证码', trigger: 'blur' },
  ],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度 6-64', trigger: 'blur' },
  ],
  confirm: [
    {
      validator: (rule, value, cb) => (value === form.newPassword ? cb() : cb(new Error('两次密码不一致'))),
      trigger: 'blur',
    },
  ],
}

async function submit() {
  if (!(await formRef.value.validate().catch(() => false))) return
  loading.value = true
  try {
    await resetPassword({
      email: form.email.trim().toLowerCase(),
      code: form.code.trim(),
      newPassword: form.newPassword,
    })
    ElMessage.success('密码已重置，请使用新密码登录')
    router.replace('/login')
  } finally {
    loading.value = false
  }
}
</script>
