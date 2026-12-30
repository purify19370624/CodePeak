<template>
  <section class="ai-diagnosis-panel" aria-label="AI 诊断">
    <header class="ai-head">
      <div>
        <strong>AI 诊断</strong>
      </div>
      <button v-if="diagnosis && !['NONE', 'COMPLETED'].includes(diagnosis.status)" type="button" class="link-button" :disabled="diagnosisLoading" @click="loadDiagnosis">
        {{ diagnosisLoading ? '查询中…' : '刷新' }}
      </button>
    </header>

    <div v-if="diagnosisError" class="ai-alert">
      <strong>{{ diagnosisError }}</strong>
      <button type="button" class="link-button" @click="loadDiagnosis">重试</button>
    </div>
    <p v-else-if="!diagnosis" class="ai-muted">正在查询诊断状态…</p>

    <div v-else-if="diagnosis.status === 'NONE'" class="ai-start">
      <p>点击后才会读取当前题目、提交代码和判题信息，请模型分析可能的错误位置与修改方向。</p>
      <button type="button" class="primary-button" :disabled="diagnosisSubmitting" @click="startDiagnosis">
        {{ diagnosisSubmitting ? '正在创建任务…' : '开始 AI 分析' }}
      </button>
    </div>

    <div v-else-if="isActive(diagnosis.status)" class="ai-progress" role="status">
      <i aria-hidden="true" />
      <span>{{ diagnosis.status === 'RETRY_WAIT' ? '本次分析遇到临时问题，系统将自动重试。' : '正在结合题目与代码分析错误…' }}</span>
    </div>

    <div v-else-if="diagnosis.status === 'FAILED'" class="ai-failed">
      <div class="ai-alert"><strong>{{ diagnosis.message || '诊断暂时不可用' }}</strong></div>
      <button v-if="diagnosis.canRetry" type="button" class="primary-button" :disabled="diagnosisSubmitting" @click="startDiagnosis">
        {{ diagnosisSubmitting ? '正在重新创建…' : '重新分析' }}
      </button>
    </div>

    <template v-else-if="diagnosis.status === 'COMPLETED' && diagnosis.result">
      <div v-if="diagnosis.outdated" class="ai-outdated">
        <span>这条结果由旧版提示词生成，未遵循当前平台判题规则。</span>
        <button type="button" class="primary-button" :disabled="diagnosisSubmitting" @click="startDiagnosis">
          {{ diagnosisSubmitting ? '正在重新创建…' : '按新规则重新分析' }}
        </button>
      </div>
      <div class="ai-labels">
        <span class="ai-badge">{{ categoryLabel(diagnosis.result.primaryCategory) }}</span>
      </div>
      <h4>结论</h4>
      <p class="ai-summary">{{ diagnosis.result.summary }}</p>
      <h4>原因分析</h4>
      <p class="ai-copy">{{ diagnosis.result.analysis || diagnosis.result.likelyCause }}</p>

      <template v-if="diagnosis.result.evidence?.length">
        <h4>代码证据</h4>
        <ul class="ai-evidence-list">
          <li v-for="(item, index) in diagnosis.result.evidence" :key="index">
            <button type="button" :class="['ai-evidence', { active: activeEvidence === index }]" @click="focusEvidence(index)">
              <span>第 {{ item.lineStart }}{{ item.lineEnd !== item.lineStart ? `-${item.lineEnd}` : '' }} 行</span>
              <p>{{ item.explanation }}</p>
            </button>
          </li>
        </ul>
      </template>

      <h4>修改建议</h4>
      <ol class="ai-suggestions"><li v-for="(item, index) in diagnosis.result.suggestions" :key="index">{{ item }}</li></ol>
      <h4>带行号代码</h4>
      <AiDiagnosisCode ref="codeViewer" :code="code" :language="language" :evidence="diagnosis.result.evidence || []" />
    </template>
  </section>
</template>

<script setup>
import { nextTick, onMounted, onUnmounted, ref, watch } from 'vue'
import { getJudgeDiagnosis, triggerJudgeDiagnosis } from '../api/judge'
import AiDiagnosisCode from './AiDiagnosisCode.vue'

const props = defineProps({
  submissionId: { type: [Number, String], required: true },
  status: { type: String, default: '' },
  code: { type: String, default: '' },
  language: { type: String, default: '' },
})

const diagnosis = ref(null)
const diagnosisError = ref('')
const diagnosisLoading = ref(false)
const diagnosisSubmitting = ref(false)
const activeEvidence = ref(-1)
const codeViewer = ref(null)
let timer
let alive = true
let requestNo = 0

const eligibleStatuses = ['WA', 'TLE', 'MLE', 'OLE', 'RE', 'CE']
const categories = {
  SYNTAX_ERROR: '语法/编译错误', LOGIC_ERROR: '逻辑错误', BOUNDARY_ERROR: '边界错误',
  ALGORITHM_ERROR: '算法错误', PERFORMANCE_ERROR: '性能问题', INPUT_OUTPUT_ERROR: '输入输出错误',
}
const categoryLabel = (value) => categories[value] || value || '未分类'
const isActive = (status) => ['QUEUED', 'PROCESSING', 'RETRY_WAIT'].includes(status)

function clearTimer() {
  if (timer) clearTimeout(timer)
  timer = null
}

