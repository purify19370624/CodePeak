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
    <header class="workspace-toolbar">
      <div class="toolbar-identity">
        <router-link class="back-link" to="/" aria-label="返回题库">
          <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
            <path d="m14 6-6 6 6 6" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </router-link>
        <strong class="toolbar-title">{{ problem.title }}</strong>
        <span class="difficulty-pill" :class="difficultyTone">{{ difficultyOf(problem.difficulty).label }}</span>
      </div>
      <div class="toolbar-links">
        <span class="save-state">
          <i />
          草稿已保存
        </span>
        <router-link :to="{ name: 'submission-history', query: { problemId: problem.id } }" class="history-link">
          提交记录
          <svg viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <path d="M5 10h10m-4-4 4 4-4 4" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </router-link>
      </div>
    </header>

    <div
      ref="workspaceRef"
      class="split-workspace"
      :class="{ dragging: splitDragging, 'has-result': Boolean(latestSubmissionId) }"
      :style="{ '--split-ratio': splitRatio }"
    >
      <section class="problem-pane" aria-label="题目内容">
        <div class="pane-scroll">
          <header class="statement-head">
            <h2>{{ problem.title }}</h2>
            <div class="problem-meta">
              <span>{{ typeLabel(problem.type) }}</span>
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
                <span v-if="problem.timeComplexity || problem.spaceComplexity">
                  参考复杂度 {{ problem.timeComplexity || '未标注' }} · {{ problem.spaceComplexity || '未标注' }}
                </span>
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

            <section v-if="testCases.length" class="statement-section testcase-section">
              <div class="section-heading testcase-heading">
                <h3>测试点</h3>
                <span>共 {{ testCases.length }} 个，点击展开查看输入与期望输出</span>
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
                    <span class="testcase-size">输入 {{ (item.input || '').length }} 字符 · 输出 {{ (item.output || '').length }} 字符</span>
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

          <div class="learning-zone">
            <LearningCoachPanel
              ref="learningCoachPanel"
              :problem-id="problem.id"
              @loaded="learningOverview = $event"
              @retry="retryFromCoach"
            />

            <ReferenceAnswerPanel
              ref="referenceAnswerPanel"
              :problem-id="problem.id"
              :problem-title="problem.title"
              :preferred-language="language"
              :learning="learningOverview"
              :auto-load="false"
            />
          </div>
        </div>
      </section>

      <div
        class="pane-splitter"
        role="separator"
        aria-label="调整题目与编辑器的宽度"
        aria-orientation="vertical"
        :aria-valuemin="34"
        :aria-valuemax="58"
        :aria-valuenow="Math.round(splitRatio)"
        tabindex="0"
        @pointerdown="startSplitDrag"
        @keydown="onSplitterKeydown"
        @dblclick="resetSplit"
      >
        <span />
      </div>

      <section class="solution-pane" aria-label="代码与判题">
        <template v-if="problem.type === 'PROGRAMMING'">
          <div class="editor-toolbar">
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

          <div ref="editorCard" class="editor-stage">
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

        <div v-else class="unsupported-editor">
          <div class="unsupported-mark">Aa</div>
          <strong>该题型暂不支持在线作答</strong>
          <p>可以在左侧查看题目、示例和测试点。</p>
        </div>

        <div v-if="latestSubmissionId" ref="inlineResultHost" class="result-dock">
          <InlineJudgeResult :submission-id="latestSubmissionId" @resolved="onJudgeResolved" />
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, defineAsyncComponent, nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { getProblem, listProblemTestCases } from '../../api/problem'
import { submitJudge } from '../../api/judge'
import InlineJudgeResult from '../../components/InlineJudgeResult.vue'
import LearningCoachPanel from '../../components/LearningCoachPanel.vue'
import ReferenceAnswerPanel from '../../components/ReferenceAnswerPanel.vue'
import { DEFAULT_CODE_TEMPLATES, JUDGE_LANGUAGES, difficultyOf, stripGeneratedHarness, typeLabel } from '../../utils/problem'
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
const learningCoachPanel = ref(null)
const learningOverview = ref(null)
const editorCard = ref(null)
const workspaceRef = ref(null)
const testCases = ref([])
const expandedTestCases = ref([])
const splitRatio = ref(46)
const splitDragging = ref(false)
let dragBounds = null
let draftTimer = null
let draftStorageKey = ''
let problemRequest = 0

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

async function onJudgeResolved() {
  await learningCoachPanel.value?.refresh()
}

function retryFromCoach() {
  editorCard.value?.querySelector('.cm-content')?.focus()
  ElMessage.info('已定位到代码编辑器，修改后重新提交')
}

function toggleTestCase(number) {
  const index = expandedTestCases.value.indexOf(number)
  if (index >= 0) expandedTestCases.value.splice(index, 1)
  else expandedTestCases.value.push(number)
}

function clampSplit(value) {
  return Math.min(58, Math.max(34, value))
}

function applySplit(value) {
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
  window.addEventListener('pointermove', onSplitPointerMove)
  window.addEventListener('pointerup', stopSplitDrag)
  window.addEventListener('pointercancel', stopSplitDrag)
  document.body.style.userSelect = 'none'
}

