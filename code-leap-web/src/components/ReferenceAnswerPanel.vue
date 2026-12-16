<template>
  <el-card v-loading="loading" class="answer-module" shadow="never">
    <template #header>
      <div class="module-head">
        <div>
          <h3>参考答案</h3>
          <span class="subtitle">提交一次后解锁，可按当前编程语言查看完整思路和代码</span>
        </div>
        <el-tag v-if="access.unlocked" type="success">已解锁</el-tag>
        <el-tag v-else type="info">未解锁</el-tag>
      </div>
    </template>

    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />

    <div v-else-if="!access.unlocked" class="locked">
      <div class="lock-mark">锁</div>
      <div>
        <strong>提交一次后解锁</strong>
        <p>提交本题任意一份代码后，即可查看思路说明和五种语言的完整参考答案。</p>
      </div>
    </div>

    <div v-else class="unlocked">
      <div>
        <strong>答案学习区已开放</strong>
        <p>你已提交本题 {{ access.submissionCount }} 次。答案提供宽屏阅读、语言切换和一键复制。</p>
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
            <h2>{{ problemTitle || '答案学习区' }}</h2>
          </div>
          <el-tag type="success" effect="plain">已通过提交解锁</el-tag>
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
            description="该语言参考答案尚未配置，请联系管理员补充"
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
})

const loading = ref(false)
const answerLoading = ref(false)
const answer = ref(null)
const error = ref('')
const dialogVisible = ref(false)
const selectedLanguage = ref('cpp')
const languages = JUDGE_LANGUAGES
const access = reactive({ unlocked: false, submissionCount: 0 })
let accessRequest = 0

const currentCode = computed(() => answer.value?.solutions?.[selectedLanguage.value] || '')

async function loadAccess(resetAnswer = true) {
  const currentRequest = ++accessRequest
  loading.value = true
  error.value = ''
  if (resetAnswer) answer.value = null
  try {
    const result = await getAnswerAccess(props.problemId)
    if (currentRequest !== accessRequest) return
    access.unlocked = Boolean(result.unlocked)
    access.submissionCount = result.submissionCount ?? 0
  } catch (e) {
    if (currentRequest !== accessRequest) return
    access.unlocked = false
    access.submissionCount = 0
    error.value = e?.message || '参考答案状态加载失败'
  } finally {
    if (currentRequest === accessRequest) loading.value = false
  }
}

async function refreshAccess() {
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

watch(() => props.problemId, () => loadAccess(true), { immediate: true })

defineExpose({ refreshAccess })
</script>

<style scoped>
.answer-module {
  margin-bottom: 16px;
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
  background: var(--el-fill-color-lighter);
  border: 1px dashed var(--el-border-color);
  border-radius: 6px;
}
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
  background: var(--el-fill-color-lighter);
  border: 1px solid var(--el-border-color-lighter);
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