async function loadDiagnosis() {
  clearTimer()
  if (!alive || document.hidden || !eligibleStatuses.includes(props.status)) return
  const current = ++requestNo
  diagnosisLoading.value = true
  try {
    const value = await getJudgeDiagnosis(props.submissionId)
    if (!alive || current !== requestNo) return
    diagnosis.value = value
    diagnosisError.value = ''
    if (isActive(value.status)) timer = setTimeout(loadDiagnosis, value.status === 'QUEUED' ? 1500 : 3000)
  } catch {
    if (!alive || current !== requestNo) return
    diagnosisError.value = '暂时无法获取诊断状态'
    timer = setTimeout(loadDiagnosis, 5000)
  } finally {
    if (alive && current === requestNo) diagnosisLoading.value = false
  }
}

async function startDiagnosis() {
  if (diagnosisSubmitting.value || !eligibleStatuses.includes(props.status)) return
  clearTimer()
  diagnosisSubmitting.value = true
  diagnosisError.value = ''
  try {
    const value = await triggerJudgeDiagnosis(props.submissionId)
    diagnosis.value = value
    if (isActive(value.status)) timer = setTimeout(loadDiagnosis, 1500)
  } catch (error) {
    diagnosisError.value = error?.response?.data?.message || '无法启动 AI 分析，请稍后重试'
  } finally {
    diagnosisSubmitting.value = false
  }
}

async function focusEvidence(index) {
  activeEvidence.value = index
  await nextTick()
  codeViewer.value?.focusEvidence(index)
}

function onVisibilityChange() {
  if (document.hidden) clearTimer()
  else loadDiagnosis()
}

function reset() {
  clearTimer()
  requestNo++
  diagnosis.value = null
  diagnosisError.value = ''
  activeEvidence.value = -1
  loadDiagnosis()
}

watch(() => [props.submissionId, props.status], reset)
onMounted(() => {
  document.addEventListener('visibilitychange', onVisibilityChange)
  loadDiagnosis()
})
onUnmounted(() => {
  alive = false
  requestNo++
  clearTimer()
  document.removeEventListener('visibilitychange', onVisibilityChange)
})
</script>

<style scoped>
.ai-diagnosis-panel { margin-top: 12px; padding: 14px; border: 1px solid var(--el-border-color); border-radius: 8px; background: var(--el-bg-color); }
.ai-head, .ai-labels, .ai-progress, .ai-start { display: flex; align-items: center; gap: 10px; }
.ai-head { justify-content: space-between; }
.ai-head > div { display: grid; gap: 3px; }
.ai-head strong { font-size: 14px; }
.ai-muted { color: var(--el-text-color-secondary); font-size: 12px; }
.ai-start { justify-content: space-between; }
.ai-start p { margin: 0; line-height: 1.7; color: var(--el-text-color-regular); font-size: 13px; }
.primary-button, .link-button { border: 0; cursor: pointer; font: inherit; }
.primary-button { flex: 0 0 auto; padding: 8px 14px; border-radius: 6px; color: #fff; background: var(--el-color-primary); font-weight: 600; }
.primary-button:disabled { cursor: default; opacity: .55; }
.link-button { color: var(--el-color-primary); background: transparent; font-size: 12px; }
.ai-alert { display: flex; justify-content: space-between; gap: 10px; margin-top: 10px; padding: 9px 11px; border: 1px solid var(--el-color-warning-light-5); border-radius: 6px; color: var(--el-color-warning-dark-2); background: var(--el-color-warning-light-9); font-size: 13px; }
.ai-outdated { display: flex; margin-top: 12px; padding: 10px 12px; align-items: center; justify-content: space-between; gap: 12px; border: 1px solid var(--el-color-warning-light-5); border-radius: 6px; color: var(--el-color-warning-dark-2); background: var(--el-color-warning-light-9); font-size: 13px; }
.ai-progress { padding: 14px 0 2px; color: var(--el-text-color-regular); font-size: 13px; }
.ai-progress i { width: 14px; height: 14px; border: 2px solid var(--el-border-color); border-top-color: var(--el-color-primary); border-radius: 50%; animation: ai-spin .8s linear infinite; }
.ai-failed { display: grid; justify-items: start; }
.ai-labels { margin-top: 12px; }
.ai-badge { padding: 3px 9px; border-radius: 999px; color: var(--el-color-primary); background: var(--el-color-primary-light-9); font-size: 12px; font-weight: 600; }
h4 { margin: 18px 0 8px; }
.ai-summary { margin: 0; font-weight: 650; }
.ai-copy, .ai-suggestions { margin: 0; line-height: 1.8; white-space: pre-wrap; }
.ai-suggestions { padding-left: 20px; }
.ai-evidence-list { display: grid; gap: 7px; margin: 0; padding: 0; list-style: none; }
.ai-evidence { display: flex; width: 100%; padding: 8px 10px; align-items: flex-start; gap: 10px; border: 1px solid transparent; border-radius: 6px; color: inherit; background: transparent; text-align: left; cursor: pointer; }
.ai-evidence:hover, .ai-evidence.active { border-color: var(--el-border-color); background: var(--el-fill-color-light); }
.ai-evidence span { flex: 0 0 auto; color: var(--el-color-warning-dark-2); font-size: 12px; font-weight: 650; }
.ai-evidence p { margin: 0; line-height: 1.6; }
@keyframes ai-spin { to { transform: rotate(360deg); } }
@media (max-width: 720px) { .ai-start { align-items: flex-start; flex-direction: column; } }
</style>
