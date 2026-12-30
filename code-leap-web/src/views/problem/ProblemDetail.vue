<template>
  <div v-if="loading" class="workspace-loading">
    <div class="loading-toolbar">
      <span class="cl-skeleton" />
      <span class="cl-skeleton" />
    </div>
    <div class="loading-panes">
      <div class="loading-statement">
        <span class="cl-skeleton wide" />
        <span class="cl-skeleton medium" />
        <span v-for="item in 6" :key="item" class="cl-skeleton line" :class="{ short: item === 3 || item === 6 }" />
      </div>
      <div class="loading-editor">
        <span v-for="item in 8" :key="item" class="cl-skeleton code" :class="{ short: item % 3 === 0 }" />
      </div>
    </div>
  </div>

  <div v-else-if="!problem" class="empty-panel workspace-empty">
    <el-empty description="题目不存在或已被移除">
      <router-link to="/">
        <el-button type="primary">返回题库</el-button>
      </router-link>
    </el-empty>
  </div>

  <div v-else class="problem-workspace">
    <div
      ref="workspaceRef"
      class="split-workspace"
      :class="{ dragging: splitDragging, 'has-result': Boolean(latestSubmissionId) }"
      :style="{ '--split-left-weight': `${splitRatio}fr`, '--split-right-weight': `${100 - splitRatio}fr` }"
    >
      <section class="problem-pane" aria-label="题目内容">
        <div class="problem-pane-tabs">
          <nav class="detail-tabs" aria-label="题目详情导航">
            <div class="detail-tab-list" role="tablist" aria-label="题目详情标签">
              <button
                id="problem-description-tab"
                type="button"
                role="tab"
                aria-controls="problem-description-panel"
                :aria-selected="activeDetailTab === 'description'"
                :class="{ active: activeDetailTab === 'description' }"
                @click="selectDetailTab('description')"
              >
                <svg class="description-icon" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                  <rect x="4" y="2.75" width="12" height="14.5" rx="1.8" />
                  <path d="M7 6.5h6M7 9.75h6M7 13h3.8" />
                </svg>
                <span>题目描述</span>
              </button>
              <i aria-hidden="true" />
              <button
                id="problem-solution-tab"
                type="button"
                role="tab"
                aria-controls="problem-solution-panel"
                :aria-selected="activeDetailTab === 'solution'"
                :class="{ active: activeDetailTab === 'solution' }"
                @click="selectDetailTab('solution')"
              >
                <svg class="solution-icon" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                  <path d="M7.3 3h5.4M8.2 3v4L4.8 14c-.7 1.5.4 3.2 2.1 3.2h6.2c1.7 0 2.8-1.7 2.1-3.2L11.8 7V3" />
                  <path d="M6.7 12.5h6.6" />
                </svg>
                <span>题解</span>
              </button>
              <i aria-hidden="true" />
              <button
                id="problem-history-tab"
                type="button"
                role="tab"
                aria-controls="problem-history-panel"
                :aria-selected="activeDetailTab === 'history'"
                :class="{ active: activeDetailTab === 'history' }"
                @click="selectDetailTab('history')"
              >
                <svg class="history-tab-icon" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                  <path d="M4.2 6.8A6.6 6.6 0 1 1 4 12.4" />
                  <path d="M4.1 3.9v3.5h3.5M10 6.6v3.8l2.6 1.5" />
                </svg>
                <span>提交记录</span>
              </button>
            </div>
          </nav>
          <router-link class="pane-back-link" to="/" aria-label="返回题库" title="返回题库">
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="m14 6-6 6 6 6" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
          </router-link>
        </div>

        <div v-if="activeDetailTab === 'description'" id="problem-description-panel" class="pane-scroll" role="tabpanel" aria-labelledby="problem-description-tab">
          <header class="statement-head">
            <div class="statement-title-line">
              <h2><template v-if="problem.problemNo != null">{{ problem.problemNo }}. </template>{{ problem.title }}</h2>
              <span class="difficulty-pill" :class="difficultyTone">{{ difficultyOf(problem.difficulty).label }}</span>
            </div>
            <div class="problem-meta">
              <span>时间限制 {{ problem.timeLimitMs }} ms</span>
              <span>内存限制 {{ problem.memoryLimitMb }} MB</span>
            </div>
            <div v-if="problem.tags?.length" class="problem-tags">
              <span v-for="tag in problem.tags" :key="tag.id">{{ tag.name }}</span>
            </div>
          </header>

          <article class="statement-body">
            <section class="statement-section">
              <h3>题目描述</h3>
              <div class="rich-text">{{ problem.description || '暂无描述' }}</div>
            </section>

            <div class="io-grid">
              <section class="statement-section io-card">
                <h3>输入说明</h3>
                <div class="rich-text">{{ problem.inputDesc || '无' }}</div>
              </section>
              <section class="statement-section io-card">
                <h3>输出说明</h3>
                <div class="rich-text">{{ problem.outputDesc || '无' }}</div>
              </section>
            </div>

            <section class="statement-section">
              <div class="section-heading">
                <h3>示例</h3>
              </div>
              <div class="sample-grid">
                <div>
                  <label>输入</label>
                  <pre>{{ problem.sampleInput || '（空）' }}</pre>
                </div>
                <div>
                  <label>输出</label>
                  <pre>{{ problem.sampleOutput || '（空）' }}</pre>
                </div>
              </div>
            </section>

            <section
              v-if="problem.timeComplexity || problem.spaceComplexity"
              class="statement-section complexity-section"
            >
              <div class="section-heading">
                <h3>复杂度</h3>
              </div>
              <div class="complexity-grid">
                <div class="complexity-card">
                  <span>时间复杂度</span>
                  <strong>{{ problem.timeComplexity || '未标注' }}</strong>
                </div>
                <div class="complexity-card">
                  <span>空间复杂度</span>
                  <strong>{{ problem.spaceComplexity || '未标注' }}</strong>
                </div>
              </div>
            </section>

            <section class="statement-section hint-section">
              <div class="section-heading hint-heading">
                <h3>解题提示</h3>
              </div>
              <div class="hint-accordion" role="list" aria-label="解题提示">
                <div
                  v-for="level in hintLevels"
                  :key="level"
                  class="hint-item"
                  :class="{ expanded: isHintExpanded(level) }"
                  role="listitem"
                >
                  <button
                    type="button"
                    class="hint-item-toggle"
                    :aria-expanded="isHintExpanded(level)"
                    @click="toggleHint(level)"
                  >
                    <svg class="hint-bulb" viewBox="0 0 24 24" fill="none" aria-hidden="true">
                      <path d="M9 18h6M10 21h4M8.5 14.5a6 6 0 1 1 7 0c-.8.6-1.2 1.4-1.2 2.2H9.7c0-.8-.4-1.6-1.2-2.2Z" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                    </svg>
                    <span class="hint-item-title">提示 {{ level }}</span>
                    <svg class="hint-chevron" viewBox="0 0 20 20" fill="none" aria-hidden="true">
                      <path d="m5.5 7.5 4.5 5 4.5-5" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                    </svg>
                  </button>
                  <div v-if="isHintExpanded(level)" class="hint-item-content">{{ hintTexts[level - 1] }}</div>
                </div>
              </div>
            </section>

            <section v-if="testCases.length" class="statement-section testcase-section">
              <div class="section-heading testcase-heading">
                <h3>测试点</h3>
              </div>
              <div class="testcase-list">
                <div v-for="(item, index) in testCases" :key="item.id ?? index" class="testcase-item">
                  <button
                    type="button"
                    class="testcase-toggle"
                    :aria-expanded="expandedTestCases.includes(index + 1)"
                    @click="toggleTestCase(index + 1)"
                  >
                    <span class="testcase-title">测试点 #{{ index + 1 }}</span>
                    <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
                      <path d="m6 8 4 4 4-4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                    </svg>
                  </button>
                  <div v-if="expandedTestCases.includes(index + 1)" class="testcase-content">
                    <div>
                      <label>输入</label>
                      <pre>{{ item.input || '（空）' }}</pre>
                    </div>
                    <div>
                      <label>期望输出</label>
                      <pre>{{ item.output || '（空）' }}</pre>
                    </div>
                  </div>
                </div>
              </div>
            </section>
          </article>
        </div>

        <div v-else-if="activeDetailTab === 'solution'" id="problem-solution-panel" class="pane-scroll detail-tab-pane solution-tab-pane" role="tabpanel" aria-labelledby="problem-solution-tab">
          <div class="learning-zone">
            <ReferenceAnswerPanel
              ref="referenceAnswerPanel"
              :problem-id="problem.id"
              :problem-title="problem.title"
              :preferred-language="language"
              :current-code="code"
              :auto-load="true"
            />
          </div>
        </div>

        <div
          v-else
          id="problem-history-panel"
          class="pane-scroll detail-tab-pane history-tab-pane"
          :class="{ 'has-selected-submission': Boolean(selectedHistorySubmissionId) }"
          role="tabpanel"
          aria-labelledby="problem-history-tab"
        >
          <div v-if="selectedHistorySubmissionId" class="submission-inline-detail">
            <button class="submission-history-back" type="button" @click="selectedHistorySubmissionId = null">
              <span aria-hidden="true">←</span>
              返回提交记录
            </button>
            <InlineJudgeResult :submission-id="selectedHistorySubmissionId" />
          </div>

          <template v-else>
            <div v-if="problemHistoryLoading" class="submission-history-loading" aria-label="正在加载提交记录">
              <span v-for="item in 5" :key="item" />
            </div>
            <div v-else-if="problemHistoryError" class="submission-history-state">
              <strong>提交记录加载失败</strong>
              <p>{{ problemHistoryError }}</p>
              <button type="button" @click="loadProblemHistory">重新加载</button>
            </div>
            <div v-else-if="problemSubmissions.length" class="submission-history-list">
              <button
                v-for="item in problemSubmissions"
                :key="item.id"
                type="button"
                class="submission-history-row"
                @click="selectedHistorySubmissionId = item.id"
              >
                <span class="submission-status" :class="submissionStatusTone(item.status)">{{ submissionStatusLabel(item.status) }}</span>
                <div>
                  <strong>{{ item.problemTitle || `题目 #${item.problemId}` }}</strong>
                  <span>提交 #{{ item.id }}</span>
                </div>
                <span class="submission-language">{{ languageLabel(item.language) }}</span>
                <time>{{ formatSubmissionTime(item.createTime) }}</time>
                <b aria-hidden="true">›</b>
              </button>
            </div>
            <div v-else class="submission-history-state">
              <strong>还没有提交记录</strong>
              <p>在右侧编辑器中完成代码并提交后，结果会显示在这里。</p>
            </div>
          </template>
        </div>
      </section>

      <div
        class="pane-splitter"
        role="separator"
        aria-label="调整题目与编辑器的宽度"
        aria-orientation="vertical"
        :aria-valuemin="0"
        :aria-valuemax="100"
        :aria-valuenow="Math.round(splitRatio)"
        tabindex="0"
        @pointerdown="startSplitDrag"
        @keydown="onSplitterKeydown"
        @dblclick="resetSplit"
      >
        <span />
      </div>

      <section
        ref="solutionPaneRef"
        class="solution-pane"
        :class="{ 'result-resizing': resultResizing, 'result-expanded': resultExpanded }"
        :style="{ '--result-ratio': `${resultRatio}%` }"
        aria-label="代码与判题"
      >
        <header v-show="!resultExpanded" class="code-pane-header">
          <div>
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="m9 7-5 5 5 5M15 7l5 5-5 5M13.5 5 10.5 19" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
            <strong>代码</strong>
          </div>
          <span class="code-save-state"><i />{{ draftHint }}</span>
        </header>

        <template v-if="problem.type === 'PROGRAMMING'">
          <div v-show="!resultExpanded" class="editor-toolbar">
            <div class="language-picker">
              <span class="toolbar-label">语言</span>
              <el-select v-model="language" class="lang" aria-label="选择编程语言" @change="changeLanguage">
                <el-option v-for="item in languages" :key="item.value" :label="item.label" :value="item.value" />
              </el-select>
            </div>
            <div class="editor-actions">
              <button class="plain-action" type="button" :disabled="!hasDraft" @click="restoreTemplate">恢复模板</button>
              <el-button type="primary" class="submit-button" :loading="submitting" @click="submit">提交</el-button>
            </div>
          </div>

          <div v-show="!resultExpanded" class="editor-stage">
            <CodeEditor
              v-model="code"
              :language="activeLanguage"
              @change="queueDraftSave"
            />
            <div class="editor-statusbar">
              <span>{{ draftHint }}</span>
              <span class="editor-mode mono">UTF-8 · LF</span>
            </div>
          </div>
        </template>

        <div v-else v-show="!resultExpanded" class="unsupported-editor">
          <div class="unsupported-mark">Aa</div>
          <strong>该题型暂不支持在线作答</strong>
          <p>可以在左侧查看题目、示例和测试点。</p>
        </div>

        <template v-if="latestSubmissionId">
          <div
            class="result-splitter"
            role="separator"
            aria-label="调整编辑器与提交结果的高度"
            aria-orientation="horizontal"
            aria-valuemin="18"
            aria-valuemax="100"
            :aria-valuenow="Math.round(resultRatio)"
            :aria-valuetext="`提交结果约占 ${Math.round(resultRatio)}%`"
            tabindex="0"
            @pointerdown="startResultResize"
            @keydown="onResultResizeKeydown"
            @dblclick="resetResultSize"
          >
            <span />
          </div>
          <div ref="inlineResultHost" class="result-dock">
            <InlineJudgeResult :submission-id="latestSubmissionId" />
          </div>
        </template>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, defineAsyncComponent, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getProblem, listProblemTestCases } from '../../api/problem'
