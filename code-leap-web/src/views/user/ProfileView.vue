<template>
  <div class="profile-page">
    <div class="profile-shell">
      <aside class="profile-sidebar">
        <div class="identity-row">
          <el-avatar :size="76" :src="store.user?.avatar" class="profile-avatar">
            {{ userInitial }}
          </el-avatar>
          <div class="identity-copy">
            <h1>{{ displayName }}</h1>
            <p>@{{ store.user?.username }}</p>
            <span>CodeLeap 学习者</span>
          </div>
        </div>

        <div class="identity-actions">
          <button class="edit-button" type="button" @click="openSettings('profile')">编辑资料</button>
          <button class="more-button" type="button" aria-label="修改密码" title="账号安全" @click="openSettings('password')">
            <span />
            <span />
            <span />
          </button>
        </div>

        <p class="profile-note">把每一道题写扎实，让提交记录见证持续进步。</p>

        <div class="identity-meta">
          <span v-if="store.user?.email">
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <path d="M3 5.5h14v9H3zM3.5 6l6.5 5 6.5-5" stroke="currentColor" stroke-width="1.4" stroke-linejoin="round" />
            </svg>
            {{ store.user.email }}
          </span>
          <span>
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <circle cx="10" cy="7" r="3" stroke="currentColor" stroke-width="1.4" />
              <path d="M4.5 16c.7-2.4 2.7-3.7 5.5-3.7s4.8 1.3 5.5 3.7" stroke="currentColor" stroke-width="1.4" stroke-linecap="round" />
            </svg>
            {{ genderLabel }}
          </span>
        </div>

        <section class="sidebar-section">
          <h2>成就贡献</h2>
          <div class="achievement-list">
            <div>
              <span class="achievement-icon blue">↗</span>
              <p><small>过去一年提交</small><b>{{ activity?.totalSubmissions ?? '--' }}</b></p>
            </div>
            <div>
              <span class="achievement-icon green">✓</span>
              <p><small>累计提交天数</small><b>{{ activity?.activeDays ?? '--' }}</b></p>
            </div>
            <div>
              <span class="achievement-icon orange">★</span>
              <p><small>连续提交</small><b>{{ activity?.currentStreak ?? '--' }}</b></p>
            </div>
          </div>
        </section>

        <section class="sidebar-section">
          <h2>学习入口</h2>
          <nav class="profile-links">
            <router-link to="/diagnosis"><span>错题诊断</span><b>›</b></router-link>
            <router-link to="/analytics"><span>学情分析</span><b>›</b></router-link>
            <router-link to="/recommendation"><span>推荐练习</span><b>›</b></router-link>
          </nav>
        </section>
      </aside>

      <main class="profile-main">
        <section class="overview-strip" aria-label="过去一年提交概览">
          <div class="strip-heading">
            <span>过去一年</span>
            <strong>提交概览</strong>
          </div>
          <dl>
            <div>
              <dt>总提交</dt>
              <dd>{{ activity?.totalSubmissions ?? '--' }}</dd>
            </div>
            <div>
              <dt>提交天数</dt>
              <dd>{{ activity?.activeDays ?? '--' }}</dd>
            </div>
            <div>
              <dt>当前连续</dt>
              <dd>{{ activity?.currentStreak ?? '--' }}</dd>
            </div>
            <div>
              <dt>单日最高</dt>
              <dd>{{ activity?.maxDailyCount ?? '--' }}</dd>
            </div>
          </dl>
          <router-link to="/analytics">查看学情分析 <span aria-hidden="true">→</span></router-link>
        </section>

        <ActivityHeatmap @loaded="activity = $event" />

        <section class="recent-panel" aria-label="提交记录">
          <header class="recent-head">
            <div class="recent-tabs" role="tablist" aria-label="提交记录范围">
              <button
                id="recent-history-tab"
                type="button"
                role="tab"
                aria-controls="submission-history-panel"
                :aria-selected="historyTab === 'recent'"
                :class="{ active: historyTab === 'recent' }"
                @click="selectHistoryTab('recent')"
              >
                最近提交
              </button>
              <button
                id="all-history-tab"
                type="button"
                role="tab"
                aria-controls="submission-history-panel"
                :aria-selected="historyTab === 'all'"
                :class="{ active: historyTab === 'all' }"
                @click="selectHistoryTab('all')"
              >
                全部提交
              </button>
            </div>
            <router-link class="practice-link" to="/">继续练习 <span aria-hidden="true">→</span></router-link>
          </header>

          <div
            id="submission-history-panel"
            role="tabpanel"
            :aria-labelledby="historyTab === 'recent' ? 'recent-history-tab' : 'all-history-tab'"
          >
            <div v-if="historyLoading" class="history-loading" aria-label="正在加载提交记录">
              <span v-for="item in 4" :key="item" />
            </div>
            <div v-else-if="historyRows.length" class="history-list">
              <router-link
                v-for="item in historyRows"
                :key="item.id"
                :to="`/submissions/${item.id}`"
                class="history-row"
              >
                <span class="status-mark" :class="statusTone(item.status)" :title="item.status">{{ statusLabel(item.status) }}</span>
                <strong>{{ item.problemTitle || `题目 #${item.problemId}` }}</strong>
                <span class="history-language">{{ languageLabel(item.language) }}</span>
                <time>{{ formatTime(item.createTime) }}</time>
              </router-link>
            </div>
            <div v-else class="history-empty">
              还没有提交记录，<router-link to="/">去做第一道题</router-link>。
            </div>

            <footer v-if="historyTab === 'all' && allTotal > allPageSize" class="history-pager">
              <span>共 {{ allTotal }} 条提交</span>
              <el-pagination
                :current-page="allPage"
                :page-size="allPageSize"
                :total="allTotal"
                layout="prev, pager, next"
                small
                @current-change="changeHistoryPage"
              />
            </footer>
          </div>
        </section>
      </main>
    </div>

    <el-drawer
      v-model="settingsOpen"
      direction="rtl"
      size="min(92vw, 560px)"
      class="settings-drawer"
      :with-header="true"
    >
      <template #header>
        <div class="drawer-title">
          <strong>编辑个人主页</strong>
          <span>管理公开资料与登录密码</span>
        </div>
      </template>

      <div class="settings-tabs" role="tablist" aria-label="资料设置">
        <button type="button" role="tab" :aria-selected="settingsTab === 'profile'" :class="{ active: settingsTab === 'profile' }" @click="settingsTab = 'profile'">
          个人资料
        </button>
        <button type="button" role="tab" :aria-selected="settingsTab === 'password'" :class="{ active: settingsTab === 'password' }" @click="settingsTab = 'password'">
          账号安全
        </button>
      </div>

      <el-form
        v-if="settingsTab === 'profile'"
        ref="formRef"
        :model="form"
        :rules="rules"
        label-position="top"
        class="settings-form"
      >
        <el-form-item label="用户名">
          <el-input :model-value="store.user?.username" disabled />
        </el-form-item>
        <el-form-item label="昵称" prop="nickname">
          <el-input v-model="form.nickname" placeholder="输入昵称" />
        </el-form-item>
        <el-form-item label="邮箱" prop="email">
          <el-input v-model="form.email" placeholder="name@example.com" />
        </el-form-item>
        <el-form-item label="头像">
          <div class="drawer-avatar-editor">
            <el-avatar :size="72" :src="form.avatar">
              {{ (form.nickname || store.user?.username || 'U').slice(0, 1).toUpperCase() }}
            </el-avatar>
            <div>
              <div class="drawer-avatar-actions">
                <el-upload
                  :show-file-list="false"
                  :http-request="uploadAvatarFile"
                  accept="image/jpeg,image/png,image/gif,image/webp,image/bmp,image/avif"
                >
                  <el-button type="primary" :loading="uploading">上传头像</el-button>
                </el-upload>
                <el-button v-if="form.avatar" :loading="removing" @click="removeAvatarImage">移除头像</el-button>
              </div>
              <div class="drawer-hint">支持 JPG、PNG、GIF、WebP、BMP、AVIF，最大 20MB</div>
            </div>
          </div>
        </el-form-item>
        <el-form-item label="性别">
          <el-radio-group v-model="form.gender">
            <el-radio :value="0">保密</el-radio>
            <el-radio :value="1">男</el-radio>
            <el-radio :value="2">女</el-radio>
          </el-radio-group>
        </el-form-item>
        <div class="drawer-actions">
          <el-button @click="settingsOpen = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="save">保存资料</el-button>
        </div>
      </el-form>

      <el-form
        v-else
        ref="pwdRef"
        :model="pwd"
        :rules="pwdRules"
        label-position="top"
        class="settings-form"
      >
        <el-form-item label="原密码" prop="oldPassword">
          <el-input v-model="pwd.oldPassword" type="password" show-password placeholder="输入当前密码" />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input v-model="pwd.newPassword" type="password" show-password placeholder="至少 6 位字符" />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirm">
          <el-input v-model="pwd.confirm" type="password" show-password placeholder="再次输入新密码" />
        </el-form-item>
        <p class="password-note">修改密码后，当前会话将失效，需要使用新密码重新登录。</p>
        <div class="drawer-actions">
          <el-button @click="settingsOpen = false">取消</el-button>
          <el-button type="primary" :loading="changing" @click="changePwd">修改密码</el-button>
        </div>
      </el-form>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import ActivityHeatmap from '../../components/ActivityHeatmap.vue'
