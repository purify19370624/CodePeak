<template>
  <section class="solution-center" :aria-busy="loading || solutionsLoading || detailLoading || publishing">
    <div v-if="mode === 'list'" class="solution-list-view">
      <div class="solution-tools">
        <label class="solution-search">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <circle cx="8.5" cy="8.5" r="5.2" />
            <path d="m12.5 12.5 4 4" />
          </svg>
          <input v-model="searchKeyword" type="search" placeholder="搜索题解内容" aria-label="搜索题解内容" @input="scheduleSearch">
          <button v-if="searchKeyword" type="button" aria-label="清空搜索" @click="clearSearch">×</button>
        </label>
        <div class="toolbar-actions">
          <label class="solution-sort">
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <path d="M6 4v12m0 0-2.5-2.5M6 16l2.5-2.5M14 16V4m0 0-2.5 2.5M14 4l2.5 2.5" />
            </svg>
            <select v-model="sortOrder" aria-label="题解排序" @change="applyFilters">
              <option value="latest">最新排序</option>
              <option value="oldest">最早排序</option>
            </select>
          </label>
        </div>
      </div>

      <div class="solution-filters" role="group" aria-label="按语言筛选题解">
        <button type="button" :class="{ active: selectedLanguage === '' }" @click="selectLanguage('')">不限</button>
        <button
          v-for="item in languages"
          :key="item.value"
          type="button"
          :class="{ active: selectedLanguage === item.value }"
          @click="selectLanguage(item.value)"
        >
          {{ item.label }}
        </button>
      </div>

      <div class="solution-compose-banner">
        <span class="compose-plus" aria-hidden="true">+</span>
        <p>分享你的解题思路和代码，帮助更多同学理解这道题</p>
        <button type="button" @click="startCompose">
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <path d="M4.5 14.5 5.2 11l7.6-7.6 3.8 3.8-7.6 7.6zM11.5 4.7l3.8 3.8" />
          </svg>
          发布题解
        </button>
      </div>

      <button
        v-loading="accessLoading"
        type="button"
        class="official-solution-row"
        :class="{ locked: !access.unlocked }"
        :disabled="!access.unlocked || officialLoading"
        @click="openOfficial"
      >
        <span class="official-logo" aria-hidden="true">
          <svg viewBox="0 0 28 28" fill="none">
            <path d="M8 6.5 3.5 11 8 15.5M20 6.5l4.5 4.5L20 15.5M16.5 4.5l-5 19" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </span>
        <span class="solution-row-main">
          <span class="row-author official-author">CodeLeap 官方题解 <i aria-hidden="true">✓</i></span>
          <span class="row-title">
            <strong>{{ problemTitle || '官方参考答案' }}</strong>
            <em class="official-pill">官方</em>
          </span>
          <span class="row-excerpt">
            {{ access.unlocked ? '查看官方解题思路、复杂度分析和完整参考代码。' : '提交任意一次代码后即可查看官方题解，不论判题结果。' }}
          </span>
          <span class="row-tags">
            <i>文字题解</i>
            <i>完整代码</i>
            <i v-if="!access.unlocked">提交后开放</i>
          </span>
          <span class="row-meta">
            <span>{{ officialLoading ? '加载中…' : access.unlocked ? '已开放' : '提交后开放' }}</span>
            <b>阅读全文 <i aria-hidden="true">→</i></b>
          </span>
        </span>
      </button>
      <p v-if="error" class="official-error">{{ error }}</p>

      <div v-if="solutionsLoading" class="solution-skeletons" aria-label="正在加载题解">
        <div v-for="item in 3" :key="item">
          <span class="avatar" />
          <span class="line short" />
          <span class="line" />
          <span class="line medium" />
        </div>
      </div>

      <div v-else-if="solutions.length" class="solution-rows">
        <button
          v-for="item in solutions"
          :key="item.id"
          type="button"
          class="solution-row"
          @click="openSolution(item.id)"
        >
          <el-avatar :size="38" :src="item.authorAvatar">{{ authorInitial(item.authorName) }}</el-avatar>
          <span class="solution-row-main">
            <span class="row-author">{{ item.authorName }}</span>
            <span class="row-title">
              <strong>{{ item.title }}</strong>
              <em v-if="item.mine" class="mine-pill">我的题解</em>
            </span>
            <span class="row-excerpt">{{ item.excerpt }}</span>
            <span class="row-tags">
              <i>{{ languageLabel(item.language) }}</i>
              <i v-if="item.hasCode">含代码</i>
            </span>
            <span class="row-meta">
              <span>{{ formatDate(item.createTime) }}</span>
              <span class="row-engagement">阅读 {{ item.viewCount }} · 点赞 {{ item.likeCount }}</span>
              <b>阅读全文 <i aria-hidden="true">→</i></b>
            </span>
          </span>
        </button>
      </div>

      <div v-else class="solution-empty">
        <span aria-hidden="true">&lt;/&gt;</span>
        <strong>还没有题解</strong>
        <p>发布你的解题思路，让后来的同学少走一点弯路。</p>
        <button type="button" @click="startCompose">写第一篇题解</button>
      </div>

      <footer v-if="total > pageSize" class="solution-pagination">
        <span>第 {{ page }} 页 · 共 {{ Math.ceil(total / pageSize) }} 页</span>
        <el-pagination
          :current-page="page"
          :page-size="pageSize"
          :total="total"
          layout="prev, pager, next"
          small
          @current-change="changePage"
        />
      </footer>
    </div>

    <div v-else-if="mode === 'detail'" class="solution-detail-view">
      <button class="detail-back" type="button" @click="backToList">
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <path d="m11.5 4.5-5.5 5.5 5.5 5.5" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        返回题解列表
      </button>

      <div v-if="detailLoading" class="detail-loading" aria-label="正在加载题解">
        <span class="title" />
        <span class="meta" />
        <span v-for="item in 7" :key="item" class="line" :class="{ short: item === 7 }" />
      </div>

      <article v-else-if="detailKind === 'post' && detail" class="solution-article">
        <header>
          <el-avatar :size="34" :src="detail.authorAvatar">{{ authorInitial(detail.authorName) }}</el-avatar>
          <div>
            <strong>{{ detail.authorName }}</strong>
            <span>{{ formatDate(detail.createTime) }} · {{ languageLabel(detail.language) }}</span>
          </div>
          <em v-if="detail.mine">我的题解</em>
        </header>
        <h3>{{ detail.title }}</h3>
        <div class="article-content">{{ detail.content }}</div>
        <div class="article-engagement">
          <span>阅读 {{ detail.viewCount }}</span>
          <button
            type="button"
            :class="{ active: detail.liked }"
            :disabled="liking"
            @click="toggleDetailLike"
          >
            <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
              <path d="M6.5 9.2 9.3 3l.5-.2c.9 0 1.5.7 1.4 1.6l-.4 3h3.8c1.1 0 1.9.9 1.7 2l-1.1 5.4c-.2.9-1 1.5-1.9 1.5H6.5M6.5 9.2H3.2v7.1h3.3V9.2Z" stroke="currentColor" stroke-width="1.45" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
            {{ detail.liked ? '已点赞' : '点赞' }} {{ detail.likeCount }}
          </button>
        </div>
        <section v-if="detail.code" class="article-code">
          <header>
            <span>{{ languageLabel(detail.language) }} 代码</span>
            <button type="button" @click="copyCode(detail.code)">复制代码</button>
          </header>
          <pre><code>{{ detail.code }}</code></pre>
        </section>
      </article>

      <article v-else-if="detailKind === 'official' && officialAnswer" class="solution-article official-article">
        <header>
          <span class="official-avatar">CL</span>
          <div>
            <strong>CodeLeap</strong>
            <span>官方参考答案</span>
          </div>
          <em>官方</em>
        </header>
        <h3>{{ problemTitle || '官方参考答案' }}</h3>
        <div class="article-content">{{ officialAnswer.content }}</div>
        <section class="article-code">
          <header>
            <div class="official-language-tabs">
              <button
                v-for="item in officialLanguages"
                :key="item"
                type="button"
                :class="{ active: officialLanguage === item }"
                @click="officialLanguage = item"
              >
                {{ languageLabel(item) }}
              </button>
            </div>
            <button type="button" @click="copyCode(officialCurrentCode)">复制代码</button>
          </header>
          <pre v-if="officialCurrentCode"><code>{{ officialCurrentCode }}</code></pre>
          <div v-else class="code-missing">该语言暂无参考答案</div>
        </section>
      </article>
    </div>

    <div v-else class="solution-compose-view">
      <button class="detail-back" type="button" @click="backToList">
        <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
          <path d="m11.5 4.5-5.5 5.5 5.5 5.5" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
        返回题解列表
      </button>

      <header class="compose-heading">
        <span>发布题解</span>
        <h3>分享你的解题思路</h3>
        <p>说明关键观察、算法步骤和复杂度，也可以附上通过后的代码。</p>
      </header>

      <form class="solution-form" @submit.prevent="publishSolution">
        <label>
          <span>标题</span>
          <el-input v-model="composeForm.title" maxlength="100" show-word-limit placeholder="用一句话概括你的解法" />
        </label>
        <label>
          <span>主要语言</span>
          <el-select v-model="composeForm.language" class="compose-language" aria-label="选择题解语言">
            <el-option v-for="item in languages" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </label>
        <label>
          <span>解题思路</span>
          <el-input
            v-model="composeForm.content"
            type="textarea"
            :rows="9"
            maxlength="20000"
            show-word-limit
            resize="vertical"
            placeholder="清楚描述你的思路、证明和复杂度分析…"
          />
        </label>
        <label>
          <span>参考代码 <small>选填 · 已自动带入右侧编辑器当前代码</small></span>
          <el-input
            v-model="composeForm.code"
            type="textarea"
            class="compose-code"
            :rows="10"
            maxlength="100000"
            resize="vertical"
            spellcheck="false"
            placeholder="粘贴你的核心代码，无需包含测试入口…"
          />
        </label>
        <div class="compose-actions">
          <button type="button" :disabled="publishing" @click="backToList">取消</button>
          <button type="submit" class="publish-button" :disabled="publishing">
            {{ publishing ? '正在发布…' : '发布题解' }}
          </button>
        </div>
      </form>
    </div>
  </section>