import { getJudgeHistory, submitJudge } from '../../api/judge'
import { recordLearningHint } from '../../api/learning'
import InlineJudgeResult from '../../components/InlineJudgeResult.vue'
import ReferenceAnswerPanel from '../../components/ReferenceAnswerPanel.vue'
import { DEFAULT_CODE_TEMPLATES, JUDGE_LANGUAGES, difficultyOf, languageLabel, stripGeneratedHarness } from '../../utils/problem'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const userStore = useUserStore()
const loading = ref(true)
const problem = ref(null)
const language = ref('cpp')
const code = ref('')
const submitting = ref(false)
const languages = JUDGE_LANGUAGES
let codeEditorRequest
function loadCodeEditor() {
  if (!codeEditorRequest) codeEditorRequest = import('../../components/CodeEditor.vue')
  return codeEditorRequest
}
const CodeEditor = defineAsyncComponent(loadCodeEditor)
const drafts = ref({})
const activeLanguage = ref('cpp')
const latestSubmissionId = ref(null)
const inlineResultHost = ref(null)
const referenceAnswerPanel = ref(null)
const expandedHintLevels = ref([])
const workspaceRef = ref(null)
const solutionPaneRef = ref(null)
const testCases = ref([])
const expandedTestCases = ref([])
const activeDetailTab = ref('description')
const DEFAULT_HINTS = [
  '先结合题目描述和示例手动推演一遍，确认输入、输出和边界条件。',
  '把题目拆成输入、状态、转移和输出四个部分，逐项检查是否有遗漏。',
  '先实现最小可行思路，再用样例和边界数据逐步验证。',
]
const hintTexts = computed(() => {
  const authored = (problem.value?.hints || [])
    .map((hint) => String(hint || '').trim())
    .filter(Boolean)
  return authored.length ? authored : DEFAULT_HINTS
})
const hintLevels = computed(() => hintTexts.value.map((_, index) => index + 1))
const problemSubmissions = ref([])
const selectedHistorySubmissionId = ref(null)
const problemHistoryLoading = ref(false)
const problemHistoryLoaded = ref(false)
const problemHistoryError = ref('')
const splitRatio = ref(46)
const splitDragging = ref(false)
let dragBounds = null
let splitPreviewRatio = null
let splitPreviewFrame = 0
const RESULT_RATIO_DEFAULT = 36
const RESULT_RATIO_MIN = 18
const RESULT_RATIO_MAX = 100
const RESULT_MIN_HEIGHT = 150
const resultRatio = ref(RESULT_RATIO_DEFAULT)
const resultDesktopLayout = ref(typeof window === 'undefined' || window.innerWidth >= 980)
const resultExpanded = computed(() => resultDesktopLayout.value && Boolean(latestSubmissionId.value)
  && resultRatio.value >= RESULT_RATIO_MAX)
