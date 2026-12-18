<template>
  <AuthShell title="登录 CodeLeap" description="使用账号密码，或通过邮箱验证码登录。">
    <div class="auth-mode-switch" role="tablist" aria-label="登录方式">
      <button type="button" role="tab" :aria-selected="mode === 'password'" :class="{ active: mode === 'password' }" @click="switchMode('password')">
        密码登录
      </button>
      <button type="button" role="tab" :aria-selected="mode === 'code'" :class="{ active: mode === 'code' }" @click="switchMode('code')">
        验证码登录
      </button>
    </div>

    <el-form
      v-if="mode === 'password'"
      ref="passwordFormRef"
      :model="passwordForm"
      :rules="passwordRules"
      label-position="top"
      class="auth-form"
      @submit.prevent="submit"
    >
      <el-form-item label="用户名或邮箱" prop="account">
        <el-input v-model="passwordForm.account" size="large" autocomplete="username" placeholder="输入用户名" />
      </el-form-item>
      <el-form-item label="密码" prop="password">
        <el-input
          v-model="passwordForm.password"
          size="large"
          type="password"
          show-password
          autocomplete="current-password"
          placeholder="输入登录密码"
          @keyup.enter="submit"
        />
      </el-form-item>
      <div class="forgot-row">
        <router-link to="/forgot-password">忘记密码？</router-link>
      </div>
      <el-button class="submit-button" type="primary" size="large" native-type="submit" :loading="loading">
        登录
      </el-button>
    </el-form>

    <el-form
      v-else
      ref="codeFormRef"
      :model="codeForm"
      :rules="codeRules"
      label-position="top"
      class="auth-form"
      @submit.prevent="submit"
    >
      <el-form-item label="邮箱" prop="email">
        <el-input v-model="codeForm.email" size="large" autocomplete="email" placeholder="输入注册邮箱" />
      </el-form-item>
      <el-form-item label="验证码" prop="code">
        <div class="code-row">
          <el-input
            v-model="codeForm.code"
            size="large"
            inputmode="numeric"
            maxlength="6"
            autocomplete="one-time-code"
            placeholder="6 位验证码"
            @keyup.enter="submit"
          />
          <button
            class="send-code-button"
            type="button"
            :disabled="sending || countdown > 0"
            @click="requestCode(codeForm.email)"
          >
            {{ buttonText }}
          </button>
        </div>
      </el-form-item>
      <el-button class="submit-button" type="primary" size="large" native-type="submit" :loading="loading">
        登录
      </el-button>
    </el-form>

    <div class="form-switch">
      <span>还没有账号？</span>
      <router-link to="/register">创建一个账号</router-link>
    </div>
  </AuthShell>
</template>

<script setup>
import { nextTick, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AuthShell from '../../components/AuthShell.vue'
import { EMAIL_PATTERN, useEmailCode } from '../../composables/useEmailCode'
import { useUserStore } from '../../stores/user'

const router = useRouter()
const route = useRoute()
const store = useUserStore()
const mode = ref('password')
const passwordFormRef = ref()
const codeFormRef = ref()
const loading = ref(false)
const passwordForm = reactive({ account: '', password: '' })
const codeForm = reactive({ email: '', code: '' })
const { countdown, sending, buttonText, requestCode } = useEmailCode('LOGIN')

const passwordRules = {
  account: [{ required: true, message: '请输入用户名或邮箱', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

const codeRules = {
  email: [
    { required: true, message: '请输入邮箱', trigger: 'blur' },
    { pattern: EMAIL_PATTERN, message: '邮箱格式不正确', trigger: 'blur' },
  ],
  code: [
    { required: true, message: '请输入验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '请输入 6 位验证码', trigger: 'blur' },
  ],
}

function switchMode(nextMode) {
  mode.value = nextMode
  nextTick(() => {
    passwordFormRef.value?.clearValidate()
    codeFormRef.value?.clearValidate()
  })
}

async function submit() {
  const formRef = mode.value === 'password' ? passwordFormRef : codeFormRef
  if (!(await formRef.value.validate().catch(() => false))) return
  loading.value = true
  try {
    if (mode.value === 'password') {
      await store.login({ username: passwordForm.account.trim(), password: passwordForm.password })
    } else {
      await store.login({ email: codeForm.email.trim().toLowerCase(), code: codeForm.code.trim() })
    }
    ElMessage.success('登录成功')
    const requestedPath = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    const userRequestedPath = requestedPath && requestedPath !== '/' ? requestedPath : ''
    router.push(userRequestedPath || (store.isAdmin ? '/admin' : '/'))
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-mode-switch {
  display: grid;
  margin-bottom: 22px;
  padding: 3px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  border-radius: 8px;
  background: #f1f3f5;
}

.auth-mode-switch button {
  min-height: 36px;
  border: 0;
  border-radius: 6px;
  color: #667080;
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.auth-mode-switch button.active {
  color: #262e39;
  background: #fff;
  box-shadow: 0 1px 4px rgba(26, 34, 48, 0.1);
}

.auth-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.auth-form :deep(.el-form-item__label) {
  height: auto;
  margin-bottom: 7px;
  color: #424b58;
  font-size: 12px;
  font-weight: 650;
  line-height: 1.4;
}

.auth-form :deep(.el-input__wrapper) {
  min-height: 44px;
  padding: 0 13px;
}

.code-row {
  display: grid;
  width: 100%;
  grid-template-columns: minmax(0, 1fr) 118px;
  gap: 8px;
}

.send-code-button {
  border: 1px solid var(--cl-border-strong);
  border-radius: 6px;
  color: #4e5867;
  background: #fff;
  font-size: 12px;
  font-weight: 650;
  cursor: pointer;
}

.send-code-button:hover:not(:disabled) {
  border-color: var(--cl-accent);
  color: var(--cl-accent-dark);
}

.send-code-button:disabled {
  cursor: default;
  opacity: 0.55;
}

.forgot-row {
  display: flex;
  margin: -7px 0 16px;
  justify-content: flex-end;
}

.forgot-row a {
  color: #667080;
  font-size: 12px;
}

.forgot-row a:hover {
  color: var(--cl-accent-dark);
}

.submit-button {
  width: 100%;
  height: 44px;
  margin-top: 4px;
  font-size: 14px;
}

.form-switch {
  display: flex;
  margin-top: 22px;
  align-items: center;
  justify-content: center;
  gap: 5px;
  color: #7e8795;
  font-size: 12px;
}

.form-switch a {
  color: var(--cl-accent-dark);
  font-weight: 650;
}

.form-switch a:hover {
  text-decoration: underline;
}
</style>
