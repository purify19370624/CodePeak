<template>
  <div class="profile-page">
    <div class="profile-navigation-rail">
      <UserNavigationRail />
    </div>

    <div class="profile-shell">
      <aside class="profile-sidebar">
        <div class="identity-row">
          <el-avatar :size="76" :src="store.user?.avatar" class="profile-avatar">
            {{ userInitial }}
          </el-avatar>
          <div class="identity-copy">
            <h1>{{ displayName }}</h1>
            <span>CodeLeap 学习者</span>
          </div>
        </div>

        <div class="identity-actions">
          <button class="edit-button" type="button" @click="openSettings('overview')">编辑资料</button>
          <a v-if="store.isAdmin" class="admin-return-button" :href="adminPortalUrl('/admin')">返回管理后台</a>
        </div>

        <div class="profile-signature-row">
          <div v-if="editingSignature" class="signature-inline-editor">
            <textarea
              ref="signatureInputRef"
              v-model="signatureDraft"
              maxlength="120"
              rows="3"
              placeholder="写一句话介绍自己"
              aria-label="个性签名"
              @keydown.esc.prevent="cancelSignatureEdit"
              @keydown.ctrl.enter.prevent="saveSignatureInline"
              @keydown.meta.enter.prevent="saveSignatureInline"
            />
            <div class="signature-inline-actions">
              <span>{{ signatureDraft.length }}/120</span>
              <button type="button" :disabled="savingSignature" @click="cancelSignatureEdit">取消</button>
              <button type="button" class="save" :disabled="savingSignature" @click="saveSignatureInline">
                {{ savingSignature ? '保存中…' : '保存' }}
              </button>
            </div>
          </div>
          <template v-else>
            <p class="profile-note" :class="{ empty: !store.user?.signature?.trim() }">{{ store.user?.signature?.trim() || '还没有个性签名' }}</p>
            <button class="signature-edit-button" type="button" aria-label="编辑个性签名" title="编辑个性签名" @click="startSignatureEdit">
              <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                <path d="m4 14.8.7-2.7 7.6-7.6 2.8 2.8-7.6 7.6zM11.5 5.3l2.8 2.8" stroke="currentColor" stroke-width="1.45" stroke-linecap="round" stroke-linejoin="round" />
              </svg>
            </button>
          </template>
        </div>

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
            <div class="solution-data-item">
              <span class="solution-data-icon submissions" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none"><path d="M4 18V9m5 9V5m5 13v-7m5 7V3" /><path d="m3.5 7.5 5-3 5 4 6.5-5" /></svg>
              </span>
              <div>
                <p>{{ activity?.periodLabel || (currentYear + '年') }}提交 <b>{{ activity?.totalSubmissions ?? '--' }}</b></p>
                <small>年度提交统计</small>
              </div>
            </div>
            <div class="solution-data-item">
              <span class="solution-data-icon views" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none"><path d="M2.5 12s3.5-6 9.5-6 9.5 6 9.5 6-3.5 6-9.5 6-9.5-6-9.5-6Z" /><circle cx="12" cy="12" r="2.6" /></svg>
              </span>
              <div>
                <p>阅读总数 <b>{{ formatMetric(solutionStats.totalViews) }}</b></p>
                <small>昨日 <em :class="{ positive: solutionStats.yesterdayViews > 0 }">{{ signedMetric(solutionStats.yesterdayViews) }}</em></small>
              </div>
            </div>
            <div class="solution-data-item">
              <span class="solution-data-icon likes" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none"><path d="M8 10.5 11.4 3l.7-.2c1.1 0 1.9.9 1.7 2l-.5 3.5h4.5c1.3 0 2.2 1.1 2 2.3l-1.2 6.2c-.2 1-1.1 1.7-2.1 1.7H8M8 10.5H4V19h4v-8.5Z" /></svg>
              </span>
              <div>
                <p>获得点赞 <b>{{ formatMetric(solutionStats.totalLikes) }}</b></p>
                <small>昨日 <em :class="{ positive: solutionStats.yesterdayLikes > 0 }">{{ signedMetric(solutionStats.yesterdayLikes) }}</em></small>
              </div>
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

        <section class="sidebar-section language-section">
          <h2>语言</h2>
          <div v-if="visibleLanguages.length" class="language-stats">
            <div v-for="item in visibleLanguages" :key="item.language" class="language-stat-row">
              <span>{{ languageLabel(item.language) }}</span>
              <small>解题数 <b>{{ item.solvedCount }}</b></small>
            </div>
          </div>
          <p v-else class="sidebar-data-empty">暂未统计数据</p>
          <button
            v-if="(problemProgress?.languages?.length || 0) > 3"
            class="language-more-button"
            type="button"
            @click="showAllLanguages = !showAllLanguages"
          >
            {{ showAllLanguages ? '收起' : '查看更多' }}
          </button>
        </section>

        <section class="sidebar-section skill-section">
          <h2>技能</h2>
          <div class="skill-radar-wrap">
            <div class="skill-radar" aria-label="数据结构、算法、设计、基础架构技能分布">
              <svg viewBox="0 0 180 180" aria-hidden="true">
                <circle class="radar-orbit" cx="90" cy="90" r="68" />
                <path class="radar-axis" d="M90 22v136M22 90h136" />
                <polygon :points="skillRadarPoints" />
              </svg>
              <span class="radar-top">数据结构</span>
              <span class="radar-right">设计</span>
              <span class="radar-bottom">基础架构</span>
              <span class="radar-left">算法</span>
            </div>
          </div>
          <div v-if="problemProgress?.skills?.length" class="skill-tags">
            <span v-for="skill in visibleSkills" :key="skill.name">{{ skill.name }}</span>
            <button
              v-if="problemProgress.skills.length > 12"
              class="skill-tag-toggle"
              type="button"
              @click="showAllSkills = !showAllSkills"
            >
              {{ showAllSkills ? '收起' : '查看全部' }}
            </button>
          </div>
          <p v-else class="sidebar-data-empty">通过题目后生成技能分布</p>
        </section>
      </aside>

      <main class="profile-main">
        <section
          class="problem-progress-card"
          tabindex="0"
          :aria-label="`已解答 ${problemProgress?.solvedProblems ?? 0}/${problemProgress?.totalProblems ?? 0} 题，通过率 ${(problemProgress?.passRate ?? 0).toFixed(2)}%，共 ${problemProgress?.totalSubmissions ?? 0} 次提交`"
        >
          <div class="progress-donut" :style="progressRingStyle" aria-hidden="true">
            <div class="progress-donut-inner">
              <div class="progress-solved-state">
                <strong>{{ problemProgress?.solvedProblems ?? '--' }}<small>/{{ problemProgress?.totalProblems ?? '--' }}</small></strong>
                <span><i>✓</i> 已解答</span>
              </div>
              <div class="progress-rate-state">
                <strong>{{ (problemProgress?.passRate ?? 0).toFixed(2) }}<small>%</small></strong>
                <span>通过率</span>
                <small>{{ problemProgress?.totalSubmissions ?? '--' }} 次提交</small>
              </div>
            </div>
          </div>

          <div class="difficulty-progress">
            <div class="easy">
              <strong>简单</strong>
              <span>{{ problemProgress?.solvedEasy ?? '--' }}/{{ problemProgress?.totalEasy ?? '--' }}</span>
            </div>
            <div class="medium">
              <strong>中等</strong>
              <span>{{ problemProgress?.solvedMedium ?? '--' }}/{{ problemProgress?.totalMedium ?? '--' }}</span>
            </div>
            <div class="hard">
              <strong>困难</strong>
              <span>{{ problemProgress?.solvedHard ?? '--' }}/{{ problemProgress?.totalHard ?? '--' }}</span>
            </div>
          </div>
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
          </header>

          <div
            id="submission-history-panel"
            role="tabpanel"
            :aria-labelledby="historyTab === 'recent' ? 'recent-history-tab' : 'all-history-tab'"
          >
            <div v-if="historyLoading" class="history-loading" aria-label="正在加载提交记录">
              <span v-for="item in 4" :key="item" />
            </div>
            <div v-else-if="historyLoadError && !historyRows.length" class="history-empty history-load-error">
              <span>{{ historyLoadError }}</span>
              <button type="button" @click="retryAllSubmissions">重新加载</button>
            </div>
            <div v-else-if="historyRows.length" class="history-list">
              <router-link
                v-for="item in historyRows"
                :key="item.id"
                :to="submissionDetailRoute(item.problemId, item.id)"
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

            <footer v-if="historyTab === 'all' && allLoaded" class="history-infinite-footer">
              <span v-if="allLoading">正在加载更多提交…</span>
              <button v-else-if="historyLoadError" type="button" @click="retryAllSubmissions">
                {{ historyLoadError }}，点击重试
              </button>
              <span v-else-if="allHasMore">已显示 {{ allSubmissions.length }} / {{ allTotal }} 条，继续向下滚动加载</span>
              <span v-else>已加载全部 {{ allTotal }} 条提交</span>
            </footer>
            <div
              v-if="historyTab === 'all' && allLoaded && allHasMore && !allLoading && !historyLoadError"
              ref="historySentinel"
              class="history-sentinel"
              aria-hidden="true"
            />
          </div>
        </section>
      </main>
    </div>

    <el-drawer
      v-model="settingsOpen"
      direction="rtl"
      size="min(94vw, 680px)"
      class="settings-drawer"
      :with-header="true"
    >
      <template #header>
        <div class="drawer-title">
          <strong>编辑个人主页</strong>
          <span>管理公开资料与登录密码</span>
        </div>
      </template>

      <div v-if="settingsSection === 'overview'" class="profile-editor-overview">
        <div class="editor-avatar-block">
          <el-avatar :size="104" :src="store.user?.avatar" class="editor-avatar">
            {{ userInitial }}
          </el-avatar>
          <div class="editor-avatar-actions">
            <el-upload
              :show-file-list="false"
              :http-request="uploadAvatarFile"
              accept="image/jpeg,image/png,image/gif,image/webp,image/bmp,image/avif"
            >
              <button class="avatar-action" type="button" :disabled="uploading">{{ uploading ? '上传中…' : '更换头像' }}</button>
            </el-upload>
            <button v-if="store.user?.avatar" class="avatar-action" type="button" :disabled="removing" @click="removeAvatarImage">移除</button>
          </div>
        </div>

        <section class="profile-editor-section">
          <header><h3>个人信息</h3><p>管理个人资料</p></header>
          <div class="profile-editor-card">
            <button type="button" class="profile-editor-row" @click="openSettings('identity')">
              <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="12" cy="8" r="3.4" /><path d="M5.5 20c.8-3.7 3-5.5 6.5-5.5s5.7 1.8 6.5 5.5" /></svg>
              <span><strong>昵称与简介</strong><small>{{ displayName }}</small></span><i>→</i>
            </button>
            <button type="button" class="profile-editor-row" @click="openSettings('gender')">
              <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="10" cy="9" r="4" /><path d="m13 12 6 6m-4 0h4v-4M10 3v4" /></svg>
              <span><strong>性别</strong><small>{{ genderLabel }}</small></span><i>→</i>
            </button>
          </div>
        </section>

        <section class="profile-editor-section account-section">
          <header><h3>账号与安全</h3><p>管理登录邮箱与密码</p></header>
          <div class="profile-editor-card">
            <button type="button" class="profile-editor-row" @click="openSettings('account')">
              <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M4 6h16v12H4zM4.5 7l7.5 6 7.5-6" /></svg>
              <span><strong>更改邮箱</strong><small>{{ store.user?.email || '未绑定' }}</small></span><i>→</i>
            </button>
            <button type="button" class="profile-editor-row" @click="openSettings('password')">
              <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><rect x="5" y="10" width="14" height="10" rx="2" /><path d="M8 10V7a4 4 0 0 1 8 0v3M12 14v2" /></svg>
              <span><strong>修改密码</strong><small>定期更新密码更安全</small></span><i>→</i>
            </button>
          </div>
        </section>
      </div>

      <div v-else class="profile-editor-detail">
        <header class="editor-detail-head">
          <button type="button" aria-label="返回资料设置" @click="settingsSection = 'overview'">←</button>
          <div><strong>{{ editorSectionTitle }}</strong><span>{{ editorSectionHint }}</span></div>
        </header>

        <el-form
          v-if="settingsSection === 'password'"
          ref="pwdRef"
          :model="pwd"
          :rules="pwdRules"
          label-position="top"
          class="settings-form editor-detail-form"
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
          <el-form-item label="邮箱验证码" prop="code">
            <div class="password-code-row">
              <el-input
                v-model="pwd.code"
                inputmode="numeric"
                maxlength="6"
                placeholder="发送到当前绑定邮箱的 6 位验证码"
              />
              <el-button
                :loading="pwdCodeSending"
                :disabled="!store.user?.email || pwdCodeCountdown > 0"
                @click="requestPasswordCode"
              >
                {{ pwdCodeButtonText }}
              </el-button>
            </div>
            <p v-if="!store.user?.email" class="password-code-hint">请先在“登录邮箱”中绑定邮箱后再修改密码。</p>
            <p v-else class="password-code-hint">验证码将发送至 {{ store.user.email }}</p>
          </el-form-item>
          <p class="password-note">修改密码后，当前会话将失效，需要使用新密码重新登录。</p>
          <div class="drawer-actions">
            <el-button @click="settingsSection = 'overview'">取消</el-button>
            <el-button type="primary" :loading="changing" @click="changePwd">修改密码</el-button>
          </div>
        </el-form>

        <el-form
          v-else-if="settingsSection === 'account'"
          ref="emailChangeRef"
          :model="emailChange"
          :rules="emailChangeRules"
          label-position="top"
          class="settings-form editor-detail-form"
        >
          <el-form-item label="当前登录邮箱">
            <el-input :model-value="store.user?.email || ''" disabled placeholder="未绑定" />
          </el-form-item>
          <el-form-item label="原邮箱验证码" prop="currentCode">
            <div class="password-code-row">
              <el-input
                v-model="emailChange.currentCode"
                inputmode="numeric"
                maxlength="6"
                :disabled="Boolean(emailChange.ticket)"
                placeholder="发送到当前邮箱的 6 位验证码"
              />
              <el-button
                :loading="currentEmailCodeSending"
                :disabled="!store.user?.email || Boolean(emailChange.ticket) || currentEmailCodeCountdown > 0"
                @click="requestCurrentEmailChangeCode"
              >
                {{ currentEmailCodeButtonText }}
              </el-button>
            </div>
            <p v-if="!store.user?.email" class="password-code-hint">当前账号未绑定邮箱，无法更换邮箱。</p>
            <p v-else class="password-code-hint">验证码将发送至 {{ store.user.email }}</p>
          </el-form-item>

          <template v-if="emailChange.ticket">
            <p class="password-note email-change-verified">原邮箱已验证，请填写新的登录邮箱并完成验证。</p>
            <el-form-item label="新邮箱" prop="newEmail">
              <el-input
                ref="newEmailInputRef"
                v-model="emailChange.newEmail"
                maxlength="100"
                autocomplete="email"
                placeholder="name@example.com"
                @input="clearNewEmailCode"
              />
            </el-form-item>
            <el-form-item label="新邮箱验证码" prop="newCode">
              <div class="password-code-row">
                <el-input
                  v-model="emailChange.newCode"
                  inputmode="numeric"
                  maxlength="6"
                  placeholder="发送到新邮箱的 6 位验证码"
                />
                <el-button
                  :loading="newEmailCodeSending"
                  :disabled="!emailChange.newEmail.trim() || newEmailCodeCountdown > 0"
                  @click="requestNewEmailChangeCode"
                >
                  {{ newEmailCodeButtonText }}
                </el-button>
              </div>
              <p class="password-code-hint">新邮箱不能与当前邮箱相同，且不能是已注册邮箱。</p>
            </el-form-item>
          </template>
          <p v-else class="password-note">先验证当前绑定的邮箱，验证通过后才能填写新邮箱。</p>

          <div class="drawer-actions">
            <el-button @click="settingsSection = 'overview'">取消</el-button>
            <el-button v-if="emailChange.ticket" @click="resetEmailChangeForm">重新验证原邮箱</el-button>
            <el-button
              v-if="!emailChange.ticket"
              type="primary"
              :loading="verifyingEmailChange"
              :disabled="!store.user?.email"
              @click="verifyCurrentEmail"
            >
              验证原邮箱并继续
            </el-button>
            <el-button v-else type="primary" :loading="changingEmail" @click="submitEmailChange">确认更换</el-button>
          </div>
        </el-form>

        <el-form
          v-else
          ref="formRef"
          :model="form"
          :rules="rules"
          label-position="top"
          class="settings-form editor-detail-form"
        >
          <template v-if="settingsSection === 'identity'">
            <el-form-item label="昵称" prop="nickname"><el-input v-model="form.nickname" maxlength="50" placeholder="输入昵称" /></el-form-item>
            <el-form-item label="个性签名" prop="signature">
              <el-input v-model="form.signature" type="textarea" :rows="4" maxlength="120" show-word-limit resize="vertical" placeholder="写一句话介绍自己" />
            </el-form-item>
          </template>
          <el-form-item v-else-if="settingsSection === 'gender'" label="性别">
            <el-radio-group v-model="form.gender"><el-radio :value="0">保密</el-radio><el-radio :value="1">男</el-radio><el-radio :value="2">女</el-radio></el-radio-group>
          </el-form-item>
          <div class="drawer-actions">
            <el-button @click="settingsSection = 'overview'">取消</el-button>
            <el-button type="primary" :loading="saving" @click="save">保存</el-button>
          </div>
        </el-form>
      </div>
    </el-drawer>
  </div>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import ActivityHeatmap from '../../components/ActivityHeatmap.vue'
