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
      <el-form-item label="头像">
        <div class="avatar-editor">
          <el-avatar :size="88" :src="form.avatar">
            {{ (form.nickname || store.user?.username || 'U').slice(0, 1).toUpperCase() }}
          </el-avatar>
          <div>
            <div class="avatar-actions">
              <el-upload
                :show-file-list="false"
                :http-request="uploadAvatarFile"
                accept="image/jpeg,image/png,image/gif,image/webp,image/bmp,image/avif"
              >
                <el-button type="primary" :loading="uploading">更换头像</el-button>
              </el-upload>
              <el-button v-if="form.avatar" :loading="removing" @click="removeAvatarImage">移除头像</el-button>
            </div>
            <div class="avatar-hint">支持 JPG、PNG、GIF、WebP、BMP、AVIF，最大 20MB</div>
          </div>
        </div>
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
import { changePassword, removeAvatar, updateProfile, uploadAvatar } from '../../api/user'
import { useUserStore } from '../../stores/user'

const store = useUserStore()
const router = useRouter()
const formRef = ref()
const pwdRef = ref()
const saving = ref(false)
const changing = ref(false)
const uploading = ref(false)
const removing = ref(false)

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
    store.updateUser(await updateProfile(form))
    ElMessage.success('已保存')
  } finally {
    saving.value = false
  }
}

async function uploadAvatarFile({ file }) {
  if (file.size > 20 * 1024 * 1024) {
    ElMessage.warning('头像文件不能超过 20MB')
    return
  }
  uploading.value = true
  try {
    const user = await uploadAvatar(file)
    form.avatar = user.avatar
    store.updateUser(user)
    ElMessage.success('头像已更新')
  } finally {
    uploading.value = false
  }
}

async function removeAvatarImage() {
  try {
    await ElMessageBox.confirm('确定移除当前头像吗？', '移除头像', {
      type: 'warning',
      confirmButtonText: '移除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  removing.value = true
  try {
    const user = await removeAvatar()
    form.avatar = ''
    store.updateUser(user)
    ElMessage.success('头像已移除')
  } finally {
    removing.value = false
  }
}

async function changePwd() {
  if (!(await pwdRef.value.validate().catch(() => false))) return
  changing.value = true
  try {
    await changePassword({ oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    ElMessage.success('密码已修改，请重新登录')
    await store.logout()
    router.push('/login')
  } finally {
    changing.value = false
  }
}
</script>

<style scoped>
.profile {
  display: grid;
  grid-template-columns: minmax(0, 1.15fr) minmax(0, 0.85fr);
  align-items: start;
  gap: 18px;
}
.profile :deep(.el-card) {
  overflow: hidden;
  border-radius: 10px;
}
.profile :deep(.el-card__header) {
  padding: 17px 20px;
  border-bottom-color: var(--cl-border);
  background: #fbfcfd;
  color: #2d3440;
  font-size: 13px;
  font-weight: 650;
}
.profile :deep(.el-card__body) {
  padding: 22px 20px 8px;
}
.form {
  max-width: none;
}
.hint {
  margin-left: 12px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.avatar-editor {
  display: flex;
  align-items: center;
  gap: 18px;
}
.avatar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
}
.avatar-hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
@media (max-width: 820px) {
  .profile {
    grid-template-columns: 1fr;
  }
  .avatar-editor {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
