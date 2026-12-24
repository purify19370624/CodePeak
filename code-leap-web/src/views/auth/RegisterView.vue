<template>
  <AuthShell wide title="创建练习账号" description="填写邮箱并完成验证码验证后即可注册。">
    <el-form :model="form" :rules="rules" ref="formRef" label-position="top" class="auth-form" @submit.prevent="submit">
      <div class="form-grid">
        <el-form-item label="用户名" prop="username">
          <el-input v-model="form.username" placeholder="3-50 个字符" autocomplete="username" />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="选填，默认同用户名" />
        </el-form-item>
      </div>
      <el-form-item label="邮箱" prop="email">
        <el-input v-model="form.email" placeholder="用于登录和找回密码" autocomplete="email" />
      </el-form-item>
      <el-form-item label="邮箱验证码" prop="code">
        <div class="code-row">
          <el-input
            v-model="form.code"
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
      <div class="form-grid">
        <el-form-item label="密码" prop="password">
          <el-input v-model="form.password" type="password" show-password placeholder="至少 6 位" autocomplete="new-password" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirm">
          <el-input v-model="form.confirm" type="password" show-password placeholder="再次输入密码" autocomplete="new-password" />
        </el-form-item>
      </div>
      <el-button class="submit-button" type="primary" size="large" native-type="submit" :loading="loading">
        注册
      </el-button>
      <div class="form-switch">
        <span>已经有账号？</span>
        <router-link to="/login">直接登录</router-link>
      </div>
    </el-form>
  </AuthShell>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { register } from '../../api/user'
import AuthShell from '../../components/AuthShell.vue'
import { EMAIL_PATTERN, useEmailCode } from '../../composables/useEmailCode'

const router = useRouter()
const formRef = ref()
const loading = ref(false)
const form = reactive({ username: '', password: '', confirm: '', nickname: '', email: '', code: '' })
const { countdown, sending, buttonText, requestCode } = useEmailCode('REGISTER')

const rules = {
  username: [
    { required: true, message: '请输入用户名', trigger: 'blur' },
    { min: 3, max: 50, message: '用户名长度 3-50', trigger: 'blur' },
  ],
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { pattern: EMAIL_PATTERN, message: '邮箱格式不正确', trigger: 'blur' },
  ],
  code: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '请输入 6 位验证码', trigger: 'blur' },
  ],
  password: [
    { required: true, message: '请输入密码', trigger: 'blur' },
    { min: 6, max: 64, message: '密码长度 6-64', trigger: 'blur' },
  ],
  confirm: [
    {
      validator: (rule, value, cb) => (value === form.password ? cb() : cb(new Error('两次密码不一致'))),
      trigger: 'blur',
    },
  ],
}

async function submit() {
  if (!(await formRef.value.validate().catch(() => false))) return
  loading.value = true
  try {
    await register({
      username: form.username.trim(),
      password: form.password,
      nickname: form.nickname.trim(),
      email: form.email.trim().toLowerCase(),
      code: form.code.trim(),
    })
    ElMessage.success('注册成功，请登录')
    router.push('/login')
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.form-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 0 12px;
}

@media (max-width: 560px) {
  .form-grid {
    grid-template-columns: 1fr;
  }
}
</style>
