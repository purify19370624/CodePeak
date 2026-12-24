<template>
  <AuthShell
    :title="adminLogin ? '管理员登录' : '登录 CodeLeap'"
    :description="adminLogin ? '请使用具有管理员权限的账号登录后台。' : '使用账号密码，或通过邮箱验证码登录。'"
  >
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
      <div v-if="!adminLogin" class="forgot-row">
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

    <div v-if="adminLogin" class="form-switch">
      <span>普通用户请使用用户端登录</span>
      <a :href="userPortalUrl('/login')">前往用户端</a>
    </div>
    <div v-else class="form-switch">
      <span>还没有账号？</span>
      <router-link to="/register">创建一个账号</router-link>
    </div>
  </AuthShell>
</template>

<script setup>
import { computed, nextTick, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import AuthShell from '../../components/AuthShell.vue'
import { EMAIL_PATTERN, useEmailCode } from '../../composables/useEmailCode'
import { useUserStore } from '../../stores/user'
import { userPortalUrl } from '../../utils/portal'

const router = useRouter()
const route = useRoute()
const store = useUserStore()
const adminLogin = computed(() => route.meta.adminLogin === true)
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
    if (adminLogin.value && !store.isAdmin) {
      await store.logout()
      ElMessage.error('该账号没有管理员权限')
      return
    }
    ElMessage.success('登录成功')
    const requestedPath = typeof route.query.redirect === 'string' ? route.query.redirect : ''
    if (adminLogin.value) {
      const adminPath = requestedPath.startsWith('/admin') && !requestedPath.startsWith('/admin/login')
        ? requestedPath
        : '/admin'
      await router.replace(adminPath)
    } else {
      const userPath = requestedPath && requestedPath !== '/' && !requestedPath.startsWith('/admin')
        ? requestedPath
        : '/'
      await router.replace(userPath)
    }
  } finally {
    loading.value = false
  }
}
</script>

<style scoped>
.auth-mode-switch {
  display: grid;
  margin-bottom: 20px;
  padding: 4px;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  border-radius: 18px;
  background: rgba(207, 240, 255, 0.55);
  box-shadow: inset 0 1px 2px rgba(86, 157, 190, 0.08);
}

.auth-mode-switch button {
  min-height: 38px;
  border: 0;
  border-radius: 14px;
  color: #71889b;
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: color 0.18s ease, background-color 0.18s ease, box-shadow 0.18s ease;
}

.auth-mode-switch button.active {
  color: #fff;
  background: linear-gradient(45deg, #1089d3 0%, #12b1d1 100%);
  box-shadow: rgba(133, 189, 215, 0.55) 0 8px 12px -8px;
}

.forgot-row {
  display: flex;
  margin: -4px 8px 16px;
  justify-content: flex-end;
}

.forgot-row a {
  color: #0099ff;
  font-size: 11px;
  text-decoration: none;
}

.forgot-row a:hover {
  color: #087ebf;
  text-decoration: underline;
}

@media (max-width: 420px) {
  .auth-form :deep(.code-row) {
    grid-template-columns: minmax(0, 1fr) 106px;
    gap: 6px;
  }

  .auth-form :deep(.el-input__wrapper) {
    padding-inline: 15px;
  }
}
</style>