</template>

<script setup>
import { computed, onBeforeUnmount, reactive, ref, watch } from 'vue'
import {
  getAnswerAccess,
  getProblemSolution,
  getProblemSolutions,
  getReferenceAnswer,
  publishProblemSolution,
  toggleProblemSolutionLike,
} from '../api/answer'
import { JUDGE_LANGUAGES, languageLabel } from '../utils/problem'

const props = defineProps({
  problemId: { type: [Number, String], required: true },
  problemTitle: { type: String, default: '' },
  preferredLanguage: { type: String, default: 'cpp' },
  currentCode: { type: String, default: '' },
  learning: { type: Object, default: null },
  autoLoad: { type: Boolean, default: true },
})

const languages = JUDGE_LANGUAGES
const mode = ref('list')
const detailKind = ref('post')
const solutions = ref([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const searchKeyword = ref('')
const selectedLanguage = ref('')
const sortOrder = ref('latest')
const solutionsLoading = ref(false)
const detailLoading = ref(false)
const publishing = ref(false)
const liking = ref(false)
const loading = ref(false)
const detail = ref(null)
const officialAnswer = ref(null)
const officialLanguage = ref('cpp')
const officialLoading = ref(false)
const error = ref('')
const accessLoading = ref(false)
const localAccess = reactive({ unlocked: false, submissionCount: 0, failedAttempts: 0 })
const composeForm = reactive({ title: '', content: '', language: 'cpp', code: '' })
let listRequestId = 0
let detailRequestId = 0
let accessRequestId = 0
let searchTimer = 0

const access = computed(() => props.learning ? {
  unlocked: Boolean(props.learning.referenceUnlocked),
  submissionCount: props.learning.totalAttempts ?? 0,
  failedAttempts: props.learning.failedAttempts ?? 0,
} : localAccess)

const officialLanguages = computed(() => Object.keys(officialAnswer.value?.solutions || {}))
const officialCurrentCode = computed(() => officialAnswer.value?.solutions?.[officialLanguage.value] || '')

function authorInitial(name) {
  return (name || 'U').trim().slice(0, 1).toUpperCase()
}

function formatDate(value) {
  if (!value) return '--'
  const date = new Date(String(value).replace(' ', 'T'))
  if (Number.isNaN(date.getTime())) return String(value).slice(0, 10)
  return `${date.getFullYear()}.${String(date.getMonth() + 1).padStart(2, '0')}.${String(date.getDate()).padStart(2, '0')}`
}

async function loadAccess() {
  if (!props.autoLoad) return
  const requestId = ++accessRequestId
  accessLoading.value = true
  error.value = ''
  try {
    const result = await getAnswerAccess(props.problemId)
    if (requestId !== accessRequestId) return
    localAccess.unlocked = Boolean(result.unlocked)
    localAccess.submissionCount = result.submissionCount ?? 0
    localAccess.failedAttempts = result.failedAttempts ?? 0
  } catch (e) {
    if (requestId !== accessRequestId) return
    error.value = e?.message || '参考答案状态加载失败'
  } finally {
    if (requestId === accessRequestId) accessLoading.value = false
  }
}

async function loadSolutions(targetPage = 1) {
  const requestId = ++listRequestId
  solutionsLoading.value = true
  try {
    const data = await getProblemSolutions(props.problemId, {
      pageNum: targetPage,
      pageSize,
      keyword: searchKeyword.value.trim() || undefined,
      language: selectedLanguage.value || undefined,
      sort: sortOrder.value,
    })
    if (requestId !== listRequestId) return
    solutions.value = data?.records || []
    total.value = data?.total || 0
    page.value = targetPage
  } catch (e) {
    if (requestId !== listRequestId) return
    solutions.value = []
    total.value = 0
    ElMessage.error(e?.message || '题解加载失败')
  } finally {
    if (requestId === listRequestId) solutionsLoading.value = false
  }
}

async function changePage(targetPage) {
  await loadSolutions(targetPage)
}

function scheduleSearch() {
  window.clearTimeout(searchTimer)
  searchTimer = window.setTimeout(() => loadSolutions(1), 280)
}

function clearSearch() {
  searchKeyword.value = ''
  window.clearTimeout(searchTimer)
  loadSolutions(1)
}

function selectLanguage(language) {
  if (selectedLanguage.value === language) return
  selectedLanguage.value = language
  loadSolutions(1)
}

function applyFilters() {
  window.clearTimeout(searchTimer)
  loadSolutions(1)
}

function startCompose() {
  composeForm.title = ''
  composeForm.content = ''
  composeForm.code = props.currentCode || ''
  composeForm.language = languages.some((item) => item.value === props.preferredLanguage)
    ? props.preferredLanguage
    : 'cpp'
  mode.value = 'compose'
}

async function openSolution(solutionId) {
  const requestId = ++detailRequestId
  detailKind.value = 'post'
  detail.value = null
  mode.value = 'detail'
  detailLoading.value = true
  try {
    const result = await getProblemSolution(solutionId)
    if (requestId !== detailRequestId) return
    detail.value = result
    const summary = solutions.value.find((item) => item.id === solutionId)
    if (summary) {
      summary.viewCount = result.viewCount
      summary.likeCount = result.likeCount
      summary.liked = result.liked
    }
  } catch (e) {
    if (requestId !== detailRequestId) return
    ElMessage.error(e?.message || '题解加载失败')
    mode.value = 'list'
  } finally {
    if (requestId === detailRequestId) detailLoading.value = false
  }
}

async function openOfficial() {
  if (!access.value.unlocked || officialLoading.value) return
  officialLoading.value = true
  detailKind.value = 'official'
  detail.value = null
  mode.value = 'detail'
  detailLoading.value = true
  error.value = ''
  try {
    officialAnswer.value = await getReferenceAnswer(props.problemId)
    const available = Object.keys(officialAnswer.value?.solutions || {})
    officialLanguage.value = available.includes(props.preferredLanguage) ? props.preferredLanguage : available[0] || 'cpp'
  } catch (e) {
    error.value = e?.message || '参考答案加载失败'
    ElMessage.error(error.value)
    mode.value = 'list'
  } finally {
    detailLoading.value = false
    officialLoading.value = false
  }
}

async function toggleDetailLike() {
  if (!detail.value?.id || liking.value) return
  liking.value = true
  try {
    const result = await toggleProblemSolutionLike(detail.value.id)
    detail.value.liked = result.liked
    detail.value.likeCount = result.likeCount
    const summary = solutions.value.find((item) => item.id === detail.value.id)
    if (summary) {
      summary.liked = result.liked
      summary.likeCount = result.likeCount
    }
  } catch (e) {
    ElMessage.error(e?.message || '点赞失败，请稍后重试')
  } finally {
    liking.value = false
  }
}

function backToList() {
  detailRequestId += 1
  detailLoading.value = false
  mode.value = 'list'
}

async function publishSolution() {
  const title = composeForm.title.trim()
  const content = composeForm.content.trim()
  if (!title) {
    ElMessage.warning('请填写题解标题')
    return
  }
  if (!content) {
    ElMessage.warning('请填写解题思路')
    return
  }
  publishing.value = true
  try {
    const created = await publishProblemSolution(props.problemId, {
      title,
      content,
      language: composeForm.language,
      code: composeForm.code.trim() || null,
    })
    detailKind.value = 'post'
    detail.value = created
    total.value += 1
    loadSolutions(1)
    mode.value = 'detail'
    ElMessage.success('题解已发布')
  } catch (e) {
    ElMessage.error(e?.message || '题解发布失败')
  } finally {
    publishing.value = false
  }
}

async function copyCode(code) {
  if (!code) return
  try {
    await navigator.clipboard.writeText(code)
    ElMessage.success('代码已复制')
  } catch {
    ElMessage.error('复制失败，请手动选择代码')
  }
}

async function refreshAccess() {
  await loadAccess()
}

watch(() => props.problemId, () => {
  window.clearTimeout(searchTimer)
  mode.value = 'list'
  detail.value = null
  officialAnswer.value = null
  searchKeyword.value = ''
  selectedLanguage.value = ''
  sortOrder.value = 'latest'
  page.value = 1
  loadSolutions(1)
  loadAccess()
}, { immediate: true })

onBeforeUnmount(() => window.clearTimeout(searchTimer))

defineExpose({ refreshAccess })
</script>

<style scoped>
.solution-center {
  min-width: 0;
}

.solution-list-head,
.solution-card > header,
.solution-article > header,
.solution-pagination,
.compose-actions {
  display: flex;
  align-items: center;
}

.solution-list-head {
  margin-bottom: 16px;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
}

.solution-list-head > div > span,
.compose-heading > span {
  color: #1688e8;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.solution-list-head h3,
.compose-heading h3 {
  margin: 5px 0 4px;
  color: #20252c;
  font-size: 20px;
  font-weight: 720;
}

.solution-list-head p,
.compose-heading p {
  margin: 0;
  color: #818a95;
  font-size: 12px;
  line-height: 1.6;
}

.publish-button {
  display: inline-flex;
  height: 34px;
  padding: 0 14px;
  flex: 0 0 auto;
  align-items: center;
  justify-content: center;
  gap: 5px;
  border: 0;
  border-radius: 7px;
  color: #fff;
  background: #1688e8;
  cursor: pointer;
  font-size: 12px;
  font-weight: 650;
}

.publish-button:hover:not(:disabled) {
  background: #0b79d8;
}

.publish-button:disabled {
  cursor: wait;
  opacity: 0.58;
}

.publish-button svg {
  width: 15px;
  height: 15px;
}

.solution-cards,
.solution-skeletons {
  display: grid;
  gap: 10px;
}

.solution-card {
  display: block;
  width: 100%;
  padding: 14px 15px 13px;
  border: 1px solid #e4e8ed;
  border-radius: 9px;
  color: inherit;
  background: #fff;
  cursor: pointer;
  text-align: left;
  transition: border-color 0.16s ease, box-shadow 0.16s ease, transform 0.16s ease;
}

.solution-card:hover {
  border-color: #b9d8f8;
  box-shadow: 0 5px 16px rgba(31, 72, 112, 0.08);
  transform: translateY(-1px);
}

.solution-card > header,
.solution-article > header {
  gap: 8px;
}

.solution-card > header > div,
.solution-article > header > div {
  display: grid;
  min-width: 0;
  gap: 1px;
}

.solution-card header strong,
.solution-article header strong {
  color: #4c5663;
  font-size: 12px;
  font-weight: 650;
}

.solution-card header span,
.solution-article header span {
  color: #9aa2ad;
  font-size: 10px;
}

.solution-card header em,
.solution-article header em {
  margin-left: auto;
  padding: 3px 7px;
  border-radius: 999px;
  color: #147bd3;
  background: #eaf5ff;
  font-size: 10px;
  font-style: normal;
  font-weight: 650;
}

.solution-card h4 {
  margin: 12px 0 5px;
  color: #222831;
  font-size: 15px;
  font-weight: 700;
  line-height: 1.45;
}

.solution-card > p {
  display: -webkit-box;
  margin: 0;
  overflow: hidden;
  color: #697480;
  font-size: 12px;
  line-height: 1.65;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.solution-card > footer {
  display: flex;
  margin-top: 11px;
  align-items: center;
  gap: 8px;
  color: #929aa5;
  font-size: 10px;
}

.solution-card footer .language-pill {
  padding: 2px 6px;
  border-radius: 4px;
  color: #526273;
  background: #eff2f5;
  font-weight: 650;
}

.solution-card footer b {
  margin-left: auto;
  color: #258be2;
  font-weight: 600;
}

.solution-card footer i {
  display: inline-block;
  margin-left: 2px;
  font-style: normal;
  transition: transform 0.16s ease;
}

.solution-card:hover footer i {
  transform: translateX(2px);
}

.solution-skeletons > div {
  display: grid;
  min-height: 132px;
  padding: 15px;
  grid-template-columns: 30px 1fr;
  align-content: start;
  gap: 10px;
  border: 1px solid #edf0f3;
  border-radius: 9px;
}

.solution-skeletons span {
  display: block;
  height: 11px;
  border-radius: 4px;
  background: #f0f2f5;
}

.solution-skeletons .avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
}

.solution-skeletons .line,
.solution-skeletons .medium {
  grid-column: 1 / -1;
}

.solution-skeletons .short { width: 28%; }
.solution-skeletons .medium { width: 68%; }

.solution-empty {
  display: grid;
  min-height: 180px;
  padding: 28px 20px;
  place-items: center;
  align-content: center;
  gap: 6px;
  border: 1px dashed #dfe4ea;
  border-radius: 9px;
  text-align: center;
}

.solution-empty > span {
  display: grid;
  width: 40px;
  height: 40px;
  place-items: center;
  border-radius: 9px;
  color: #358cdd;
  background: #edf6ff;
  font: 700 12px var(--cl-font-mono);
}

.solution-empty strong { color: #353c45; font-size: 14px; }
.solution-empty p { margin: 0 0 6px; color: #89929d; font-size: 12px; }
.solution-empty button {
  height: 31px;
  padding: 0 12px;
  border: 1px solid #cfe3f8;
  border-radius: 6px;
  color: #147bd3;
  background: #f6fbff;
  cursor: pointer;
  font-size: 12px;
  font-weight: 600;
}

.solution-pagination {
  min-height: 48px;
  margin-top: 8px;
  justify-content: space-between;
  gap: 14px;
  border-bottom: 1px solid #edf0f3;
}

.solution-pagination > span {
  color: #929aa5;
  font-size: 10px;
}

.official-reference-card {
  position: relative;
  display: flex;
  margin-top: 18px;
  padding: 14px 15px;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  border: 1px solid #dce7f3;
  border-radius: 9px;
  background: #f8fbff;
}

.official-reference-card > div {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 10px;
}

.official-mark,
.official-avatar {
  display: grid;
  width: 32px;
  height: 32px;
  flex: 0 0 auto;
  place-items: center;
  border-radius: 8px;
  color: #fff;
  background: #1688e8;
  font-size: 10px;
  font-weight: 700;
}

.official-reference-card strong {
  color: #303943;
  font-size: 13px;
}

.official-reference-card p {
  margin: 3px 0 0;
  color: #7d8997;
  font-size: 11px;
  line-height: 1.5;
}

.official-reference-card > button {
  height: 31px;
  padding: 0 11px;
  flex: 0 0 auto;
  border: 0;
  border-radius: 6px;
  color: #fff;
  background: #1688e8;
  cursor: pointer;
  font-size: 11px;
  font-weight: 600;
}

.official-reference-card > button:disabled {
  color: #8995a3;
  background: #e9edf2;
  cursor: default;
}

.official-reference-card .official-error {
  position: absolute;
  right: 15px;
  bottom: -17px;
  color: #d54b47;
}

.detail-back {
  display: inline-flex;
  height: 30px;
  padding: 0 8px 0 3px;
  align-items: center;
  gap: 3px;
  border: 0;
  border-radius: 6px;
  color: #697581;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
}

.detail-back:hover {
  color: #232a32;
  background: #f1f3f6;
}

.detail-back svg {
  width: 17px;
  height: 17px;
}

.solution-article {
  margin-top: 10px;
}

.solution-article > header {
  padding-bottom: 13px;
  border-bottom: 1px solid #edf0f3;
}

.solution-article h3 {
  margin: 18px 0 12px;
  color: #20262e;
  font-size: 21px;
  font-weight: 730;
  line-height: 1.4;
}

.article-content {
  color: #3d4651;
  font-size: 14px;
  line-height: 1.9;
  white-space: pre-wrap;
  word-break: break-word;
}

.article-code {
  margin-top: 20px;
  overflow: hidden;
  border: 1px solid #dfe4ea;
  border-radius: 8px;
}

.article-code > header {
  display: flex;
  min-height: 38px;
  padding: 0 11px 0 13px;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  border-bottom: 1px solid #dfe4ea;
  color: #697581;
  background: #f4f6f8;
  font-size: 11px;
}

.article-code > header > button,
.official-language-tabs button {
  padding: 3px 6px;
  border: 0;
  border-radius: 4px;
  color: #6d7884;
  background: transparent;
  cursor: pointer;
  font-size: 10px;
}

.article-code > header > button:hover {
  color: #1688e8;
  background: #e9f4ff;
}

.official-language-tabs {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
}

.official-language-tabs button.active {
  color: #147bd3;
  background: #fff;
  box-shadow: 0 1px 3px rgba(36, 52, 70, 0.1);
}

.article-code pre {
  max-height: 430px;
  margin: 0;
  padding: 16px;
  overflow: auto;
  color: #e6edf3;
  background: #161b22;
  font: 12px/1.7 var(--cl-font-mono);
  tab-size: 4;
}

.article-code code {
  font: inherit;
}

.code-missing {
  padding: 34px 16px;
  color: #8a94a0;
  background: #f6f7f9;
  font-size: 12px;
  text-align: center;
}

.detail-loading {
  display: grid;
  margin-top: 16px;
  gap: 11px;
}

.detail-loading span {
  display: block;
  height: 12px;
  border-radius: 4px;
  background: #f0f2f5;
}

.detail-loading .title { width: 58%; height: 22px; }
.detail-loading .meta { width: 28%; }
.detail-loading .short { width: 62%; }

.compose-heading {
  margin-top: 12px;
}

.solution-form {
  display: grid;
  margin-top: 18px;
  gap: 16px;
}

.solution-form label {
  display: grid;
  gap: 7px;
}

.solution-form label > span {
  color: #485360;
  font-size: 12px;
  font-weight: 650;
}

.solution-form label small {
  margin-left: 4px;
  color: #9aa2ad;
  font-size: 10px;
  font-weight: 400;
}

.compose-language {
  width: 180px;
}

.solution-form .compose-code :deep(textarea) {
  color: #d8e1eb;
  background: #171c23;
  font-family: var(--cl-font-mono);
  font-size: 12px;
  line-height: 1.65;
}

.compose-actions {
  justify-content: flex-end;
  gap: 8px;
}

.compose-actions > button:not(.publish-button) {
  height: 34px;
  padding: 0 14px;
  border: 1px solid #dce1e7;
  border-radius: 7px;
  color: #5f6b78;
  background: #fff;
  cursor: pointer;
  font-size: 12px;
}

/* 力扣式题解列表 */
.solution-tools {
  display: flex;
  min-height: 42px;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.solution-search {
  display: flex;
  min-width: 0;
  height: 38px;
  padding: 0 10px;
  flex: 1 1 auto;
  align-items: center;
  gap: 7px;
  border-radius: 9px;
  background: #f5f6f8;
}

.solution-search svg {
  width: 17px;
  height: 17px;
  flex: 0 0 auto;
  color: #7f8995;
  stroke: currentColor;
  stroke-width: 1.6;
  stroke-linecap: round;
}

.solution-search input {
  min-width: 0;
  flex: 1;
  border: 0;
  outline: 0;
  color: #343c46;
  background: transparent;
  font-size: 12px;
}

.solution-search input::placeholder { color: #a0a7b1; }
.solution-search input::-webkit-search-cancel-button { display: none; }
.solution-search > button {
  width: 22px;
  height: 22px;
  padding: 0;
  border: 0;
  border-radius: 50%;
  color: #8d96a1;
  background: transparent;
  cursor: pointer;
  font-size: 17px;
  line-height: 1;
}

.toolbar-actions,
.solution-sort,
.solution-compose-banner,
.official-solution-row,
.solution-row,
.solution-row-main,
.row-title,
.row-tags,
.row-meta,
.solution-filters {
  display: flex;
  align-items: center;
}

.toolbar-actions {
  flex: 0 0 auto;
  gap: 8px;
}

.solution-sort {
  height: 34px;
  padding: 0 4px 0 7px;
  gap: 3px;
  border-radius: 7px;
}

.solution-sort:hover { background: #f5f6f8; }
.solution-sort svg {
  width: 16px;
  height: 16px;
  color: #77828e;
  stroke: currentColor;
  stroke-width: 1.5;
  stroke-linecap: round;
  stroke-linejoin: round;
}
.solution-sort select {
  padding: 0 3px;
  border: 0;
  outline: 0;
  color: #5f6b77;
  background: transparent;
  cursor: pointer;
  font-size: 11px;
}

.solution-filters {
  margin-top: 7px;
  flex-wrap: wrap;
  gap: 7px;
}

.solution-filters button {
  height: 31px;
  padding: 0 13px;
  border: 0;
  border-radius: 999px;
  color: #56616d;
  background: #f1f3f5;
  cursor: pointer;
  font-size: 11px;
  transition: color 0.15s ease, background-color 0.15s ease;
}

.solution-filters button:hover { background: #e8ebef; }
.solution-filters button.active {
  color: #fff;
  background: #22262a;
  font-weight: 600;
}

.solution-compose-banner {
  min-height: 50px;
  margin-top: 12px;
  padding: 7px 8px 7px 12px;
  gap: 10px;
  border-radius: 9px;
  background: #f5f6f8;
}

.compose-plus {
  display: grid;
  width: 24px;
  height: 24px;
  flex: 0 0 24px;
  place-items: center;
  border-radius: 50%;
  color: #6c7783;
  background: #e4e7eb;
  font-size: 19px;
  font-weight: 300;
  line-height: 1;
}

.solution-compose-banner p {
  min-width: 0;
  margin: 0;
  overflow: hidden;
  color: #444d58;
  font-size: 12px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.solution-compose-banner button {
  display: inline-flex;
  height: 35px;
  padding: 0 13px;
  margin-left: auto;
  flex: 0 0 auto;
  align-items: center;
  gap: 5px;
  border: 0;
  border-radius: 7px;
  color: #fff;
  background: #0caf20;
  cursor: pointer;
  font-size: 12px;
  font-weight: 650;
}

.solution-compose-banner button:hover { background: #079a1a; }
.solution-compose-banner button svg {
  width: 15px;
  height: 15px;
  stroke: currentColor;
  stroke-width: 1.6;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.official-solution-row,
.solution-row {
  width: 100%;
  padding: 20px 8px 18px;
  align-items: flex-start;
  gap: 13px;
  border: 0;
  border-bottom: 1px solid #eceef1;
  color: inherit;
  background: #fff;
  cursor: pointer;
  text-align: left;
  transition: background-color 0.15s ease;
}

.official-solution-row { margin-top: 8px; }
.official-solution-row:hover:not(:disabled),
.solution-row:hover { background: #fafbfc; }
.official-solution-row.locked { cursor: default; }

.official-logo {
  display: grid;
  width: 42px;
  height: 42px;
  flex: 0 0 42px;
  place-items: center;
  border-radius: 50%;
  color: #fff;
  background: #181b20;
}

.official-logo svg { width: 25px; height: 25px; }
.official-solution-row.locked .official-logo { background: #525b66; }

.solution-row > .el-avatar {
  flex: 0 0 auto;
  color: #fff;
  background: #5b8fc7;
  font-size: 13px;
  font-weight: 650;
}

.solution-row-main {
  min-width: 0;
  flex: 1 1 auto;
  align-items: stretch;
  flex-direction: column;
}

.row-author {
  color: #727c87;
  font-size: 12px;
  line-height: 1.4;
}

.official-author {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #626d79;
  font-weight: 600;
}

.official-author > i {
  display: grid;
  width: 16px;
  height: 16px;
  place-items: center;
  border-radius: 50%;
  color: #fff;
  background: #1688e8;
  font-size: 9px;
  font-style: normal;
  font-weight: 800;
}

.row-title {
  margin-top: 4px;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
}

.row-title strong {
  color: #242a31;
  font-size: 15px;
  font-weight: 700;
  line-height: 1.45;
}

.row-title em {
  padding: 3px 7px;
  border-radius: 5px;
  font-size: 10px;
  font-style: normal;
  font-weight: 650;
  white-space: nowrap;
}

.official-pill { color: #aa6411; background: #fff0d8; }
.mine-pill { color: #12835f; background: #e5f7ef; }

.row-excerpt {
  display: -webkit-box;
  margin-top: 6px;
  overflow: hidden;
  color: #596571;
  font-size: 12px;
  line-height: 1.7;
  -webkit-box-orient: vertical;
  -webkit-line-clamp: 2;
}

.row-tags {
  margin-top: 9px;
  flex-wrap: wrap;
  gap: 6px;
}

.row-tags i {
  padding: 3px 8px;
  border-radius: 999px;
  color: #606b77;
  background: #f1f3f5;
  font-size: 10px;
  font-style: normal;
}

.row-meta {
  margin-top: 11px;
  gap: 10px;
  color: #8d96a1;
  font-size: 10px;
}

.row-meta > span::before {
  margin-right: 4px;
  content: '◷';
}

.row-meta b {
  margin-left: auto;
  color: #2788df;
  font-weight: 600;
}

.row-engagement {
  color: var(--cl-text-muted);
  font-variant-numeric: tabular-nums;
}

.row-meta b i {
  display: inline-block;
  margin-left: 2px;
  font-style: normal;
  transition: transform 0.15s ease;
}

.official-solution-row:hover:not(:disabled) .row-meta i,
.solution-row:hover .row-meta i { transform: translateX(2px); }

.article-engagement {
  display: flex;
  margin-top: 18px;
  padding: 11px 0;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  border-top: 1px solid var(--cl-border);
  border-bottom: 1px solid var(--cl-border);
  color: var(--cl-text-muted);
  font-size: 11px;
}

.article-engagement button {
  display: inline-flex;
  height: 30px;
  padding: 0 11px;
  align-items: center;
  gap: 5px;
  border: 1px solid var(--cl-border);
  border-radius: 999px;
  color: var(--cl-text-secondary);
  background: var(--cl-surface-subtle);
  cursor: pointer;
  font-size: 11px;
  font-weight: 600;
}

.article-engagement button:hover:not(:disabled) {
  border-color: #2cbb5d;
  color: #1a9b52;
}

.article-engagement button.active {
  border-color: rgba(44, 187, 93, 0.45);
  color: #1ca55a;
  background: rgba(44, 187, 93, 0.12);
}

.article-engagement button:disabled {
  cursor: wait;
  opacity: 0.65;
}

.article-engagement button svg {
  width: 15px;
  height: 15px;
}

.solution-rows {
  display: block;
}

.solution-skeletons {
  display: grid;
  gap: 0;
}

.solution-skeletons > div {
  min-height: 145px;
  padding: 22px 8px;
  grid-template-columns: 42px minmax(0, 1fr);
  border: 0;
  border-bottom: 1px solid #eceef1;
  border-radius: 0;
}

.solution-skeletons .avatar { width: 38px; height: 38px; }

.official-error {
  margin: 0;
  padding: 8px 10px 10px;
  color: #cf4743;
  font-size: 11px;
}

@media (max-width: 680px) {
  .solution-tools { align-items: stretch; flex-direction: column; }
  .toolbar-actions { justify-content: flex-end; }
  .solution-compose-banner p { white-space: normal; }
  .solution-compose-banner button { padding: 0 10px; }
  .official-solution-row,
  .solution-row { padding-right: 2px; padding-left: 2px; gap: 10px; }
}

@media (max-width: 680px) {
  .solution-pagination {
    align-items: flex-start;
    flex-direction: column;
  }

  .compose-language {
    width: 100%;
  }
}
</style>