import UserNavigationRail from '../../components/UserNavigationRail.vue'
import { getProblemProgress } from '../../api/activity'
import { getSolutionInteractionStats } from '../../api/answer'
import { getJudgeHistory } from '../../api/judge'
import { changeEmail, changePassword, removeAvatar, updateProfile, uploadAvatar, verifyEmailChange } from '../../api/user'
import { useUserStore } from '../../stores/user'
import { adminPortalUrl } from '../../utils/portal'
import { languageLabel } from '../../utils/problem'
import { submissionDetailRoute } from '../../utils/judge'
import { useEmailCode } from '../../composables/useEmailCode'

const store = useUserStore()
const router = useRouter()
const currentYear = new Date().getFullYear()
const displayName = computed(() => store.user?.nickname || store.user?.username || '用户')
const userInitial = computed(() => displayName.value.slice(0, 1).toUpperCase())
const genderLabel = computed(() => ({ 0: '保密', 1: '男', 2: '女' })[store.user?.gender ?? 0] || '保密')

const activity = ref(null)
const problemProgress = ref(null)
const solutionStats = ref({ totalViews: 0, yesterdayViews: 0, totalLikes: 0, yesterdayLikes: 0 })
const showAllLanguages = ref(false)
const showAllSkills = ref(false)
const recentSubmissions = ref([])
const allSubmissions = ref([])
const historyTab = ref('recent')
const recentLoading = ref(true)
const allLoading = ref(false)
const allLoaded = ref(false)
const historyLoadError = ref('')
const allTotal = ref(0)
const allPage = ref(0)
const allPageSize = 10
const historySentinel = ref(null)
const historyRows = computed(() => historyTab.value === 'all' ? allSubmissions.value : recentSubmissions.value)
const historyLoading = computed(() => historyTab.value === 'all'
  ? allLoading.value && !allLoaded.value
  : recentLoading.value)