import { getJudgeHistory } from '../../api/judge'
import { changePassword, removeAvatar, updateProfile, uploadAvatar } from '../../api/user'
import { useUserStore } from '../../stores/user'
import { languageLabel } from '../../utils/problem'

const store = useUserStore()
const router = useRouter()
const displayName = computed(() => store.user?.nickname || store.user?.username || '用户')
const userInitial = computed(() => displayName.value.slice(0, 1).toUpperCase())
const genderLabel = computed(() => ({ 0: '保密', 1: '男', 2: '女' })[store.user?.gender ?? 0] || '保密')

const activity = ref(null)
const recentSubmissions = ref([])
const allSubmissions = ref([])
const historyTab = ref('recent')
const recentLoading = ref(true)
const allLoading = ref(false)
const allLoaded = ref(false)
const allTotal = ref(0)
const allPage = ref(1)
const allPageSize = 10
const historyRows = computed(() => historyTab.value === 'all' ? allSubmissions.value : recentSubmissions.value)
const historyLoading = computed(() => historyTab.value === 'all' ? allLoading.value : recentLoading.value)
const settingsOpen = ref(false)
const settingsTab = ref('profile')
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

function openSettings(tab) {
  settingsTab.value = tab
  settingsOpen.value = true
}

function statusLabel(status) {
  if (status === 'AC') return 'AC'
  if (status === 'PENDING' || status === 'JUDGING') return '…'
  return status || '—'
}

