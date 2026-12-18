<template>
  <el-card v-loading="loading" class="answer-module" shadow="never">
    <template #header>
      <div class="module-head">
        <div>
          <h3>参考答案</h3>
          <span class="subtitle">满足条件后可查看完整答案</span>
        </div>
        <el-tag v-if="access.unlocked" type="success">完整答案已解锁</el-tag>
        <el-tag v-else type="info">未解锁</el-tag>
      </div>
    </template>

    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />

    <div v-else-if="!access.unlocked" class="locked">
      <div class="lock-mark">锁</div>
      <div>
        <strong>先把提示用起来</strong>
        <p>两次有效未通过且至少一次运行成功，或通过本题后开放答案。</p>
      </div>
    </div>

    <div v-else class="unlocked">
      <div>
        <strong>参考答案已开放</strong>
        <p>已完成 {{ access.failedAttempts }} 次有效未通过尝试。</p>
      </div>
      <el-button type="primary" :loading="answerLoading" @click="openAnswer">查看参考答案</el-button>
    </div>

    <el-dialog
      v-model="dialogVisible"
      class="answer-dialog"
      width="min(1180px, 94vw)"
      top="4vh"
      destroy-on-close
      append-to-body
    >
      <template #header>
        <div class="dialog-title">
          <div>
            <span class="eyebrow">参考答案</span>
            <h2>{{ problemTitle || '参考答案' }}</h2>
          </div>
          <el-tag type="success" effect="plain">已解锁</el-tag>
        </div>
      </template>

      <div v-if="answer" class="answer-layout">
        <section class="explanation">
          <div class="section-label">解题思路与复杂度</div>
          <div class="explanation-text">{{ answer.content }}</div>
        </section>

        <section class="code-section">
          <el-tabs v-model="selectedLanguage" class="language-tabs">
            <el-tab-pane v-for="item in languages" :key="item.value" :label="item.label" :name="item.value" />
          </el-tabs>
          <div class="code-toolbar">
            <span>{{ languageLabel(selectedLanguage) }} 完整代码</span>
            <el-button size="small" :disabled="!currentCode" @click="copyCode">复制代码</el-button>
          </div>
          <pre v-if="currentCode" class="code-view"><code>{{ currentCode }}</code></pre>
          <el-empty
            v-else
            class="code-missing"
            :image-size="72"
            description="该语言暂无参考答案"
          />
        </section>
      </div>
    </el-dialog>
  </el-card>
</template>

<script setup>
import { computed, reactive, ref, watch } from 'vue'
import { getAnswerAccess, getReferenceAnswer } from '../api/answer'
import { JUDGE_LANGUAGES, languageLabel } from '../utils/problem'

const props = defineProps({
  problemId: { type: [Number, String], required: true },
  problemTitle: { type: String, default: '' },
  preferredLanguage: { type: String, default: 'cpp' },
  learning: { type: Object, default: null },
  autoLoad: { type: Boolean, default: true },
})

const loading = ref(false)
const answerLoading = ref(false)
const answer = ref(null)
const error = ref('')
const dialogVisible = ref(false)
const selectedLanguage = ref('cpp')
const languages = JUDGE_LANGUAGES
const localAccess = reactive({ unlocked: false, submissionCount: 0, failedAttempts: 0 })
let accessRequest = 0

const currentCode = computed(() => answer.value?.solutions?.[selectedLanguage.value] || '')
const access = computed(() => props.learning ? {
  unlocked: Boolean(props.learning.referenceUnlocked),
  submissionCount: props.learning.totalAttempts ?? 0,
  failedAttempts: props.learning.failedAttempts ?? 0,
} : localAccess)

async function loadAccess(resetAnswer = true) {
  const currentRequest = ++accessRequest
  loading.value = true
  error.value = ''
  if (resetAnswer) answer.value = null
  try {
    const result = await getAnswerAccess(props.problemId)
    if (currentRequest !== accessRequest) return
    localAccess.unlocked = Boolean(result.unlocked)
    localAccess.submissionCount = result.submissionCount ?? 0
    localAccess.failedAttempts = result.failedAttempts ?? 0
  } catch (e) {
    if (currentRequest !== accessRequest) return
    localAccess.unlocked = false
    localAccess.submissionCount = 0
    localAccess.failedAttempts = 0
    error.value = e?.message || '参考答案状态加载失败'
  } finally {
    if (currentRequest === accessRequest) loading.value = false
  }
}