const allHasMore = computed(() => allLoaded.value && allSubmissions.value.length < allTotal.value)

const visibleLanguages = computed(() => {
  const languages = problemProgress.value?.languages || []
  return showAllLanguages.value ? languages : languages.slice(0, 3)
})

const visibleSkills = computed(() => {
  const skills = problemProgress.value?.skills || []
  return showAllSkills.value ? skills : skills.slice(0, 12)
})

const skillRadarPoints = computed(() => {
  const radar = problemProgress.value?.skillRadar || {}
  // 固定阶段目标，避免用户只做过少量题时，因为自身最高值较低而直接占满某个维度。
  const axes = [
    { value: Number(radar.dataStructures ?? 0), target: 30 },
    { value: Number(radar.design ?? 0), target: 15 },
    { value: Number(radar.engineering ?? 0), target: 15 },
    { value: Number(radar.algorithms ?? 0), target: 30 },
  ]
  const baseRatio = 0.16
  const ratio = ({ value, target }) => {
    if (value <= 0) return baseRatio
    // 保留中心基线菱形；实际解题数只让对应维度从基线继续向外增长。
    return Math.min(1, baseRatio + (1 - baseRatio) * Math.log1p(value) / Math.log1p(target))
  }
  const center = 90
  const radius = 68
  return [
    `${center},${center - radius * ratio(axes[0])}`,
    `${center + radius * ratio(axes[1])},${center}`,
    `${center},${center + radius * ratio(axes[2])}`,
    `${center - radius * ratio(axes[3])},${center}`,
  ].join(' ')
})