const resultResizing = ref(false)
let resultDragBounds = null
let resultPreviewRatio = null
let resultPreviewExpanded = false
let resultPreviewFrame = 0
let draftTimer = null
let draftStorageKey = ''
let problemRequest = 0
let problemHistoryRequest = 0
let activeProblemId = null

const difficultyTone = computed(() => {
  if (problem.value?.difficulty === 1) return 'easy'
  if (problem.value?.difficulty === 2) return 'medium'
  return 'hard'
})

const hasDraft = computed(() => {
  if (!problem.value) return false
  return Object.prototype.hasOwnProperty.call(drafts.value, language.value)
})

const draftHint = computed(() => (hasDraft.value ? '草稿已保存' : '自动保存草稿'))

function selectDetailTab(tab) {
  if (tab !== 'history') selectedHistorySubmissionId.value = null
  activeDetailTab.value = tab
  if (tab === 'history' && !problemHistoryLoaded.value && !problemHistoryLoading.value) {
    loadProblemHistory()
  }
}

function submissionStatusLabel(status) {
  if (status === 'AC') return 'AC'
  if (status === 'PENDING' || status === 'JUDGING') return '判题中'
  return status || '—'
}

function submissionStatusTone(status) {
  if (status === 'AC') return 'accepted'
  if (status === 'PENDING' || status === 'JUDGING') return 'pending'
  return 'failed'
}

function formatSubmissionTime(value) {
  if (!value) return '--'
  const date = new Date(String(value).replace(' ', 'T'))
  if (Number.isNaN(date.getTime())) return String(value).slice(5, 10)
  const now = new Date()
  if (date.toDateString() === now.toDateString()) {
    return `今天 ${String(date.getHours()).padStart(2, '0')}:${String(date.getMinutes()).padStart(2, '0')}`
  }
  return `${date.getMonth() + 1}月${date.getDate()}日`
}

async function loadProblemHistory(problemId = problem.value?.id) {
  if (problemId == null) return
  const request = ++problemHistoryRequest
  problemHistoryLoading.value = true
  problemHistoryError.value = ''
  try {
    const page = await getJudgeHistory({ pageNum: 1, pageSize: 20, problemId })
    if (request !== problemHistoryRequest) return
    problemSubmissions.value = page?.records || []
    problemHistoryLoaded.value = true
  } catch (error) {
    if (request !== problemHistoryRequest) return
    problemSubmissions.value = []
    problemHistoryError.value = error?.message || '请稍后重试'
  } finally {
    if (request === problemHistoryRequest) problemHistoryLoading.value = false
  }
}

function templateFor(lang) {
  return problem.value?.templates?.find((item) => item.language === lang)?.code ?? DEFAULT_CODE_TEMPLATES[lang] ?? ''
}

function loadDrafts() {
  try {
    const parsed = JSON.parse(localStorage.getItem(draftStorageKey) || '{}')
    const source = parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {}
    let changed = false
    const normalized = {}
    for (const [lang, value] of Object.entries(source)) {
      const cleaned = stripGeneratedHarness(value, lang)
      if (cleaned !== value) changed = true
      if (cleaned.trim()) normalized[lang] = cleaned
      else changed = true
    }
    drafts.value = normalized
    if (changed) persistDrafts()
  } catch {
    drafts.value = {}
  }
}

function persistDrafts() {
  try {
    if (Object.keys(drafts.value).length === 0) localStorage.removeItem(draftStorageKey)
    else localStorage.setItem(draftStorageKey, JSON.stringify(drafts.value))
  } catch {
    // 浏览器存储不可用时保持编辑内容，不阻断作答。
  }
}

function saveCurrentDraft() {
  clearTimeout(draftTimer)
  draftTimer = null
  if (!problem.value || !activeLanguage.value) return
  drafts.value[activeLanguage.value] = code.value
  persistDrafts()
}

function queueDraftSave() {
  if (!problem.value) return
  clearTimeout(draftTimer)
  draftTimer = setTimeout(saveCurrentDraft, 250)
}

