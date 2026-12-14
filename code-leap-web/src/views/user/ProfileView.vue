<template>
  <div class="profile">
  <el-card>
    <template #header>基本资料</template>
    <el-form :model="form" :rules="rules" ref="formRef" label-width="80px" class="form">
      <el-form-item label="用户名">
        <el-input :model-value="store.user?.username" disabled />
      </el-form-item>
      <el-form-item label="昵称" prop="nickname">
        <el-input v-model="form.nickname" />
      </el-form-item>
      <el-form-item label="邮箱" prop="email">
        <el-input v-model="form.email" />
      </el-form-item>
      <el-form-item label="头像地址" prop="avatar">
        <el-input v-model="form.avatar" placeholder="可填图片 URL" />
      </el-form-item>
      <el-form-item label="性别">
        <el-radio-group v-model="form.gender">
          <el-radio :value="0">不填</el-radio>
          <el-radio :value="1">男</el-radio>
          <el-radio :value="2">女</el-radio>
        </el-radio-group>
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </el-form-item>
    </el-form>
  </el-card>

  <el-card>
    <template #header>修改密码</template>
    <el-form :model="pwd" :rules="pwdRules" ref="pwdRef" label-width="80px" class="form">
      <el-form-item label="原密码" prop="oldPassword">
        <el-input v-model="pwd.oldPassword" type="password" show-password />
      </el-form-item>
      <el-form-item label="新密码" prop="newPassword">
        <el-input v-model="pwd.newPassword" type="password" show-password />
      </el-form-item>
      <el-form-item label="确认密码" prop="confirm">
        <el-input v-model="pwd.confirm" type="password" show-password />
      </el-form-item>
      <el-form-item>
        <el-button type="primary" :loading="changing" @click="changePwd">修改密码</el-button>
        <span class="hint">修改后需要重新登录</span>
      </el-form-item>
    </el-form>
  </el-card>
  </div>
</template>

<script setup>
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { changePassword, updateProfile } from '../../api/user'
import { useUserStore } from '../../stores/user'

const store = useUserStore()
const router = useRouter()
const formRef = ref()
const pwdRef = ref()
const saving = ref(false)
const changing = ref(false)

const form = reactive({
  nickname: store.user?.nickname ?? '',
  email: store.user?.email ?? '',
  avatar: store.user?.avatar ?? '',
  gender: store.user?.gender ?? 0,
})
const rules = {
  nickname: [{ max: 50, message: '昵称最长 50', trigger: 'blur' }],
  email: [{ type: 'email', message: '邮箱格式不正确', trigger: 'blur' }],
}

const pwd = reactive({ oldPassword: '', newPassword: '', confirm: '' })
const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 64, message: '新密码长度 6-64', trigger: 'blur' },
  ],
  confirm: [
    {
      validator: (rule, value, cb) => (value === pwd.newPassword ? cb() : cb(new Error('两次密码不一致'))),
      trigger: 'blur',
    },
  ],
}

async function save() {
  if (!(await formRef.value.validate().catch(() => false))) return
  saving.value = true
  try {
    store.user = await updateProfile(form)
    ElMessage.success('已保存')
  } finally {
    saving.value = false
  }
}

async function changePwd() {
  if (!(await pwdRef.value.validate().catch(() => false))) return
  changing.value = true
  try {
    await changePassword({ oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    ElMessage.success('密码已修改，请重新登录')
    store.logout()
    router.push('/login')
  } finally {
    changing.value = false
  }
}
</script>

<style scoped>
.profile {
  display: flex;
  flex-direction: column;
  gap: 16px;
}
.form {
  max-width: 480px;
}
.hint {
  margin-left: 12px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
</style>