const progressRingStyle = computed(() => {
  const data = problemProgress.value
  const groups = [
    { solved: Number(data?.solvedEasy ?? 0), total: Number(data?.totalEasy ?? 0), color: '#25abb5', track: '#d6edef' },
    { solved: Number(data?.solvedMedium ?? 0), total: Number(data?.totalMedium ?? 0), color: '#f3a008', track: '#ffe7ad' },
    { solved: Number(data?.solvedHard ?? 0), total: Number(data?.totalHard ?? 0), color: '#e85d68', track: '#ffc4c6' },
  ].filter((item) => item.total > 0)
  const total = groups.reduce((sum, item) => sum + item.total, 0)
  if (!total) return { background: '#edf0f3' }

  const stops = []
  let cursor = 0
  for (const group of groups) {
    const span = group.total / total * 360
    const end = cursor + span
    const solved = Math.min(group.total, Math.max(0, group.solved))
    const solvedEnd = cursor + span * solved / group.total
    if (solved > 0) stops.push(`${group.color} ${cursor}deg ${solvedEnd}deg`)
    if (solved < group.total) stops.push(`${group.track} ${solved > 0 ? solvedEnd : cursor}deg ${end}deg`)
    cursor = end
  }
  return { background: `conic-gradient(from -90deg, ${stops.join(', ')})` }
})
const settingsOpen = ref(false)
const settingsSection = ref('overview')
const formRef = ref()
const pwdRef = ref()
const emailChangeRef = ref()
const newEmailInputRef = ref()
const saving = ref(false)
const changing = ref(false)
const verifyingEmailChange = ref(false)
const changingEmail = ref(false)
const uploading = ref(false)
const removing = ref(false)
const editingSignature = ref(false)
const savingSignature = ref(false)
const signatureDraft = ref('')
const signatureInputRef = ref(null)

const form = reactive({
  nickname: store.user?.nickname ?? '',
  signature: store.user?.signature ?? '',
  avatar: store.user?.avatar ?? '',
  gender: store.user?.gender ?? 0,
})
const rules = {
  nickname: [{ max: 50, message: '昵称最长 50', trigger: 'blur' }],
  signature: [{ max: 120, message: '个性签名最长 120 个字符', trigger: 'blur' }],
}

const sectionMeta = computed(() => ({
  identity: ['昵称与简介', '管理昵称和个人签名'],
  gender: ['性别', '选择公开显示的个人性别'],
  account: ['更改邮箱', '验证当前邮箱后更换登录邮箱'],
  password: ['修改密码', '更新账号登录密码'],
}[settingsSection.value] || ['编辑资料', '管理个人资料']))
const editorSectionTitle = computed(() => sectionMeta.value[0])
const editorSectionHint = computed(() => sectionMeta.value[1])