function statusTone(status) {
  if (status === 'AC') return 'accepted'
  if (status === 'PENDING' || status === 'JUDGING') return 'pending'
  return 'failed'
}

function formatTime(value) {
  if (!value) return '--'
  const date = new Date(String(value).replace(' ', 'T'))
  if (Number.isNaN(date.getTime())) return String(value).slice(5, 10)
  const now = new Date()
  if (date.toDateString() === now.toDateString()) {
    return `今天 ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  }
  return `${date.getMonth() + 1}月${date.getDate()}日`
}

async function loadRecentSubmissions() {
  recentLoading.value = true
  try {
    const page = await getJudgeHistory({ pageNum: 1, pageSize: 5 })
    recentSubmissions.value = page?.records || []
  } catch {
    recentSubmissions.value = []
  } finally {
    recentLoading.value = false
  }
}

let historyRequestId = 0

async function loadAllSubmissions(targetPage = 1) {
  const requestId = ++historyRequestId
  allLoading.value = true
  try {
    const page = await getJudgeHistory({ pageNum: targetPage, pageSize: allPageSize })
    if (requestId !== historyRequestId) return
    allSubmissions.value = page?.records || []
    allTotal.value = page?.total || 0
    allPage.value = targetPage
    allLoaded.value = true
  } catch {
    if (requestId !== historyRequestId) return
    allSubmissions.value = []
    allTotal.value = 0
  } finally {
    if (requestId === historyRequestId) allLoading.value = false
  }
}

function selectHistoryTab(tab) {
  historyTab.value = tab
  if (tab === 'all' && !allLoaded.value && !allLoading.value) loadAllSubmissions(1)
}

function changeHistoryPage(targetPage) {
  loadAllSubmissions(targetPage)
}

async function save() {
  if (!(await formRef.value.validate().catch(() => false))) return
  saving.value = true
  try {
    store.updateUser(await updateProfile(form))
    ElMessage.success('个人资料已保存')
    settingsOpen.value = false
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
    settingsOpen.value = false
    router.push('/login')
  } finally {
    changing.value = false
  }
}

onMounted(loadRecentSubmissions)
</script>

<style scoped>
.profile-page {
  min-height: calc(100vh - var(--cl-header-height));
  background: #f6f8fb;
}

.profile-shell {
  display: grid;
  width: min(1140px, calc(100% - 48px));
  margin: 0 auto;
  padding: 24px 0 58px;
  grid-template-columns: 245px minmax(0, 1fr);
  align-items: start;
  gap: 36px;
}

.profile-sidebar {
  min-width: 0;
}

.identity-row {
  display: flex;
  align-items: center;
  gap: 13px;
}

.profile-avatar {
  flex: 0 0 auto;
  border: 1px solid #dfe3e8;
  color: #fff;
  background: #ffa116;
  font-size: 24px;
  font-weight: 700;
}

.identity-copy {
  min-width: 0;
}

.identity-copy h1 {
  margin: 0;
  overflow: hidden;
  color: #262626;
  font-size: 20px;
  font-weight: 650;
  line-height: 1.25;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.identity-copy p {
  margin: 2px 0;
  overflow: hidden;
  color: #737373;
  font-size: 13px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.identity-copy span {
  color: #999;
  font-size: 11px;
}

.identity-actions {
  display: flex;
  margin-top: 15px;
  gap: 8px;
}

.edit-button,
.more-button {
  height: 34px;
  border: 0;
  border-radius: 6px;
  cursor: pointer;
}

.edit-button {
  flex: 1;
  color: #fff;
  background: #2cbb5d;
  font-size: 13px;
  font-weight: 600;
}

.edit-button:hover {
  background: #25a650;
}

.more-button {
  display: inline-flex;
  width: 36px;
  align-items: center;
  justify-content: center;
  gap: 2px;
  color: #666;
  background: #e8eaed;
}

.more-button span {
  width: 3px;
  height: 3px;
  border-radius: 50%;
  background: currentColor;
}

.profile-note {
  margin: 15px 0 12px;
  color: #555;
  font-size: 13px;
  line-height: 1.65;
}

.identity-meta {
  display: grid;
  gap: 7px;
  color: #737373;
  font-size: 12px;
}

.identity-meta span {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 7px;
  overflow-wrap: anywhere;
}

.identity-meta svg {
  width: 15px;
  height: 15px;
  flex: 0 0 auto;
  color: #5b6470;
}

.sidebar-section {
  margin-top: 22px;
  padding-top: 17px;
  border-top: 1px solid #e1e4e8;
}

.sidebar-section h2 {
  margin: 0 0 12px;
  color: #333;
  font-size: 14px;
  font-weight: 650;
}

.achievement-list {
  display: grid;
  gap: 10px;
}

.achievement-list > div {
  display: flex;
  align-items: center;
  gap: 9px;
}

.achievement-icon {
  display: grid;
  width: 18px;
  height: 18px;
  place-items: center;
  border-radius: 4px;
  color: #fff;
  font-size: 10px;
  font-weight: 700;
}

.achievement-icon.blue { background: #35a6e8; }
.achievement-icon.green { background: #2cbb5d; }
.achievement-icon.orange { background: #ffa116; }

.achievement-list p {
  display: flex;
  margin: 0;
  align-items: baseline;
  gap: 6px;
}

.achievement-list small {
  color: #888;
  font-size: 11px;
}

.achievement-list b {
  color: #444;
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.profile-links {
  display: grid;
  gap: 2px;
}

.profile-links a {
  display: flex;
  min-height: 34px;
  padding: 0 8px;
  align-items: center;
  justify-content: space-between;
  border-radius: 5px;
  color: #59616b;
  font-size: 12px;
}

.profile-links a:hover {
  color: #262626;
  background: #e9ecf0;
}

.profile-links b {
  color: #a1a7af;
  font-size: 17px;
  font-weight: 400;
}

.profile-main {
  display: grid;
  min-width: 0;
  gap: 14px;
}

.overview-strip {
  display: grid;
  min-height: 94px;
  padding: 15px 20px;
  grid-template-columns: auto 1fr auto;
  align-items: center;
  gap: 24px;
  border-radius: 8px;
  background: #fff;
}

.strip-heading {
  display: grid;
  padding-right: 22px;
  border-right: 1px solid #edf0f3;
}

.strip-heading span {
  color: #999;
  font-size: 11px;
}

.strip-heading strong {
  color: #333;
  font-size: 16px;
  font-weight: 650;
}

.overview-strip dl {
  display: grid;
  margin: 0;
  grid-template-columns: repeat(4, minmax(62px, 1fr));
  gap: 18px;
}

.overview-strip dl div {
  display: grid;
  gap: 1px;
}

.overview-strip dt {
  color: #92979e;
  font-size: 11px;
}

.overview-strip dd {
  margin: 0;
  color: #333;
  font-size: 20px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.overview-strip > a {
  color: var(--cl-action);
  font-size: 12px;
  font-weight: 550;
  white-space: nowrap;
}

.profile-main :deep(.activity-card) {
  min-width: 0;
  border-radius: 8px;
}

.recent-panel {
  overflow: hidden;
  border-radius: 8px;
  background: #fff;
}

.recent-head {
  display: flex;
  min-height: 54px;
  padding: 0 18px;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid #edf0f3;
}

.recent-tabs {
  display: flex;
  height: 54px;
  align-items: stretch;
  gap: 24px;
}

.recent-tabs button {
  position: relative;
  display: flex;
  height: 100%;
  padding: 0;
  margin: 0;
  align-items: center;
  border: 0;
  color: #7a7f86;
  background: transparent;
  cursor: pointer;
  font-size: 13px;
  font-weight: 550;
}

.recent-tabs button:hover {
  color: #444;
}

.recent-tabs button.active {
  color: #303030;
  font-weight: 650;
}

.recent-tabs button.active::after {
  position: absolute;
  right: 0;
  bottom: -1px;
  left: 0;
  height: 2px;
  background: #ffa116;
  content: '';
}

.practice-link {
  color: #2cbb5d;
  font-size: 12px;
  font-weight: 600;
}

.history-list {
  max-height: 320px;
  padding: 8px 12px 12px;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-color: #d7dbe0 transparent;
  scrollbar-gutter: stable;
  scrollbar-width: thin;
}

.history-list::-webkit-scrollbar {
  width: 6px;
}

.history-list::-webkit-scrollbar-thumb {
  border-radius: 999px;
  background: #d7dbe0;
}

.history-list::-webkit-scrollbar-track {
  background: transparent;
}

.history-row {
  display: grid;
  min-height: 43px;
  padding: 0 6px;
  grid-template-columns: 28px minmax(0, 1fr) auto 72px;
  align-items: center;
  gap: 8px;
  border-radius: 4px;
  color: #333;
}

.history-row:nth-child(odd) {
  background: #fafafa;
}

.history-row:hover {
  background: #f3f5f7;
}

.history-row strong {
  overflow: hidden;
  font-size: 13px;
  font-weight: 550;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.status-mark {
  font-size: 11px;
  font-weight: 700;
}

.status-mark.accepted { color: #2cbb5d; }
.status-mark.failed { color: #ef4743; }
.status-mark.pending { color: #ffa116; }

.history-language,
.history-row time {
  color: #999;
  font-size: 11px;
  white-space: nowrap;
}

.history-row time {
  text-align: right;
}

.history-empty {
  padding: 34px 20px 38px;
  color: #8c8c8c;
  font-size: 13px;
  text-align: center;
}

.history-empty a {
  color: var(--cl-action);
}

.history-pager {
  display: flex;
  min-height: 54px;
  padding: 8px 18px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-top: 1px solid #edf0f3;
}

.history-pager > span {
  color: #999;
  font-size: 11px;
  white-space: nowrap;
}

.history-loading {
  display: grid;
  padding: 10px 18px 16px;
  gap: 7px;
}

.history-loading span {
  height: 36px;
  border-radius: 4px;
  background: #f5f6f7;
}

.drawer-title {
  display: grid;
}

.drawer-title strong {
  color: #262626;
  font-size: 17px;
  font-weight: 650;
}

.drawer-title span {
  margin-top: 2px;
  color: #8c8c8c;
  font-size: 12px;
}

.settings-tabs {
  display: flex;
  margin-bottom: 22px;
  gap: 22px;
  border-bottom: 1px solid #e7e9ec;
}

.settings-tabs button {
  position: relative;
  padding: 0 2px 11px;
  border: 0;
  color: #777;
  background: transparent;
  cursor: pointer;
  font-size: 13px;
  font-weight: 550;
}

.settings-tabs button.active {
  color: #262626;
}

.settings-tabs button.active::after {
  position: absolute;
  right: 0;
  bottom: -1px;
  left: 0;
  height: 2px;
  background: #ffa116;
  content: '';
}

.settings-form :deep(.el-form-item) {
  margin-bottom: 18px;
}

.settings-form :deep(.el-form-item__label) {
  height: auto;
  margin-bottom: 6px;
  color: #555;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.3;
}

.drawer-avatar-editor {
  display: flex;
  align-items: center;
  gap: 16px;
}

.drawer-avatar-actions {
  display: flex;
  margin-bottom: 7px;
  align-items: center;
  gap: 8px;
}

.drawer-hint,
.password-note {
  color: #8c8c8c;
  font-size: 12px;
  line-height: 1.55;
}

.password-note {
  margin: 2px 0 20px;
}

.drawer-actions {
  display: flex;
  margin-top: 26px;
  justify-content: flex-end;
  gap: 8px;
}

@media (max-width: 980px) {
  .profile-shell {
    grid-template-columns: 210px minmax(0, 1fr);
    gap: 24px;
  }

  .overview-strip {
    grid-template-columns: 1fr auto;
  }

  .strip-heading {
    display: none;
  }
}

@media (max-width: 760px) {
  .profile-page {
    background: #fff;
  }

  .profile-shell {
    width: min(100% - 28px, 1140px);
    padding: 18px 0 40px;
    grid-template-columns: 1fr;
    gap: 18px;
  }

  .profile-sidebar {
    padding-bottom: 16px;
    border-bottom: 1px solid #e8eaed;
  }

  .identity-actions {
    max-width: 260px;
  }

  .sidebar-section {
    display: none;
  }

  .overview-strip {
    padding: 14px 15px;
    grid-template-columns: 1fr;
    gap: 12px;
  }

  .overview-strip dl {
    gap: 8px;
  }

  .overview-strip dd {
    font-size: 18px;
  }

  .overview-strip > a {
    display: none;
  }

  .history-row {
    grid-template-columns: 28px minmax(0, 1fr) 58px;
  }

  .history-language {
    display: none;
  }

  .drawer-avatar-editor {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