async function changeLanguage(nextLanguage) {
  const previous = activeLanguage.value
  if (nextLanguage === previous) return
  const saved = Object.prototype.hasOwnProperty.call(drafts.value, previous)
    ? drafts.value[previous]
    : templateFor(previous)
  if (code.value !== saved) {
    try {
      await ElMessageBox.confirm(
        '切换后会把当前代码保存在本机草稿，确定切换语言吗？',
        '切换语言',
        { type: 'info', confirmButtonText: '切换', cancelButtonText: '留在当前语言' },
      )
    } catch {
      language.value = previous
      return
    }
  }
  saveCurrentDraft()
  activeLanguage.value = nextLanguage
  code.value = Object.prototype.hasOwnProperty.call(drafts.value, nextLanguage)
    ? drafts.value[nextLanguage]
    : templateFor(nextLanguage)
}

async function restoreTemplate() {
  try {
    await ElMessageBox.confirm('恢复模板会删除当前语言的本机草稿。', '恢复模板', {
      type: 'warning',
      confirmButtonText: '恢复',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  delete drafts.value[language.value]
  persistDrafts()
  code.value = templateFor(language.value)
}

async function submit() {
  if (!problem.value) return
  if (!code.value.trim()) {
    ElMessage.warning('请先填写代码')
    return
  }
  submitting.value = true
  try {
    saveCurrentDraft()
    latestSubmissionId.value = await submitJudge({
      problemId: problem.value.id,
      language: language.value,
      code: code.value,
    })
    await referenceAnswerPanel.value?.refreshAccess()
    await nextTick()
    inlineResultHost.value?.scrollIntoView({ behavior: 'smooth', block: 'nearest' })
  } finally {
    submitting.value = false
  }
}

function toggleTestCase(number) {
  const index = expandedTestCases.value.indexOf(number)
  if (index >= 0) expandedTestCases.value.splice(index, 1)
  else expandedTestCases.value.push(number)
}

function clampSplit(value) {
  return Math.min(100, Math.max(0, value))
}

function applySplit(value) {
  cancelSplitPreview()
  splitRatio.value = clampSplit(value)
  try {
    localStorage.setItem('codeleap:workspace-split', String(splitRatio.value))
  } catch {
    // 忽略隐私模式下的存储限制。
  }
}

function startSplitDrag(event) {
  if (window.innerWidth < 980 || !workspaceRef.value) return
  event.preventDefault()
  splitDragging.value = true
  dragBounds = workspaceRef.value.getBoundingClientRect()
  splitPreviewRatio = splitRatio.value
  window.addEventListener('pointermove', onSplitPointerMove)
  window.addEventListener('pointerup', stopSplitDrag)
  window.addEventListener('pointercancel', stopSplitDrag)
  document.body.style.userSelect = 'none'
}

function onSplitPointerMove(event) {
  if (!splitDragging.value || !dragBounds) return
  const ratio = ((event.clientX - dragBounds.left) / dragBounds.width) * 100
  previewSplitRatio(ratio)
}

function previewSplitRatio(value) {
  splitPreviewRatio = clampSplit(value)
  if (splitPreviewFrame) return
  splitPreviewFrame = requestAnimationFrame(() => {
    splitPreviewFrame = 0
    if (!splitDragging.value || splitPreviewRatio == null || !workspaceRef.value) return
    const ratio = Math.round(splitPreviewRatio * 10) / 10
    workspaceRef.value.style.setProperty('--split-left-weight', `${ratio}fr`)
    workspaceRef.value.style.setProperty('--split-right-weight', `${100 - ratio}fr`)
  })
}

function cancelSplitPreview() {
  if (splitPreviewFrame) cancelAnimationFrame(splitPreviewFrame)
  splitPreviewFrame = 0
  splitPreviewRatio = null
}

function stopSplitDrag() {
  if (splitDragging.value) {
    if (splitPreviewFrame) cancelAnimationFrame(splitPreviewFrame)
    splitPreviewFrame = 0
    const ratio = Math.round(clampSplit(splitPreviewRatio ?? splitRatio.value) * 10) / 10
    splitRatio.value = ratio
    workspaceRef.value?.style.setProperty('--split-left-weight', `${ratio}fr`)
    workspaceRef.value?.style.setProperty('--split-right-weight', `${100 - ratio}fr`)
    splitPreviewRatio = null
    try {
      localStorage.setItem('codeleap:workspace-split', String(ratio))
    } catch {
      // 忽略隐私模式下的存储限制。
    }
  }
  splitDragging.value = false
  dragBounds = null
  document.body.style.removeProperty('user-select')
  window.removeEventListener('pointermove', onSplitPointerMove)
  window.removeEventListener('pointerup', stopSplitDrag)
  window.removeEventListener('pointercancel', stopSplitDrag)
}

function onSplitterKeydown(event) {
  if (event.key === 'ArrowLeft') {
    event.preventDefault()
    applySplit(splitRatio.value - 2)
  } else if (event.key === 'ArrowRight') {
    event.preventDefault()
    applySplit(splitRatio.value + 2)
  } else if (event.key === 'Home') {
    event.preventDefault()
    resetSplit()
  }
}

function resetSplit() {
  applySplit(46)
}

function resultRatioLimits(paneHeight) {
  if (!Number.isFinite(paneHeight) || paneHeight <= 0) {
    return { min: RESULT_RATIO_MIN, max: RESULT_RATIO_MAX }
  }
  const min = Math.max(
    RESULT_RATIO_MIN,
    (RESULT_MIN_HEIGHT / paneHeight) * 100,
  )
  return { min: Math.min(RESULT_RATIO_MAX, min), max: RESULT_RATIO_MAX }
}

function clampResultRatio(value, paneHeight = solutionPaneRef.value?.getBoundingClientRect().height) {
  if (value >= RESULT_RATIO_MAX) return RESULT_RATIO_MAX
  const limits = resultRatioLimits(paneHeight)
  return Math.min(limits.max, Math.max(limits.min, value))
}

function applyResultRatio(value) {
  cancelResultPreview()
  resultRatio.value = Math.round(clampResultRatio(value) * 10) / 10
  try {
    localStorage.setItem('codeleap:result-pane-ratio', String(resultRatio.value))
  } catch {
    // 忽略隐私模式下的存储限制。
  }
}

function startResultResize(event) {
  if (window.innerWidth < 980 || !solutionPaneRef.value || (event.pointerType === 'mouse' && event.button !== 0)) return
  event.preventDefault()
  resultResizing.value = true
  resultDragBounds = solutionPaneRef.value.getBoundingClientRect()
  resultPreviewRatio = resultRatio.value
  resultPreviewExpanded = resultRatio.value >= RESULT_RATIO_MAX
  window.addEventListener('pointermove', onResultPointerMove)
  window.addEventListener('pointerup', stopResultResize)
  window.addEventListener('pointercancel', stopResultResize)
  document.body.style.userSelect = 'none'
  document.body.style.cursor = 'row-resize'
}

function onResultPointerMove(event) {
  if (!resultResizing.value || !resultDragBounds) return
  const ratio = ((resultDragBounds.bottom - event.clientY) / resultDragBounds.height) * 100
  previewResultRatio(ratio)
}

function previewResultRatio(value) {
  resultPreviewRatio = value
  if (resultPreviewFrame) return
  resultPreviewFrame = requestAnimationFrame(() => {
    resultPreviewFrame = 0
    if (!resultResizing.value || resultPreviewRatio == null || !solutionPaneRef.value) return
    const ratio = Math.round(clampResultRatio(resultPreviewRatio, resultDragBounds?.height) * 10) / 10
    const expanded = ratio >= RESULT_RATIO_MAX
    solutionPaneRef.value.style.setProperty('--result-ratio', `${ratio}%`)
    if (expanded !== resultPreviewExpanded) {
      resultPreviewExpanded = expanded
      resultRatio.value = ratio
    }
  })
}

function cancelResultPreview() {
  if (resultPreviewFrame) cancelAnimationFrame(resultPreviewFrame)
  resultPreviewFrame = 0
  resultPreviewRatio = null
}

function stopResultResize() {
  if (resultResizing.value) {
    if (resultPreviewFrame) cancelAnimationFrame(resultPreviewFrame)
    resultPreviewFrame = 0
    const restored = clampResultRatio(resultPreviewRatio ?? resultRatio.value, resultDragBounds?.height)
    resultRatio.value = Math.round(restored * 10) / 10
    solutionPaneRef.value?.style.setProperty('--result-ratio', `${resultRatio.value}%`)
    resultPreviewRatio = null
    resultPreviewExpanded = resultRatio.value >= RESULT_RATIO_MAX
    try {
      localStorage.setItem('codeleap:result-pane-ratio', String(resultRatio.value))
    } catch {
      // 忽略隐私模式下的存储限制。
    }
  }
  resultResizing.value = false
  resultDragBounds = null
  document.body.style.removeProperty('user-select')
  document.body.style.removeProperty('cursor')
  window.removeEventListener('pointermove', onResultPointerMove)
  window.removeEventListener('pointerup', stopResultResize)
  window.removeEventListener('pointercancel', stopResultResize)
}

function onResultResizeKeydown(event) {
  if (event.key === 'ArrowUp') {
    event.preventDefault()
    const maximum = resultRatioLimits().max
    applyResultRatio(resultRatio.value >= maximum - 2 ? RESULT_RATIO_MAX : resultRatio.value + 2)
  } else if (event.key === 'ArrowDown') {
    event.preventDefault()
    applyResultRatio(resultExpanded.value ? resultRatioLimits().max : resultRatio.value - 2)
  } else if (event.key === 'Home') {
    event.preventDefault()
    resetResultSize()
  } else if (event.key === 'End') {
    event.preventDefault()
    applyResultRatio(RESULT_RATIO_MAX)
  }
}

function resetResultSize() {
  applyResultRatio(RESULT_RATIO_DEFAULT)
}

function keepResultRatioWithinBounds() {
  resultDesktopLayout.value = window.innerWidth >= 980
  resultRatio.value = Math.round(clampResultRatio(resultRatio.value) * 10) / 10
}

function isHintExpanded(level) {
  return expandedHintLevels.value.includes(level)
}

function toggleHint(level) {
  if (isHintExpanded(level)) {
    expandedHintLevels.value = expandedHintLevels.value.filter((item) => item !== level)
    return
  }
  if (!expandedHintLevels.value.includes(level)) {
    expandedHintLevels.value = [...expandedHintLevels.value, level]
  }
  if (problem.value?.id != null) {
    void recordLearningHint(problem.value.id, level).catch(() => {})
  }
}

async function loadProblem(id) {
  const currentRequest = ++problemRequest
  loading.value = true
  if (!problem.value || String(problem.value.id) !== String(id)) problem.value = null
  testCases.value = []
  expandedTestCases.value = []
  expandedHintLevels.value = []
  latestSubmissionId.value = null
  void loadCodeEditor()
  const casesRequest = listProblemTestCases(id)
    .then((cases) => {
      if (currentRequest === problemRequest) testCases.value = Array.isArray(cases) ? cases : []
    })
    .catch(() => {
      if (currentRequest === problemRequest) testCases.value = []
    })
  try {
    const detail = await getProblem(id)
    if (currentRequest !== problemRequest) return
    problem.value = detail
    draftStorageKey = `codeleap:drafts:${userStore.user?.id ?? 'anonymous'}:${problem.value.id}`
    loadDrafts()
    const supported = languages.find((item) =>
      problem.value.templates?.some((template) => template.language === item.value),
    )
    language.value = supported?.value ?? 'cpp'
    activeLanguage.value = language.value
    code.value = Object.prototype.hasOwnProperty.call(drafts.value, language.value)
      ? drafts.value[language.value]
      : templateFor(language.value)
  } catch {
    if (currentRequest === problemRequest) problem.value = null
  } finally {
    if (currentRequest === problemRequest) loading.value = false
  }
  void casesRequest
}

function routeQueryValue(value) {
  const normalized = Array.isArray(value) ? value[0] : value
  return normalized == null || normalized === '' ? null : String(normalized)
}

function resetProblemHistory() {
  problemHistoryRequest += 1
  problemSubmissions.value = []
  problemHistoryLoading.value = false
  problemHistoryLoaded.value = false
  problemHistoryError.value = ''
}

watch(() => [route.params.id, route.query.tab, route.query.submissionId], ([id]) => {
  const problemChanged = activeProblemId == null || String(activeProblemId) !== String(id)
  if (problemChanged) {
    activeProblemId = id
    resetProblemHistory()
    void loadProblem(id)
  }

  const submissionId = routeQueryValue(route.query.submissionId)
  const wantsHistory = route.query.tab === 'history' || submissionId != null
  activeDetailTab.value = wantsHistory ? 'history' : 'description'
  selectedHistorySubmissionId.value = wantsHistory ? submissionId : null
  if (wantsHistory) {
    resetProblemHistory()
    void loadProblemHistory(id)
  }
}, { immediate: true })

watch(latestSubmissionId, async (submissionId) => {
  if (!submissionId) return
  await nextTick()
  keepResultRatioWithinBounds()
})

onMounted(() => {
  try {
    const savedSplit = Number(localStorage.getItem('codeleap:workspace-split'))
    if (Number.isFinite(savedSplit) && savedSplit >= 0) splitRatio.value = clampSplit(savedSplit)
  } catch {
    splitRatio.value = 46
  }
  try {
    const savedResultRatio = Number(localStorage.getItem('codeleap:result-pane-ratio'))
    if (Number.isFinite(savedResultRatio) && savedResultRatio > 0) {
      resultRatio.value = Math.min(RESULT_RATIO_MAX, Math.max(RESULT_RATIO_MIN, savedResultRatio))
    }
  } catch {
    resultRatio.value = RESULT_RATIO_DEFAULT
  }
  window.addEventListener('resize', keepResultRatioWithinBounds)
})

onUnmounted(() => {
  cancelSplitPreview()
  cancelResultPreview()
  clearTimeout(draftTimer)
  stopSplitDrag()
  stopResultResize()
  window.removeEventListener('resize', keepResultRatioWithinBounds)
})
</script>

<style scoped>
.problem-workspace {
  --split-ratio: 46;
  display: flex;
  height: 100%;
  min-height: 0;
  flex-direction: column;
  background: var(--cl-surface);
}

.problem-pane-tabs {
  display: flex;
  height: 46px;
  flex: 0 0 46px;
  align-items: stretch;
  border-bottom: 1px solid #e6e9ed;
  background: #fff;
}

.detail-tabs {
  min-width: 0;
  flex: 1 1 auto;
  overflow-x: auto;
  background: #fff;
  scrollbar-width: none;
}

.detail-tabs::-webkit-scrollbar {
  display: none;
}

.detail-tab-list {
  display: flex;
  width: max-content;
  height: 100%;
  padding: 0 7px;
  align-items: stretch;
}

.detail-tab-list button {
  position: relative;
  display: inline-flex;
  height: 100%;
  padding: 0 10px;
  align-items: center;
  gap: 6px;
  border: 0;
  color: #747b84;
  background: transparent;
  cursor: pointer;
  font-size: 13px;
  font-weight: 500;
  white-space: nowrap;
  transition: color 0.16s ease;
}

.detail-tab-list button:hover {
  color: #30363d;
}

.detail-tab-list button.active {
  color: #1d2129;
  font-weight: 650;
}

.detail-tab-list button svg {
  width: 18px;
  height: 18px;
  flex: 0 0 auto;
  color: #9acaff;
  stroke: currentColor;
  stroke-width: 1.65;
  stroke-linecap: round;
  stroke-linejoin: round;
  transition: color 0.16s ease;
}

.detail-tab-list button.active svg {
  color: #1b8df3;
}

.detail-tab-list .solution-icon {
  fill: currentColor;
  fill-opacity: 0.14;
}

.detail-tab-list > i {
  width: 1px;
  height: 18px;
  margin: auto 1px;
  background: #e7e9ec;
}

.language-picker,
.editor-actions {
  display: flex;
  min-width: 0;
  align-items: center;
}

.pane-back-link {
  display: grid;
  width: 30px;
  height: 30px;
  margin: auto 7px auto 2px;
  flex: 0 0 30px;
  place-items: center;
  border: 1px solid #e1e5e9;
  border-radius: 6px;
  color: #4f5967;
  background: #fff;
}

.pane-back-link:hover {
  border-color: #c7ccd3;
  color: #202630;
  background: #f8f9fa;
}

.pane-back-link svg {
  width: 16px;
  height: 16px;
}

.difficulty-pill {
  flex: 0 0 auto;
  padding: 3px 7px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 700;
}

.difficulty-pill.easy { color: #008e7e; background: #e8f8f5; }
.difficulty-pill.medium { color: #c77900; background: #fff4df; }
.difficulty-pill.hard { color: #df3935; background: #fff0f0; }

.split-workspace {
  display: grid;
  min-height: 0;
  flex: 1;
  grid-template-columns:
    minmax(0, var(--split-left-weight, 46fr))
    8px
    minmax(0, var(--split-right-weight, 54fr));
  background: var(--cl-border);
}

.split-workspace.dragging {
  cursor: col-resize;
}

.problem-pane,
.solution-pane {
  min-width: 0;
  min-height: 0;
  background: var(--cl-surface);
}

.problem-pane {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.pane-scroll {
  min-height: 0;
  flex: 1 1 auto;
  padding: 28px clamp(24px, 3vw, 42px) 52px;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-color: #cbd1d9 transparent;
  scrollbar-width: thin;
}

.history-tab-pane.has-selected-submission {
  padding-top: 0;
}

.detail-tab-pane {
  min-height: 100%;
}

.pane-scroll.solution-tab-pane {
  padding-top: 0;
}

.solution-tab-pane .learning-zone {
  margin-top: 0;
}

.detail-pane-heading {
  padding-bottom: 22px;
  border-bottom: 1px solid var(--cl-border);
}

.detail-pane-heading > span {
  color: #1788e8;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.08em;
}

.detail-pane-heading h2 {
  margin: 7px 0 7px;
  color: #1d232c;
  font-size: clamp(21px, 1.8vw, 26px);
  font-weight: 720;
  letter-spacing: -0.02em;
  line-height: 1.3;
}

.detail-pane-heading p {
  margin: 0;
  color: #76808c;
  font-size: 12px;
  line-height: 1.65;
}

.history-pane-heading {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 18px;
}

.history-all-link {
  display: inline-flex;
  flex: 0 0 auto;
  align-items: center;
  gap: 4px;
  color: #1688e8;
  font-size: 12px;
  font-weight: 600;
}

.submission-history-loading {
  display: grid;
  margin-top: 18px;
  gap: 7px;
}

.submission-history-loading span {
  display: block;
  height: 56px;
  border-radius: 6px;
  background: #f3f5f7;
}

.submission-history-list {
  display: grid;
  margin-top: 18px;
  gap: 7px;
}

.submission-history-row {
  display: grid;
  width: 100%;
  min-height: 58px;
  padding: 0 12px;
  grid-template-columns: 88px minmax(0, 1fr) auto 88px 12px;
  align-items: center;
  gap: 10px;
  border-radius: 6px;
  border: 0;
  color: #30363d;
  background: #f7f8fa;
  cursor: pointer;
  font: inherit;
  text-align: left;
  transition: background-color 0.16s ease;
}

.submission-history-row:hover {
  background: #eef4fb;
}

.submission-status {
  font-size: 13px;
  font-weight: 750;
}

.submission-status.accepted { color: #13966f; }
.submission-status.failed { color: #e04743; }
.submission-status.pending { color: #d78a16; }

.submission-history-row > div {
  display: grid;
  min-width: 0;
  gap: 2px;
}

.submission-history-row strong {
  overflow: hidden;
  color: #272d35;
  font-size: 13px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.submission-history-row div span,
.submission-language,
.submission-history-row time {
  color: #8b939e;
  font-size: 11px;
  white-space: nowrap;
}

.submission-history-row time {
  text-align: right;
}

.submission-history-row > b {
  color: #9aa2ad;
  font-size: 20px;
  font-weight: 400;
  line-height: 1;
}

.submission-history-state {
  display: grid;
  min-height: 250px;
  place-items: center;
  align-content: center;
  gap: 7px;
  text-align: center;
}

.submission-history-state strong {
  color: #343a42;
  font-size: 14px;
}

.submission-history-state p {
  max-width: 320px;
  margin: 0;
  color: #858e99;
  font-size: 12px;
  line-height: 1.6;
}

.submission-history-state button {
  height: 30px;
  margin-top: 5px;
  padding: 0 12px;
  border: 1px solid #d9dfe6;
  border-radius: 6px;
  color: #4e5865;
  background: #fff;
  cursor: pointer;
  font-size: 12px;
}

.submission-inline-detail {
  margin-top: 18px;
}

.submission-history-back {
  display: inline-flex;
  height: 32px;
  padding: 0 9px;
  margin-bottom: 12px;
  align-items: center;
  gap: 5px;
  border: 0;
  border-radius: 6px;
  color: #667381;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
}

.submission-history-back:hover {
  color: #252c34;
  background: #f1f3f5;
}

.statement-head {
  padding-bottom: 18px;
}

.statement-title-line {
  display: flex;
  margin-bottom: 12px;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
}

.statement-head h2 {
  margin: 0;
  color: #1d232c;
  font-size: clamp(22px, 2vw, 29px);
  font-weight: 720;
  letter-spacing: -0.025em;
  line-height: 1.25;
}

.statement-title-line .difficulty-pill {
  padding: 4px 8px;
  border-radius: 999px;
  font-size: 11px;
}

.problem-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  color: #697383;
  font-size: 11px;
}

.problem-meta span {
  padding: 3px 7px;
  border-radius: 4px;
  background: #f3f5f7;
}

.problem-tags {
  display: flex;
  margin-top: 11px;
  flex-wrap: wrap;
  gap: 6px;
}

.problem-tags span {
  padding: 3px 8px;
  border: 0;
  border-radius: 5px;
  color: #5f6b76;
  background: #eff1f3;
  font-size: 11px;
}

.statement-body {
  display: grid;
  gap: 26px;
  padding-top: 24px;
}

.statement-section h3 {
  margin: 0 0 10px;
  color: #252c36;
  font-size: 14px;
  font-weight: 700;
}

.rich-text {
  color: #343434;
  font-size: 14px;
  line-height: 1.82;
  white-space: pre-wrap;
  word-break: break-word;
}

.io-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.io-card {
  padding: 15px 16px;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
  background: #fafafa;
}

.io-card h3 {
  margin-bottom: 7px;
  font-size: 12px;
}

.section-heading {
  display: flex;
  margin-bottom: 10px;
  align-items: baseline;
  justify-content: space-between;
  gap: 14px;
}

.section-heading h3 {
  margin: 0;
}

.section-heading > span {
  color: #87909d;
  font-size: 11px;
}

.sample-grid,
.testcase-content {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.sample-grid label,
.testcase-content label {
  display: block;
  margin-bottom: 5px;
  color: #7d8694;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.06em;
  text-transform: uppercase;
}

.sample-grid pre,
.testcase-content pre {
  min-height: 70px;
  max-height: 240px;
  margin: 0;
  padding: 12px 13px;
  overflow: auto;
  border: 1px solid #e7eaee;
  border-radius: 6px;
  color: #35404e;
  background: #f7f8fa;
  font: 12px/1.65 var(--cl-font-mono);
  white-space: pre-wrap;
  word-break: break-word;
}

.complexity-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.complexity-card {
  display: flex;
  min-height: 54px;
  padding: 12px 16px;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border: 1px solid #dfe6ee;
  border-radius: 7px;
  background: #f7f9fc;
}

.complexity-card span {
  color: #6f7a88;
  font-size: 12px;
  font-weight: 650;
}

.complexity-card strong {
  color: #243243;
  font-size: 14px;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.testcase-list {
  overflow: hidden;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
}

.testcase-item + .testcase-item {
  border-top: 1px solid var(--cl-border);
}

.testcase-toggle {
  display: grid;
  width: 100%;
  min-height: 46px;
  padding: 0 13px;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: center;
  gap: 12px;
  border: 0;
  color: #3e4754;
  background: #fff;
  cursor: pointer;
  text-align: left;
}

.testcase-toggle:hover {
  background: #fafbfc;
}

.testcase-title {
  font-size: 12px;
  font-weight: 650;
}

.testcase-toggle svg {
  width: 17px;
  height: 17px;
  justify-self: end;
  color: #8a93a0;
  transition: transform 0.16s ease;
}

.testcase-toggle[aria-expanded='true'] svg {
  transform: rotate(180deg);
}

.testcase-content {
  padding: 0 13px 13px;
}

.testcase-content pre {
  max-height: 300px;
}

.hint-accordion {
  border-top: 1px solid #e7eaee;
}

.hint-item {
  border-bottom: 1px solid #e7eaee;
}

.hint-item-toggle {
  display: grid;
  width: 100%;
  padding: 14px 2px 12px;
  align-items: center;
  gap: 12px;
  grid-template-columns: 24px minmax(0, 1fr) 22px;
  border: 0;
  color: #2f3742;
  background: transparent;
  cursor: pointer;
  text-align: left;
}

.hint-item-toggle:hover {
  color: #1f5f9e;
}

.hint-bulb {
  width: 19px;
  height: 19px;
  color: #2f3742;
}

.hint-item-title {
  font-size: 15px;
  font-weight: 650;
}

.hint-chevron {
  width: 18px;
  height: 18px;
  justify-self: end;
  color: #8e97a5;
  transition: transform 0.16s ease;
}

.hint-item.expanded .hint-chevron {
  transform: rotate(180deg);
}

.hint-item-content {
  padding: 0 24px 16px 36px;
  color: #3d4652;
  font-size: 13px;
  line-height: 1.8;
  white-space: pre-wrap;
}

.learning-zone {
  display: grid;
  margin-top: 28px;
  gap: 16px;
}

.solution-pane {
  display: flex;
  flex-direction: column;
  overflow: hidden;
}

.code-pane-header {
  display: flex;
  height: 44px;
  min-height: 0;
  padding: 0 14px;
  flex: 0 1 44px;
  align-items: center;
  justify-content: space-between;
  gap: 14px;
  overflow: hidden;
  border-bottom: 1px solid #e5e8ec;
  background: #fff;
}

.code-pane-header > div {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #242b33;
}

.code-pane-header svg {
  width: 19px;
  height: 19px;
  color: #2c9b68;
}

.code-pane-header strong {
  font-size: 13px;
  font-weight: 700;
}

.code-save-state {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  color: #89929d;
  font-size: 11px;
  white-space: nowrap;
}

.code-save-state i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #22a879;
}

.pane-splitter {
  position: relative;
  z-index: 4;
  display: grid;
  width: 8px;
  place-items: center;
  background: #eef0f3;
  cursor: col-resize;
  touch-action: none;
}

.pane-splitter span {
  width: 2px;
  height: 34px;
  border-radius: 2px;
  background: #c8ced6;
  transition: height 0.16s ease, background 0.16s ease;
}

.pane-splitter:hover span,
.pane-splitter:focus-visible span,
.dragging .pane-splitter span {
  height: 52px;
  background: var(--cl-action);
}

.editor-toolbar {
  display: flex;
  min-height: 0;
  flex: 0 1 50px;
  padding: 0 14px 0 16px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  overflow: hidden;
  border-bottom: 1px solid var(--cl-border);
  background: #f7f8fa;
}

.language-picker {
  gap: 9px;
}

.toolbar-label {
  color: #7c8593;
  font-size: 11px;
  font-weight: 650;
}

.lang {
  width: 132px;
}

.editor-actions {
  gap: 8px;
}

.plain-action {
  height: 32px;
  padding: 0 9px;
  border: 0;
  border-radius: 5px;
  color: #677181;
  background: transparent;
  font-size: 12px;
  cursor: pointer;
}

.plain-action:hover:not(:disabled) {
  color: #303945;
  background: #eef0f3;
}

.plain-action:disabled {
  cursor: default;
  opacity: 0.45;
}

.submit-button {
  min-width: 72px;
}

.submit-button.el-button--primary {
  border-color: #2cbb5d;
  background: #2cbb5d;
}

.submit-button.el-button--primary:hover {
  border-color: #25a650;
  background: #25a650;
}

.editor-stage {
  display: flex;
  min-height: 0;
  flex: 1 1 0;
  flex-direction: column;
  overflow: hidden;
  background: #fff;
}

.editor-stage :deep(.code-editor) {
  min-height: 0;
  flex: 1;
  border: 0;
  border-radius: 0;
}

.editor-stage :deep(.cm-editor) {
  height: 100%;
}

.editor-statusbar {
  display: flex;
  flex: 0 0 28px;
  padding: 0 14px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-top: 1px solid #edf0f3;
  color: #8a93a0;
  background: #fafbfc;
  font-size: 10px;
}

.editor-mode {
  flex: 0 0 auto;
}

.result-dock {
  flex: 0 0 var(--result-ratio, 36%);
  min-height: 150px;
  overflow-y: auto;
  background: #f8f9fb;
  overscroll-behavior: contain;
  scrollbar-color: #cbd1d9 transparent;
  scrollbar-width: thin;
}

.solution-pane.result-expanded .result-dock {
  min-height: 0;
  flex: 1 1 auto;
}

.solution-pane.result-expanded .result-splitter {
  border-top: 0;
}

.result-splitter {
  position: relative;
  z-index: 5;
  display: grid;
  height: 8px;
  flex: 0 0 8px;
  place-items: center;
  border-top: 1px solid #d7dce2;
  border-bottom: 1px solid #d7dce2;
  background: #eef0f3;
  cursor: row-resize;
  touch-action: none;
  user-select: none;
}

.result-splitter span {
  width: 36px;
  height: 2px;
  border-radius: 2px;
  background: #bcc3cc;
  transition: width 0.16s ease, background-color 0.16s ease;
}

.result-splitter:hover span,
.result-splitter:focus-visible span,
.result-resizing .result-splitter span {
  width: 52px;
  background: var(--cl-action);
}

.solution-pane.result-resizing {
  cursor: row-resize;
}

.unsupported-editor {
  display: grid;
  min-height: 360px;
  padding: 40px;
  place-items: center;
  align-content: center;
  text-align: center;
}

.unsupported-mark {
  display: grid;
  width: 48px;
  height: 48px;
  margin-bottom: 14px;
  place-items: center;
  border-radius: 10px;
  color: #8d5a24;
  background: var(--cl-accent-soft);
  font: 700 16px Georgia, serif;
}

.unsupported-editor strong {
  font-size: 15px;
}

.unsupported-editor p {
  margin: 7px 0 0;
  color: var(--cl-text-secondary);
  font-size: 13px;
}

.workspace-loading {
  height: 100%;
  background: #fff;
}

.loading-toolbar {
  display: flex;
  height: 48px;
  padding: 0 20px;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--cl-border);
}

.loading-toolbar span {
  width: 160px;
  height: 12px;
}

.loading-toolbar span:last-child {
  width: 80px;
}

.loading-panes {
  display: grid;
  height: calc(100% - 48px);
  grid-template-columns: 46% 54%;
}

.loading-statement,
.loading-editor {
  display: flex;
  padding: 38px;
  align-content: flex-start;
  flex-wrap: wrap;
  gap: 14px;
}

.loading-editor {
  border-left: 1px solid var(--cl-border);
  background: #fafbfc;
}

.loading-statement span,
.loading-editor span {
  display: block;
  height: 12px;
}

.loading-statement .wide { width: 55%; height: 22px; }
.loading-statement .medium { width: 32%; }
.loading-statement .line { width: 100%; height: 11px; }
.loading-statement .line.short { width: 68%; }
.loading-editor .code { width: 76%; height: 11px; }
.loading-editor .code.short { width: 42%; margin-left: 28px; }

.workspace-empty {
  height: 100%;
  border: 0;
  border-radius: 0;
}

@media (max-width: 979px) {
  .problem-workspace,
  .workspace-loading {
    height: auto;
    min-height: calc(100dvh - var(--cl-header-height));
  }

  .problem-pane-tabs {
    position: sticky;
    z-index: 11;
    top: var(--cl-header-height);
  }

  .split-workspace,
  .loading-panes {
    display: block;
  }

  .pane-splitter {
    display: none;
  }

  .problem-pane {
    overflow: visible;
  }

  .pane-scroll {
    flex: none;
    height: auto;
    overflow: visible;
  }

  .solution-pane {
    min-height: 620px;
    border-top: 8px solid #eef0f3;
  }

  .editor-stage {
    min-height: 430px;
  }

  .result-dock {
    flex-basis: auto;
    min-height: 0;
    max-height: none;
  }

  .result-splitter {
    display: none;
  }

  .loading-statement,
  .loading-editor {
    min-height: 360px;
  }

  .loading-editor {
    border-top: 8px solid #eef0f3;
    border-left: 0;
  }
}

@media (max-width: 680px) {
  .detail-tab-list {
    padding: 0 3px;
  }

  .detail-tab-list button {
    padding: 0 8px;
    gap: 5px;
    font-size: 12px;
  }

  .detail-tab-list button svg {
    width: 17px;
    height: 17px;
  }

  .difficulty-pill {
    font-size: 10px;
  }

  .history-pane-heading {
    align-items: flex-start;
    flex-direction: column;
    gap: 10px;
  }

  .submission-history-row {
    padding: 0 10px;
    grid-template-columns: 68px minmax(0, 1fr) 68px 10px;
    gap: 6px;
  }

  .submission-language {
    display: none;
  }

  .pane-scroll {
    padding: 22px 16px 38px;
  }

  .io-grid,
  .sample-grid,
  .complexity-grid,
  .testcase-content {
    grid-template-columns: 1fr;
  }

  .section-heading {
    align-items: flex-start;
    flex-direction: column;
    gap: 3px;
  }

  .testcase-toggle {
    grid-template-columns: 1fr auto;
    padding-top: 10px;
    padding-bottom: 10px;
  }

  .testcase-toggle svg {
    grid-column: 2;
    grid-row: 1 / span 2;
  }

  .editor-toolbar {
    padding: 0 10px;
  }

  .toolbar-label,
  .plain-action {
    display: none;
  }

  .lang {
    width: 112px;
  }

  .editor-statusbar span:first-child {
    overflow: hidden;
    text-overflow: ellipsis;
    white-space: nowrap;
  }
}
</style>