const pwd = reactive({ oldPassword: '', newPassword: '', confirm: '', code: '' })
const {
  countdown: pwdCodeCountdown,
  sending: pwdCodeSending,
  buttonText: pwdCodeButtonText,
  requestCode: requestPwdCode,
} = useEmailCode('CHANGE_PASSWORD')
const {
  countdown: currentEmailCodeCountdown,
  sending: currentEmailCodeSending,
  buttonText: currentEmailCodeButtonText,
  requestCode: requestCurrentEmailCode,
} = useEmailCode('CHANGE_EMAIL')
const {
  countdown: newEmailCodeCountdown,
  sending: newEmailCodeSending,
  buttonText: newEmailCodeButtonText,
  requestCode: requestNewEmailCode,
} = useEmailCode('CHANGE_EMAIL')
const emailChange = reactive({ currentCode: '', newEmail: '', newCode: '', ticket: '' })
const emailChangeRules = {
  currentCode: [
    { required: true, message: '请输入原邮箱验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码为 6 位数字', trigger: 'blur' },
  ],
  newEmail: [
    { required: true, message: '请输入新邮箱', trigger: ['blur', 'change'] },
    { type: 'email', message: '新邮箱格式不正确', trigger: ['blur', 'change'] },
    {
      validator: (rule, value, callback) => {
        const email = (value || '').trim().toLowerCase()
        const currentEmail = (store.user?.email || '').trim().toLowerCase()
        if (email && currentEmail && email === currentEmail) {
          return callback(new Error('新邮箱不能与当前邮箱相同'))
        }
        callback()
      },
      trigger: ['blur', 'change'],
    },
  ],
  newCode: [
    { required: true, message: '请输入新邮箱验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码为 6 位数字', trigger: 'blur' },
  ],
}
const pwdRules = {
  oldPassword: [{ required: true, message: '请输入原密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: ['blur', 'change'] },
    {
      validator: (rule, value, cb) => {
        if (!value) return cb()
        if (value.length < 6 || value.length > 64) return cb(new Error('新密码长度 6-64'))
        if (value === pwd.oldPassword) return cb(new Error('新密码不能与原密码相同'))
        cb()
      },
      trigger: ['blur', 'change'],
    },
  ],
  confirm: [
    { required: true, message: '请再次输入新密码', trigger: ['blur', 'change'] },
    {
      validator: (rule, value, cb) => (value === pwd.newPassword ? cb() : cb(new Error('两次密码不一致'))),
      trigger: ['blur', 'change'],
    },
  ],
  code: [
    { required: true, message: '请输入邮箱验证码', trigger: 'blur' },
    { pattern: /^\d{6}$/, message: '验证码为 6 位数字', trigger: 'blur' },
  ],
}

async function requestPasswordCode() {
  if (!store.user?.email) return
  const valid = await pwdRef.value.validateField(['oldPassword', 'newPassword', 'confirm'])
    .catch(() => false)
  if (!valid) return
  await requestPwdCode(store.user.email, { oldPassword: pwd.oldPassword })
}

async function requestCurrentEmailChangeCode() {
  if (!store.user?.email || emailChange.ticket) return
  await requestCurrentEmailCode(store.user.email)
}

async function verifyCurrentEmail() {
  if (!(await emailChangeRef.value.validateField('currentCode').catch(() => false))) return
  verifyingEmailChange.value = true
  try {
    const result = await verifyEmailChange({ code: emailChange.currentCode.trim() })
    emailChange.ticket = result.ticket
    await nextTick()
    newEmailInputRef.value?.focus()
  } finally {
    verifyingEmailChange.value = false
  }
}

function clearNewEmailCode() {
  emailChange.newCode = ''
  emailChangeRef.value?.clearValidate('newCode')
}

async function requestNewEmailChangeCode() {
  if (!emailChange.ticket) return
  if (!(await emailChangeRef.value.validateField('newEmail').catch(() => false))) return
  await requestNewEmailCode(emailChange.newEmail.trim().toLowerCase(), { changeToken: emailChange.ticket })
}

async function submitEmailChange() {
  if (!emailChange.ticket) return
  if (!(await emailChangeRef.value.validateField(['newEmail', 'newCode']).catch(() => false))) return
  changingEmail.value = true
  try {
    const user = await changeEmail({
      ticket: emailChange.ticket,
      newEmail: emailChange.newEmail.trim().toLowerCase(),
      code: emailChange.newCode.trim(),
    })
    store.updateUser(user)
    ElMessage.success('登录邮箱已更换')
    resetEmailChangeForm()
    settingsOpen.value = false
  } finally {
    changingEmail.value = false
  }
}

function syncProfileForm() {
  const user = store.user || {}
  Object.assign(form, {
    nickname: user.nickname ?? '',
    signature: user.signature ?? '',
    avatar: user.avatar ?? '',
    gender: user.gender ?? 0,
  })
}

function profilePayload(overrides = {}) {
  const user = store.user || {}
  return {
    nickname: user.nickname ?? '',
    signature: user.signature ?? '',
    avatar: user.avatar ?? '',
    location: user.location ?? null,
    birthday: user.birthday ?? null,
    workExperience: user.workExperience ?? null,
    educationExperience: user.educationExperience ?? null,
    skillTags: user.skillTags ?? null,
    gender: user.gender ?? 0,
    ...overrides,
  }
}

async function startSignatureEdit() {
  signatureDraft.value = store.user?.signature ?? ''
  editingSignature.value = true
  await nextTick()
  signatureInputRef.value?.focus()
  signatureInputRef.value?.setSelectionRange(signatureDraft.value.length, signatureDraft.value.length)
}

function cancelSignatureEdit() {
  if (savingSignature.value) return
  editingSignature.value = false
  signatureDraft.value = store.user?.signature ?? ''
}

async function saveSignatureInline() {
  if (savingSignature.value) return
  savingSignature.value = true
  try {
    const signature = signatureDraft.value.trim()
    store.updateUser(await updateProfile(profilePayload({ signature })))
    form.signature = signature
    editingSignature.value = false
    ElMessage.success('个性签名已更新')
  } finally {
    savingSignature.value = false
  }
}

function openSettings(section = 'overview') {
  syncProfileForm()
  if (section === 'password') Object.assign(pwd, { oldPassword: '', newPassword: '', confirm: '', code: '' })
  settingsSection.value = section
  settingsOpen.value = true
}

function resetEmailChangeForm() {
  Object.assign(emailChange, { currentCode: '', newEmail: '', newCode: '', ticket: '' })
  emailChangeRef.value?.clearValidate()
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
    const page = await getJudgeHistory({ pageNum: 1, pageSize: 10 })
    recentSubmissions.value = page?.records || []
  } catch {
    recentSubmissions.value = []
  } finally {
    recentLoading.value = false
  }
}

async function loadProblemProgress() {
  try {
    problemProgress.value = await getProblemProgress()
  } catch {
    problemProgress.value = null
  }
}

async function loadSolutionStats() {
  try {
    solutionStats.value = await getSolutionInteractionStats()
  } catch {
    solutionStats.value = { totalViews: 0, yesterdayViews: 0, totalLikes: 0, yesterdayLikes: 0 }
  }
}

