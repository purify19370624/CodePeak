<template>
  <div v-loading="loading" class="detail">
    <template v-if="problem">
      <div class="head">
        <h2>{{ problem.title }}</h2>
        <div class="meta">
          <el-tag :type="difficultyOf(problem.difficulty).type">{{ difficultyOf(problem.difficulty).label }}</el-tag>
          <el-tag type="info">{{ typeLabel(problem.type) }}</el-tag>
          <el-tag v-for="tag in problem.tags" :key="tag.id">{{ tag.name }}</el-tag>
          <span class="limit">
            时间限制 {{ problem.timeLimitMs }} ms · 内存限制 {{ problem.memoryLimitMb }} MB ·
            时间复杂度 {{ problem.timeComplexity || '未标注' }} · 空间复杂度 {{ problem.spaceComplexity || '未标注' }}
          </span>
        </div>
        <router-link :to="{ name: 'submission-history', query: { problemId: problem.id } }" class="history-link">
          查看本题提交记录
        </router-link>
      </div>

      <el-card class="block" shadow="never">
        <h3>题目描述</h3>
        <div class="text">{{ problem.description || '暂无描述' }}</div>
      </el-card>

      <el-row :gutter="16">
        <el-col :span="12">
          <el-card shadow="never">
            <h3>输入说明</h3>
            <div class="text">{{ problem.inputDesc || '无' }}</div>
          </el-card>
        </el-col>
        <el-col :span="12">
          <el-card shadow="never">
            <h3>输出说明</h3>
            <div class="text">{{ problem.outputDesc || '无' }}</div>
          </el-card>
        </el-col>
      </el-row>

      <el-card class="block" shadow="never">
        <h3>样例</h3>
        <el-row :gutter="16">
          <el-col :span="12">
            <h4>样例输入</h4>
            <pre class="sample">{{ problem.sampleInput || '（空）' }}</pre>
          </el-col>
          <el-col :span="12">
            <h4>样例输出</h4>
            <pre class="sample">{{ problem.sampleOutput || '（空）' }}</pre>
          </el-col>
        </el-row>
      </el-card>

      <el-card v-if="testCases.length" class="block" shadow="never">
        <template #header>
          <div class="testcase-head">
            <h3>测试点</h3>
            <span>共 {{ testCases.length }} 个，点击展开查看输入与期望输出</span>
          </div>
        </template>
        <el-collapse v-model="expandedTestCases">
          <el-collapse-item v-for="(item, index) in testCases" :key="item.id ?? index" :name="index + 1">
            <template #title>
              <span class="testcase-title">测试点 #{{ index + 1 }}</span>
              <span class="testcase-size">
                输入 {{ (item.input || '').length }} 字符 · 输出 {{ (item.output || '').length }} 字符
              </span>
            </template>
            <div v-if="expandedTestCases.includes(index + 1)" class="testcase-content">
              <div>
                <h4>输入</h4>
                <pre class="sample testcase-data">{{ item.input || '（空）' }}</pre>
              </div>
              <div>
                <h4>期望输出</h4>
                <pre class="sample testcase-data">{{ item.output || '（空）' }}</pre>
              </div>
            </div>
          </el-collapse-item>
        </el-collapse>
      </el-card>

      <ReferenceAnswerPanel
        ref="referenceAnswerPanel"
        :problem-id="problem.id"
        :problem-title="problem.title"
        :preferred-language="language"
      />

      <el-card v-if="problem.type === 'PROGRAMMING'" shadow="never">
        <template #header>
          <div class="editor-head">
            <span>代码编辑器</span>
            <el-select v-model="language" class="lang" @change="changeLanguage">
              <el-option v-for="item in languages" :key="item.value" :label="item.label" :value="item.value" />
            </el-select>
          </div>
        </template>
        <CodeEditor
          v-model="code"
          :language="activeLanguage"
          @change="queueDraftSave"
        />
        <div class="actions">
          <el-button type="primary" :loading="submitting" @click="submit">提交</el-button>
          <el-button :disabled="!hasDraft" @click="restoreTemplate">恢复模板</el-button>
          <span class="hint">{{ draftHint }}</span>
        </div>
      </el-card>
      <el-alert v-else :closable="false" type="info" title="该题型暂不支持在线作答" />
      <div v-if="latestSubmissionId" ref="inlineResultHost">
        <InlineJudgeResult :submission-id="latestSubmissionId" />
      </div>
    </template>
    <el-empty v-else-if="!loading" description="题目不存在" />
  </div>