async function refreshAccess() {
  if (!props.autoLoad) return
  await loadAccess(false)
}

async function openAnswer() {
  error.value = ''
  answerLoading.value = true
  try {
    if (!answer.value) answer.value = await getReferenceAnswer(props.problemId)
    if (answer.value.solutions?.[props.preferredLanguage]) selectedLanguage.value = props.preferredLanguage
    dialogVisible.value = true
  } catch (e) {
    error.value = e?.message || '参考答案加载失败'
  } finally {
    answerLoading.value = false
  }
}

async function copyCode() {
  try {
    await navigator.clipboard.writeText(currentCode.value)
    ElMessage.success('代码已复制')
  } catch {
    ElMessage.error('复制失败，请手动选择代码')
  }
}

watch(() => props.problemId, () => {
  answer.value = null
  if (props.autoLoad) loadAccess(false)
}, { immediate: true })

defineExpose({ refreshAccess })
</script>

<style scoped>
.answer-module {
  margin-bottom: 0;
  overflow: hidden;
  border-radius: 8px;
}
.answer-module :deep(.el-card__header) {
  padding: 17px 18px;
  border-bottom-color: var(--cl-border);
  background: #fbfcfd;
}
.answer-module :deep(.el-card__body) {
  padding: 18px;
}
.module-head,
.unlocked,
.dialog-title,
.code-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
h3 {
  margin: 0 0 3px;
  font-size: 15px;
}
.subtitle,
.unlocked p {
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.unlocked p {
  margin-top: 4px;
}
.locked {
  display: flex;
  align-items: center;
  gap: 14px;
  padding: 16px;
  background: #f7f8fa;
  border: 1px dashed var(--cl-border-strong);
  border-radius: 7px;
}
.locked strong { display: block; margin-bottom: 3px; color: #343c47; font-size: 13px; }
.locked p {
  margin: 5px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.lock-mark {
  display: grid;
  flex: 0 0 38px;
  width: 38px;
  height: 38px;
  place-items: center;
  background: var(--el-fill-color);
  border-radius: 50%;
  color: var(--el-text-color-secondary);
  font-size: 13px;
  font-weight: 600;
}
.dialog-title {
  padding-right: 24px;
}
.dialog-title h2 {
  margin: 4px 0 0;
  font-size: 20px;
}
.eyebrow {
  color: var(--el-color-primary);
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.08em;
}
.answer-layout {
  display: grid;
  gap: 18px;
}
.explanation {
  padding: 18px 20px;
  background: #fafbfc;
  border: 1px solid var(--cl-border);
  border-radius: 8px;
}
.section-label {
  margin-bottom: 10px;
  color: var(--el-text-color-secondary);
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.04em;
}
.explanation-text {
  white-space: pre-wrap;
  word-break: break-word;
  font-size: 14px;
  line-height: 1.8;
}
.code-section {
  min-width: 0;
  overflow: hidden;
  border: 1px solid var(--el-border-color);
  border-radius: 8px;
}
.language-tabs {
  padding: 0 16px;
  background: var(--el-fill-color-light);
}
.language-tabs :deep(.el-tabs__header) {
  margin: 0;
}
.code-toolbar {
  padding: 10px 14px;
  color: var(--el-text-color-secondary);
  background: var(--el-fill-color-lighter);
  border-top: 1px solid var(--el-border-color-lighter);
  border-bottom: 1px solid var(--el-border-color-lighter);
  font-size: 13px;
}
.code-view {
  min-height: 340px;
  max-height: 56vh;
  margin: 0;
  padding: 20px;
  overflow: auto;
  white-space: pre;
  tab-size: 4;
  background: #161b22;
  color: #e6edf3;
  font-family: ui-monospace, SFMono-Regular, Consolas, 'Liberation Mono', monospace;
  font-size: 14px;
  line-height: 1.7;
}
.code-view code {
  font: inherit;
}
.code-missing {
  min-height: 340px;
  padding: 24px;
  background: var(--el-fill-color-lighter);
}

@media (max-width: 720px) {
  .module-head,
  .unlocked {
    align-items: flex-start;
    flex-direction: column;
  }
  .code-view {
    min-height: 280px;
    padding: 14px;
    font-size: 13px;
  }
}
</style>