function formatMetric(value) {
  const count = Number(value || 0)
  if (count < 1000) return String(count)
  if (count < 1000000) return `${(count / 1000).toFixed(count >= 10000 ? 0 : 1)}K`
  return `${(count / 1000000).toFixed(1)}M`
}

function signedMetric(value) {
  const count = Number(value || 0)
  return count > 0 ? `+${formatMetric(count)}` : '0'
}

let historyRequestId = 0

async function loadAllSubmissions(targetPage = 1) {
  if (allLoading.value || (targetPage > 1 && !allHasMore.value)) return
  const requestId = ++historyRequestId
  allLoading.value = true
  historyLoadError.value = ''
  try {
    const page = await getJudgeHistory({ pageNum: targetPage, pageSize: allPageSize })
    if (requestId !== historyRequestId) return
    const records = Array.isArray(page?.records) ? page.records : []
    if (targetPage === 1) {
      allSubmissions.value = records
    } else {
      const knownIds = new Set(allSubmissions.value.map((item) => item.id))
      allSubmissions.value = [
        ...allSubmissions.value,
        ...records.filter((item) => !knownIds.has(item.id)),
      ]
    }
    allTotal.value = Math.max(Number(page?.total || 0), allSubmissions.value.length)
    allPage.value = targetPage
    allLoaded.value = true
  } catch {
    if (requestId !== historyRequestId) return
    historyLoadError.value = '提交记录加载失败'
    if (targetPage === 1) {
      allSubmissions.value = []
      allTotal.value = 0
      allPage.value = 0
      allLoaded.value = false
    }
  } finally {
    if (requestId === historyRequestId) allLoading.value = false
  }
}

function selectHistoryTab(tab) {
  historyTab.value = tab
  if (tab === 'all' && !allLoaded.value && !allLoading.value && !historyLoadError.value) {
    loadAllSubmissions(1)
  }
}

function loadMoreSubmissions() {
  if (!allHasMore.value || allLoading.value || historyLoadError.value) return
  loadAllSubmissions(allPage.value + 1)
}

function retryAllSubmissions() {
  if (allLoading.value) return
  if (allLoaded.value) loadAllSubmissions(allPage.value + 1)
  else loadAllSubmissions(1)
}

let historySentinelObserver = null

watch(historySentinel, (element, previousElement) => {
  if (previousElement) historySentinelObserver?.unobserve(previousElement)
  if (!element || typeof IntersectionObserver === 'undefined') return
  historySentinelObserver?.disconnect()
  historySentinelObserver = new IntersectionObserver((entries) => {
    if (entries.some((entry) => entry.isIntersecting)) loadMoreSubmissions()
  }, { rootMargin: '120px 0px' })
  historySentinelObserver.observe(element)
})

async function save() {
  if (!(await formRef.value.validate().catch(() => false))) return
  saving.value = true
  try {
    store.updateUser(await updateProfile(profilePayload({ ...form })))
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
    await changePassword({
      oldPassword: pwd.oldPassword,
      newPassword: pwd.newPassword,
      code: pwd.code.trim(),
    })
    ElMessage.success('密码已修改，请重新登录')
    await store.logout()
    settingsOpen.value = false
    router.push('/login')
  } finally {
    changing.value = false
  }
}

onMounted(() => {
  loadRecentSubmissions()
  loadProblemProgress()
  loadSolutionStats()
})

onBeforeUnmount(() => {
  historySentinelObserver?.disconnect()
})
</script>

<style scoped>
.profile-page {
  min-height: 100dvh;
  background: #f6f8fb;
}