</template>

<script setup>
import { computed, defineAsyncComponent, nextTick, onMounted, onUnmounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { getProblem, listProblemTestCases } from '../../api/problem'
import { submitJudge } from '../../api/judge'
import InlineJudgeResult from '../../components/InlineJudgeResult.vue'
import ReferenceAnswerPanel from '../../components/ReferenceAnswerPanel.vue'
import { JUDGE_LANGUAGES, difficultyOf, typeLabel } from '../../utils/problem'
import { useUserStore } from '../../stores/user'

const route = useRoute()
const userStore = useUserStore()
const loading = ref(true)
const problem = ref(null)
const language = ref('cpp')
const code = ref('')
const submitting = ref(false)
const languages = JUDGE_LANGUAGES
const CodeEditor = defineAsyncComponent(() => import('../../components/CodeEditor.vue'))
const drafts = ref({})
const activeLanguage = ref('cpp')
const latestSubmissionId = ref(null)
const inlineResultHost = ref(null)
const referenceAnswerPanel = ref(null)
const testCases = ref([])
const expandedTestCases = ref([])
let draftTimer = null
let draftStorageKey = ''

const hasDraft = computed(() => {
  if (!problem.value) return false
  return Object.prototype.hasOwnProperty.call(drafts.value, language.value)
})

const draftHint = computed(() => (hasDraft.value ? '当前语言草稿已保存在本机' : '提交后会在本页显示判题结果，无需离开题目'))

function templateFor(lang) {
  return problem.value?.templates?.find((item) => item.language === lang)?.code ?? ''
}

function loadDrafts() {
  try {
    const parsed = JSON.parse(localStorage.getItem(draftStorageKey) || '{}')
    drafts.value = parsed && typeof parsed === 'object' && !Array.isArray(parsed) ? parsed : {}
  } catch {
    drafts.value = {}
  }
}

function persistDrafts() {
  try {
    if (Object.keys(drafts.value).length === 0) localStorage.removeItem(draftStorageKey)
    else localStorage.setItem(draftStorageKey, JSON.stringify(drafts.value))
  } catch {
    // 存储不可用时保持当前编辑内容，不阻断作答。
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
    await ElMessageBox.confirm('恢复模板会删除当前语言的本地草稿。', '恢复模板', {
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
    const id = await submitJudge({
      problemId: problem.value.id,
      language: language.value,
      code: code.value,
    })
    latestSubmissionId.value = id
    await referenceAnswerPanel.value?.refreshAccess()
    await nextTick()
    inlineResultHost.value?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  } finally {
    submitting.value = false
  }
}

onMounted(async () => {
  try {
    const [detail, cases] = await Promise.all([
      getProblem(route.params.id),
      listProblemTestCases(route.params.id),
    ])
    problem.value = detail
    testCases.value = Array.isArray(cases) ? cases : []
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
  } finally {
    loading.value = false
  }
})

onUnmounted(() => clearTimeout(draftTimer))
</script>

<style scoped>
.detail {
  min-height: 200px;
}
.head {
  margin-bottom: 16px;
}
.meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}
.limit {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.history-link {
  display: inline-block;
  margin-top: 10px;
  color: var(--el-color-primary);
  font-size: 13px;
  text-decoration: none;
}
.block,
.el-row {
  margin-bottom: 16px;
}
h3 {
  margin: 0 0 8px;
  font-size: 15px;
}
h4 {
  margin: 0 0 6px;
  font-size: 13px;
  color: var(--el-text-color-secondary);
}
.text {
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.7;
}
.sample {
  margin: 0;
  padding: 10px;
  max-height: 240px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  background: var(--el-fill-color-light);
  border-radius: 4px;
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
}
.editor-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.lang {
  width: 140px;
}
.actions {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
}
.hint {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.testcase-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}
.testcase-head h3 {
  margin: 0;
}
.testcase-head span,
.testcase-size {
  color: var(--el-text-color-secondary);
  font-size: 12px;
}
.testcase-title {
  display: inline-block;
  min-width: 90px;
  font-weight: 600;
}
.testcase-content {
  display: grid;
  grid-template-columns: minmax(0, 1fr) minmax(0, 1fr);
  gap: 16px;
}
.testcase-data {
  max-height: 360px;
}
</style>