function onSplitPointerMove(event) {
  if (!splitDragging.value || !dragBounds) return
  const ratio = ((event.clientX - dragBounds.left) / dragBounds.width) * 100
  applySplit(ratio)
}

function stopSplitDrag() {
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

async function loadProblem(id) {
  const currentRequest = ++problemRequest
  loading.value = true
  if (!problem.value || String(problem.value.id) !== String(id)) problem.value = null
  testCases.value = []
  expandedTestCases.value = []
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

watch(() => route.params.id, (id) => {
  void loadProblem(id)
}, { immediate: true })

onMounted(() => {
  try {
    const savedSplit = Number(localStorage.getItem('codeleap:workspace-split'))
    if (Number.isFinite(savedSplit) && savedSplit > 0) splitRatio.value = clampSplit(savedSplit)
  } catch {
    splitRatio.value = 46
  }
})

onUnmounted(() => {
  clearTimeout(draftTimer)
  stopSplitDrag()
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

.workspace-toolbar {
  display: flex;
  flex: 0 0 48px;
  padding: 0 18px;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  border-bottom: 1px solid var(--cl-border);
  background: #fff;
}

.toolbar-identity,
.toolbar-links,
.language-picker,
.editor-actions {
  display: flex;
  min-width: 0;
  align-items: center;
}

.toolbar-identity {
  gap: 10px;
}

.back-link {
  display: grid;
  flex: 0 0 30px;
  width: 30px;
  height: 30px;
  place-items: center;
  border: 1px solid var(--cl-border);
  border-radius: 6px;
  color: #586273;
}

.back-link:hover {
  border-color: #c7ccd3;
  color: #202630;
  background: #f8f9fa;
}

.back-link svg {
  width: 17px;
  height: 17px;
}

.toolbar-title {
  overflow: hidden;
  color: #262d37;
  font-size: 14px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.difficulty-pill {
  flex: 0 0 auto;
  padding: 3px 7px;
  border-radius: 4px;
  font-size: 11px;
  font-weight: 700;
}

.difficulty-pill.easy { color: #147453; background: #eaf8f2; }
.difficulty-pill.medium { color: #9b5b10; background: #fff4df; }
.difficulty-pill.hard { color: #b93838; background: #fff0f0; }

.toolbar-links {
  flex: 0 0 auto;
  gap: 16px;
}

.save-state {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #788291;
  font-size: 11px;
}

.save-state i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: #2b9b73;
}

.history-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: #4f5968;
  font-size: 12px;
  font-weight: 600;
}

.history-link:hover {
  color: var(--cl-accent-dark);
}

.history-link svg {
  width: 15px;
  height: 15px;
}

.split-workspace {
  display: grid;
  min-height: 0;
  flex: 1;
  grid-template-columns:
    minmax(320px, calc(var(--split-ratio) * 1% - 4px))
    8px
    minmax(380px, 1fr);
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
  overflow: hidden;
}

.pane-scroll {
  height: 100%;
  padding: 28px clamp(24px, 3vw, 42px) 52px;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-color: #cbd1d9 transparent;
  scrollbar-width: thin;
}

.statement-head {
  padding-bottom: 24px;
  border-bottom: 1px solid var(--cl-border);
}

.statement-head h2 {
  margin: 0 0 10px;
  color: #1d232c;
  font-size: clamp(22px, 2vw, 28px);
  font-weight: 720;
  letter-spacing: -0.028em;
  line-height: 1.25;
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
  border: 1px solid #ece1d7;
  border-radius: 999px;
  color: #82532b;
  background: #fff9f3;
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
  color: #3f4855;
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
  background: #fafbfc;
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
  grid-template-columns: minmax(92px, auto) 1fr auto;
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

.testcase-size {
  color: #8a93a0;
  font-size: 11px;
}

.testcase-toggle svg {
  width: 17px;
  height: 17px;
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
  background: var(--cl-accent);
}

.editor-toolbar {
  display: flex;
  flex: 0 0 50px;
  padding: 0 14px 0 16px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-bottom: 1px solid var(--cl-border);
  background: #f9fafb;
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

.editor-stage {
  display: flex;
  min-height: 180px;
  flex: 1;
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
  flex: 0 0 min(43%, 330px);
  min-height: 210px;
  overflow-y: auto;
  border-top: 1px solid #cfd5dd;
  background: #f8f9fb;
  overscroll-behavior: contain;
  scrollbar-color: #cbd1d9 transparent;
  scrollbar-width: thin;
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

@media (max-width: 1120px) {
  .save-state {
    display: none;
  }

  .split-workspace {
    grid-template-columns: minmax(300px, calc(var(--split-ratio) * 1% - 4px)) 8px minmax(350px, 1fr);
  }
}

@media (max-width: 979px) {
  .problem-workspace,
  .workspace-loading {
    height: auto;
    min-height: calc(100dvh - var(--cl-header-height));
  }

  .workspace-toolbar {
    position: sticky;
    z-index: 10;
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
    max-height: none;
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
  .workspace-toolbar {
    padding: 0 12px;
  }

  .difficulty-pill {
    display: none;
  }

  .toolbar-links {
    gap: 8px;
  }

  .pane-scroll {
    padding: 22px 16px 38px;
  }

  .io-grid,
  .sample-grid,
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

  .testcase-size {
    grid-column: 1;
    grid-row: 2;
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