.profile-navigation-rail {
  display: none;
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

@media (min-width: 1400px) {
  .profile-page {
    box-sizing: border-box;
    padding-left: 260px;
  }

  .profile-navigation-rail {
    position: fixed;
    z-index: 20;
    top: 0;
    bottom: 0;
    left: 0;
    display: block;
    width: 260px;
  }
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

.identity-copy span {
  color: #999;
  font-size: 11px;
}

.identity-actions {
  display: flex;
  margin-top: 15px;
  gap: 8px;
}

.edit-button {
  height: 34px;
  border: 0;
  border-radius: 6px;
  cursor: pointer;
  flex: 1;
  color: #fff;
  background: #2cbb5d;
  font-size: 13px;
  font-weight: 600;
}

.edit-button:hover {
  background: #25a650;
}

.admin-return-button {
  display: inline-flex;
  height: 34px;
  padding: 0 11px;
  align-items: center;
  border: 1px solid var(--cl-border);
  border-radius: 6px;
  color: #4f4f4f;
  background: #f5f5f5;
  font-size: 12px;
  font-weight: 650;
  white-space: nowrap;
  text-decoration: none;
}

.profile-signature-row {
  display: flex;
  margin: 15px 0 12px;
  align-items: flex-start;
  gap: 5px;
}

.profile-note {
  min-width: 0;
  margin: 0;
  flex: 1;
  color: #555;
  font-size: 13px;
  line-height: 1.65;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.profile-note.empty {
  color: #9a9fa6;
}

.signature-edit-button {
  display: grid;
  width: 24px;
  height: 24px;
  padding: 0;
  flex: 0 0 24px;
  place-items: center;
  border: 0;
  border-radius: 6px;
  color: #8c949e;
  background: transparent;
  cursor: pointer;
  opacity: 0.72;
  transition: color 0.15s ease, background-color 0.15s ease, opacity 0.15s ease;
}

.signature-edit-button:hover,
.signature-edit-button:focus-visible {
  color: #3f8f61;
  background: #eaf5ee;
  opacity: 1;
}

.signature-edit-button svg {
  width: 16px;
  height: 16px;
}

.signature-inline-editor {
  display: grid;
  width: 100%;
  gap: 7px;
}

.signature-inline-editor textarea {
  width: 100%;
  min-height: 66px;
  padding: 8px 10px;
  resize: vertical;
  border: 1px solid #cdd5dd;
  border-radius: 7px;
  outline: 0;
  color: #3f4852;
  background: #fff;
  font: inherit;
  font-size: 13px;
  line-height: 1.55;
  transition: border-color 0.15s ease, box-shadow 0.15s ease;
}

.signature-inline-editor textarea:focus {
  border-color: #2cbb5d;
  box-shadow: 0 0 0 2px rgba(44, 187, 93, 0.12);
}

.signature-inline-actions {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  gap: 6px;
}

.signature-inline-actions > span {
  margin-right: auto;
  color: #9aa1aa;
  font-size: 10px;
}

.signature-inline-actions button {
  height: 28px;
  padding: 0 10px;
  border: 1px solid #d9dee4;
  border-radius: 6px;
  color: #606b77;
  background: #fff;
  cursor: pointer;
  font-size: 11px;
}

.signature-inline-actions button.save {
  border-color: #2cbb5d;
  color: #fff;
  background: #2cbb5d;
  font-weight: 600;
}

.signature-inline-actions button:disabled {
  cursor: wait;
  opacity: 0.6;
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

.solution-data-list {
  display: grid;
  gap: 16px;
}

.solution-data-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
}

.achievement-list > .solution-data-item {
  align-items: flex-start;
  gap: 9px;
}

.solution-data-icon {
  display: grid;
  width: 24px;
  height: 24px;
  flex: 0 0 24px;
  place-items: center;
  border-radius: 6px;
}

.solution-data-icon svg {
  width: 19px;
  height: 19px;
  stroke: currentColor;
  stroke-width: 1.7;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.solution-data-icon.views {
  color: #1688e8;
  background: rgba(22, 136, 232, 0.1);
}

.solution-data-icon.submissions {
  color: #2d87d8;
  background: rgba(45, 135, 216, 0.1);
}

.solution-data-icon.likes {
  color: #10a98d;
  background: rgba(16, 169, 141, 0.1);
}

.solution-data-item > div {
  display: grid;
  gap: 2px;
}

.solution-data-item p {
  margin: 0;
  color: var(--cl-text);
  font-size: 13px;
}

.solution-data-item p b {
  margin-left: 6px;
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}

.solution-data-item small {
  color: var(--cl-text-muted);
  font-size: 11px;
}

.solution-data-item em {
  margin-left: 5px;
  color: var(--cl-text-muted);
  font-style: normal;
  font-variant-numeric: tabular-nums;
}

.solution-data-item em.positive {
  color: var(--cl-action);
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

.language-stats {
  display: grid;
  gap: 7px;
}

.language-stat-row {
  display: flex;
  min-height: 33px;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.language-stat-row > span {
  display: inline-flex;
  min-width: 68px;
  height: 27px;
  padding: 0 10px;
  align-items: center;
  border: 0;
  border-radius: 999px;
  color: var(--cl-text);
  background: var(--cl-chip-bg);
  font-size: 12px;
}

.language-stat-row small {
  color: var(--cl-text-muted);
  font-size: 10px;
  white-space: nowrap;
}

.language-stat-row b {
  margin-left: 3px;
  color: var(--cl-text);
  font-size: 12px;
  font-variant-numeric: tabular-nums;
}

.language-more-button {
  display: block;
  width: 100%;
  height: 30px;
  margin-top: 5px;
  border: 0;
  border-radius: 6px;
  color: var(--cl-text-muted);
  background: transparent;
  cursor: pointer;
  font-size: 11px;
}

.language-more-button:hover {
  color: var(--cl-text);
  background: var(--cl-surface-subtle);
}

.skill-radar-wrap {
  display: grid;
  padding: 4px 0 2px;
  place-items: center;
}

.skill-radar {
  position: relative;
  width: 190px;
  height: 190px;
}

.skill-radar svg {
  width: 100%;
  height: 100%;
  overflow: visible;
}

.skill-radar .radar-orbit {
  fill: rgba(44, 187, 93, 0.13);
  stroke: none;
}

.skill-radar .radar-axis {
  fill: none;
  stroke: #7bc99b;
  stroke-width: 1;
}

.skill-radar polygon {
  fill: rgba(44, 187, 93, 0.14);
  stroke: #2cbb5d;
  stroke-width: 1.8;
  stroke-linejoin: round;
  transition: points 0.25s ease;
}

.skill-radar > span {
  position: absolute;
  color: var(--cl-text-secondary);
  font-size: 11px;
  white-space: nowrap;
}

.skill-radar .radar-top {
  top: -3px;
  left: 50%;
  transform: translateX(-50%);
}

.skill-radar .radar-right {
  top: 50%;
  right: -5px;
  transform: translateY(-50%);
}

.skill-radar .radar-bottom {
  bottom: -3px;
  left: 50%;
  transform: translateX(-50%);
}

.skill-radar .radar-left {
  top: 50%;
  left: -5px;
  transform: translateY(-50%);
}

.skill-tags {
  display: flex;
  margin-top: 8px;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
}

.skill-tags span,
.skill-tag-toggle {
  display: inline-flex;
  height: 30px;
  padding: 0 13px;
  align-items: center;
  justify-content: center;
  border: 0;
  border-radius: 999px;
  color: var(--cl-text);
  background: var(--cl-chip-bg);
  font-size: 12px;
  line-height: 1;
  white-space: nowrap;
}

.skill-tag-toggle {
  cursor: pointer;
}

.skill-tag-toggle:hover {
  color: var(--cl-text);
  background: var(--cl-chip-hover);
}

.sidebar-data-empty {
  margin: 8px 0 0;
  color: var(--cl-text-muted);
  font-size: 11px;
}

.profile-main {
  display: grid;
  min-width: 0;
  gap: 14px;
}

.problem-progress-card {
  display: grid;
  min-height: 158px;
  padding: 12px 22px;
  grid-template-columns: 148px 166px;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  border-radius: 10px;
  background: #fff;
  outline: none;
}

.progress-donut {
  position: relative;
  width: 148px;
  height: 148px;
  justify-self: start;
  border-radius: 50%;
  background: #edf0f3;
  transition: background 0.25s ease;
}

.progress-donut::after {
  position: absolute;
  inset: 12px;
  border-radius: 50%;
  background: #fff;
  content: '';
}

.progress-donut-inner {
  position: absolute;
  z-index: 1;
  inset: 12px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  text-align: center;
}

.progress-solved-state,
.progress-rate-state {
  display: grid;
  grid-area: 1 / 1;
  place-items: center;
  transition: opacity 0.2s ease, transform 0.2s ease;
}

.progress-solved-state strong,
.progress-rate-state strong {
  color: #1f252c;
  font-size: 32px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
  line-height: 1;
}

.progress-solved-state strong small,
.progress-rate-state strong small {
  margin-left: 2px;
  color: #555e68;
  font-size: 13px;
  font-weight: 400;
}

.progress-solved-state > span {
  margin-top: 3px;
  color: #303840;
  font-size: 14px;
}

.progress-solved-state > span i {
  margin-right: 3px;
  color: #16b84c;
  font-size: 15px;
  font-style: normal;
  font-weight: 700;
}

.progress-rate-state {
  opacity: 0;
  transform: translateY(5px);
}

.progress-rate-state > span {
  margin-top: 3px;
  color: #2f363e;
  font-size: 13px;
}

.progress-rate-state > small {
  margin-top: 8px;
  color: #848c95;
  font-size: 10px;
}

.difficulty-progress {
  display: grid;
  gap: 6px;
  opacity: 1;
  transform: none;
}

.difficulty-progress > div {
  display: grid;
  min-height: 42px;
  padding: 4px 8px;
  place-items: center;
  align-content: center;
  gap: 1px;
  border-radius: 7px;
  background: #f7f8fa;
}

.difficulty-progress strong {
  font-size: 12px;
  font-weight: 650;
}

.difficulty-progress span {
  color: #313942;
  font-size: 12px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
}

.difficulty-progress .easy strong { color: #25abb5; }
.difficulty-progress .medium strong { color: #f3a008; }
.difficulty-progress .hard strong { color: #e85d68; }

.problem-progress-card:hover .progress-solved-state,
.problem-progress-card:focus .progress-solved-state {
  opacity: 0;
  transform: translateY(-5px);
}

.problem-progress-card:hover .progress-rate-state,
.problem-progress-card:focus .progress-rate-state {
  opacity: 1;
  transform: translateY(0);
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

.history-list {
  padding: 8px 12px 12px;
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

.history-infinite-footer {
  display: flex;
  min-height: 52px;
  padding: 10px 18px;
  align-items: center;
  justify-content: center;
  border-top: 1px solid #edf0f3;
  color: #999;
  font-size: 11px;
  text-align: center;
}

.history-infinite-footer button,
.history-load-error button {
  padding: 0;
  border: 0;
  color: var(--cl-action);
  background: transparent;
  cursor: pointer;
  font: inherit;
}

.history-load-error {
  display: grid;
  justify-items: center;
  gap: 8px;
}

.history-sentinel {
  height: 1px;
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

.profile-editor-overview {
  padding: 2px 0 20px;
}

.editor-avatar-block {
  display: grid;
  justify-items: center;
  gap: 10px;
}

.editor-avatar {
  border: 1px solid #dfe3e8;
  color: #fff;
  background: #ffa116;
  font-size: 30px;
  font-weight: 700;
}

.editor-avatar-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.avatar-action {
  height: 28px;
  padding: 0 10px;
  border: 1px solid #dfe3e7;
  border-radius: 6px;
  color: #5f6975;
  background: #fff;
  cursor: pointer;
  font-size: 11px;
}

.avatar-action:hover:not(:disabled) {
  color: #262d35;
  background: #f5f7f9;
}

.avatar-action:disabled {
  cursor: wait;
  opacity: 0.55;
}

.profile-editor-section {
  margin-top: 32px;
}

.profile-editor-section > header {
  margin-bottom: 12px;
}

.profile-editor-section h3 {
  margin: 0;
  color: #252a31;
  font-size: 18px;
  font-weight: 600;
}

.profile-editor-section header p {
  margin: 4px 0 0;
  color: #8d9299;
  font-size: 12px;
}

.profile-editor-card {
  overflow: hidden;
  border: 1px solid #e0e3e7;
  border-radius: 16px;
  background: #fff;
}

.profile-editor-row {
  display: flex;
  width: 100%;
  min-height: 74px;
  padding: 0 24px;
  align-items: center;
  gap: 16px;
  border: 0;
  color: #262a30;
  background: #fff;
  cursor: pointer;
  text-align: left;
  transition: background-color 0.15s ease;
}

.profile-editor-row + .profile-editor-row {
  border-top: 1px solid #eceef1;
}

.profile-editor-row:hover {
  background: #f8f9fa;
}

.profile-editor-row svg {
  width: 23px;
  height: 23px;
  flex: 0 0 23px;
  color: #737a83;
  stroke: currentColor;
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.profile-editor-row > span {
  display: flex;
  min-width: 0;
  flex: 1;
  align-items: baseline;
  gap: 12px;
}

.profile-editor-row strong {
  flex: 0 0 auto;
  font-size: 17px;
  font-weight: 500;
}

.profile-editor-row small {
  overflow: hidden;
  color: #8d9299;
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.profile-editor-row > i {
  color: #6f767e;
  font-size: 23px;
  font-style: normal;
  font-weight: 300;
}

.account-section {
  padding-bottom: 8px;
}

.profile-editor-detail {
  min-height: 100%;
  padding-top: 2px;
}

.editor-detail-head {
  display: flex;
  margin-bottom: 24px;
  align-items: center;
  gap: 12px;
}

.editor-detail-head > button {
  display: grid;
  width: 34px;
  height: 34px;
  padding: 0;
  place-items: center;
  border: 1px solid #dfe3e7;
  border-radius: 8px;
  color: #525c68;
  background: #fff;
  cursor: pointer;
  font-size: 19px;
}

.editor-detail-head > button:hover {
  background: #f4f6f8;
}

.editor-detail-head > div {
  display: grid;
  gap: 2px;
}

.editor-detail-head strong {
  color: #282d34;
  font-size: 17px;
  font-weight: 650;
}

.editor-detail-head span {
  color: #8d939a;
  font-size: 12px;
}

.editor-detail-form {
  padding-top: 4px;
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
.password-code-row { display: flex; width: 100%; gap: 10px; }
.password-code-row :deep(.el-input) { flex: 1; }
.password-code-hint { width: 100%; margin: 6px 0 0; color: var(--el-text-color-secondary); font-size: 12px; }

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

  .problem-progress-card {
    padding: 14px 18px;
    grid-template-columns: 148px 166px;
    gap: 20px;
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

  .problem-progress-card {
    padding: 12px 14px;
    grid-template-columns: 136px minmax(0, 1fr);
    gap: 14px;
  }

  .progress-donut {
    width: 136px;
    height: 136px;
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
