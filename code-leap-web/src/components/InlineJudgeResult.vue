<template>
  <section class="inline-result" :class="statusKind">
    <header class="result-head">
      <div class="result-title">
        <span class="result-indicator" aria-hidden="true">
          <svg v-if="statusKind === 'accepted'" viewBox="0 0 20 20" fill="none">
            <path d="m5.5 10.2 2.8 2.8 6.2-6.2" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
          <svg v-else-if="statusKind === 'failed'" viewBox="0 0 20 20" fill="none">
            <path d="M10 5.5v5.2m0 3.3v.3" stroke="currentColor" stroke-width="1.9" stroke-linecap="round" />
          </svg>
          <i v-else />
        </span>
        <div>
          <h3>本次提交结果 <span>#{{ submissionId }}</span></h3>
          <p v-if="running">正在后台判题，结果会自动刷新；你可以留在本页继续修改代码。</p>
          <p v-else-if="judge">判题已完成，可以修改代码后直接再次提交。</p>
          <p v-else-if="loading">正在获取本次提交…</p>
        </div>
      </div>

      <div class="result-tools">
        <span v-if="judge" class="status-pill">
          <i />
          {{ judgeStatusOf(judge.status).label }}
        </span>
        <button class="refresh-button" type="button" :disabled="!judge || refreshing" @click="refreshNow">
          <svg :class="{ spinning: refreshing }" viewBox="0 0 20 20" fill="none" aria-hidden="true">
            <path d="M15.5 7.2A6 6 0 1 0 16 11M15.5 3.8v3.7h-3.7" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
          刷新
        </button>
      </div>
    </header>

    <div v-if="pollError" class="result-alert">
      <span>!</span>
      {{ pollError }}
    </div>

    <div v-if="loading && !judge" class="result-skeleton" aria-label="判题结果加载中">
      <span class="cl-skeleton heading" />
      <div>
        <span v-for="item in 3" :key="item" class="cl-skeleton metric" />
      </div>
      <span class="cl-skeleton line" />
    </div>

    <div v-else-if="judge" class="result-body">
      <div class="verdict-strip">
        <div class="verdict-primary">
          <span>判题结果</span>
          <strong>{{ judgeStatusOf(judge.status).label }}</strong>
          <small v-if="running">判题服务正在处理</small>
          <small v-else>{{ judge.cases?.length ?? 0 }} 个测试点已执行</small>
        </div>
        <dl class="metrics">
          <div>
            <dt>语言</dt>
            <dd>{{ languageLabel(judge.language) }}</dd>
          </div>
          <div>
            <dt>运行时间</dt>
            <dd class="mono">{{ judge.timeUsedMs ?? 0 }} ms</dd>
          </div>
          <div>
            <dt>内存占用</dt>
            <dd class="mono">{{ formatMemory(judge.memoryUsedKb) }}</dd>
          </div>
          <div>
            <dt>提交时间</dt>
            <dd>{{ formatJudgeTime(judge.createTime) }}</dd>
          </div>
        </dl>
      </div>

      <section v-if="judge.cases?.length" class="cases-panel">
        <div class="cases-heading">
          <strong>测试点结果</strong>
          <span>已执行 {{ judge.cases.length }} 个</span>
        </div>
        <div class="cases-table" role="table" aria-label="测试点结果">
          <div class="case-row case-header" role="row">
            <span>测试点</span>
            <span>结果</span>
            <span>耗时</span>
            <span>内存</span>
            <span>说明</span>
          </div>
          <div v-for="row in judge.cases" :key="row.caseNo" class="case-row" role="row">
            <span class="case-no mono">#{{ row.caseNo }}</span>
            <span class="case-status" :class="rowTone(row.status)">{{ judgeStatusOf(row.status).label }}</span>
            <span class="mono">{{ row.timeUsedMs ?? 0 }} ms</span>
            <span class="mono">{{ row.memoryUsedKb ?? 0 }} KB</span>
            <span class="case-message">{{ row.message || '-' }}</span>
          </div>
        </div>
      </section>

      <section v-if="running && !judge.cases?.length" class="running-state">
        <span class="running-bars" aria-hidden="true"><i /><i /><i /></span>
        <div>
          <strong>判题进行中</strong>
          <p>完成后测试点详情会显示在这里。</p>
        </div>
      </section>

      <div v-if="judge.errorMessage" class="error-panel">
        <strong>错误信息</strong>
        <pre>{{ judge.errorMessage }}</pre>
      </div>

      <details v-if="judge.code" class="code-details">
        <summary>
          <span>本次提交代码</span>
          <small>{{ languageLabel(judge.language) }}</small>
        </summary>
        <pre>{{ judge.code }}</pre>
      </details>
    </div>

    <div v-else-if="!pollError" class="result-empty">
      暂未获取到判题结果
    </div>
  </section>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { getJudge, waitForJudge } from '../api/judge'
import { formatJudgeTime, isJudgeRunning, judgeStatusOf } from '../utils/judge'
import { languageLabel } from '../utils/problem'

const props = defineProps({
  submissionId: { type: [Number, String], required: true },
})
const emit = defineEmits(['resolved'])

const judge = ref(null)
const loading = ref(true)
const refreshing = ref(false)
const pollError = ref('')
const running = computed(() => isJudgeRunning(judge.value?.status))
const statusKind = computed(() => {
  if (!judge.value) return 'idle'
  if (running.value) return 'running'
  return judge.value.status === 'AC' ? 'accepted' : 'failed'
})

let timer = null
let alive = true
let requestNo = 0
let retryDelay = 1000

function clearTimer() {
  if (timer) clearTimeout(timer)
  timer = null
}

async function pollJudge() {
  try {
    return await waitForJudge(props.submissionId, { silent: true, skipAuthRefresh: true })
  } catch {
    // 长轮询不可用时退回普通查询；普通查询仍负责处理登录续期。
    return getJudge(props.submissionId, { silent: true })
  }
}

function schedule(delay) {
  clearTimer()
  if (!alive || document.hidden) return
  timer = setTimeout(async () => {
    if (!alive || document.hidden) return
    const currentRequest = ++requestNo
    try {
      const value = await pollJudge()
      if (!alive || currentRequest !== requestNo) return
      if (!value) {
        schedule(0)
        return
      }
      const previousStatus = judge.value?.status
      judge.value = value
      pollError.value = ''
      if (isJudgeRunning(value.status)) {
        schedule(1000)
      } else if (previousStatus !== value.status) {
        emit('resolved', value)
      }
    } catch (error) {
      if (!alive || currentRequest !== requestNo) return
      pollError.value = judge.value ? '网络暂时中断，正在自动重试' : '暂时无法获取判题状态，正在重试'
      retryDelay = Math.min(retryDelay * 2, 15000)
      schedule(retryDelay)
    }
  }, delay)
}

function isRetryable(error) {
  const status = error?.response?.status
  return !status || status === 408 || status === 429 || status >= 500
}

async function load(manual) {
  clearTimer()
  if (!alive) return
  const currentRequest = ++requestNo
  if (manual) {
    refreshing.value = true
    retryDelay = 1000
  }
  try {
    const value = await getJudge(props.submissionId, { silent: true })
    if (!alive || currentRequest !== requestNo) return
    const previousStatus = judge.value?.status
    const wasRunning = isJudgeRunning(previousStatus)
    judge.value = value
    pollError.value = ''
    if (isJudgeRunning(value.status)) {
      const delay = wasRunning ? Math.min(Math.round(retryDelay * 1.5), 5000) : 1000
      retryDelay = delay
      schedule(delay)
    } else if (previousStatus !== value.status) {
      emit('resolved', value)
    }
  } catch (error) {
    if (!alive || currentRequest !== requestNo) return
    if (isRetryable(error)) {
      pollError.value = judge.value ? '网络暂时中断，正在自动重试' : '暂时无法获取判题状态，正在重试'
      retryDelay = Math.min(retryDelay * 2, 15000)
      schedule(retryDelay)
    } else {
      pollError.value = '提交不存在或无权查看'
    }
  } finally {
    if (alive && currentRequest === requestNo) {
      loading.value = false
      refreshing.value = false
    }
  }
}

function refreshNow() {
  load(true)
}

function onVisibilityChange() {
  if (document.hidden) {
    clearTimer()
  } else if (!judge.value || running.value) {
    load(true)
  }
}

function formatMemory(value) {
  const kb = Number(value || 0)
  return kb >= 1024 ? `${(kb / 1024).toFixed(1)} MB` : `${kb} KB`
}

function rowTone(status) {
  if (status === 'AC') return 'accepted'
  if (isJudgeRunning(status)) return 'running'
  return 'failed'
}

watch(() => props.submissionId, () => {
  clearTimer()
  requestNo++
  judge.value = null
  loading.value = true
  refreshing.value = false
  pollError.value = ''
  retryDelay = 1000
  load(false)
}, { immediate: true })

onMounted(() => document.addEventListener('visibilitychange', onVisibilityChange))
onUnmounted(() => {
  alive = false
  requestNo++
  clearTimer()
  document.removeEventListener('visibilitychange', onVisibilityChange)
})
</script>

<style scoped>
.inline-result {
  min-height: 100%;
  color: #343c48;
}

.result-head {
  position: sticky;
  z-index: 3;
  top: 0;
  display: flex;
  min-height: 62px;
  padding: 10px 16px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-bottom: 1px solid var(--cl-border);
  background: rgba(255, 255, 255, 0.96);
  backdrop-filter: blur(10px);
}

.result-title,
.result-tools,
.verdict-primary,
.running-state {
  display: flex;
  align-items: center;
}

.result-title {
  min-width: 0;
  gap: 10px;
}

.result-indicator {
  display: grid;
  flex: 0 0 30px;
  width: 30px;
  height: 30px;
  place-items: center;
  border-radius: 50%;
  color: #706b87;
  background: #efedf5;
}

.accepted .result-indicator {
  color: #087650;
  background: #dff3eb;
}

.failed .result-indicator {
  color: #bd3232;
  background: #fde6e6;
}

.result-indicator svg {
  width: 18px;
  height: 18px;
}

.result-indicator i {
  width: 12px;
  height: 12px;
  border: 2px solid rgba(233, 120, 18, 0.25);
  border-top-color: var(--cl-accent);
  border-radius: 50%;
  animation: result-spin 0.8s linear infinite;
}

.result-title > div {
  min-width: 0;
}

.result-head h3 {
  margin: 0;
  color: #242b35;
  font-size: 13px;
  font-weight: 700;
}

.result-head h3 span {
  color: #8a93a0;
  font-weight: 500;
}

.result-head p {
  margin: 3px 0 0;
  overflow: hidden;
  color: #707a89;
  font-size: 11px;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.result-tools {
  flex: 0 0 auto;
  gap: 8px;
}

.status-pill {
  display: inline-flex;
  height: 28px;
  padding: 0 9px;
  align-items: center;
  gap: 6px;
  border: 1px solid #e4dbea;
  border-radius: 999px;
  color: #625b78;
  background: #f7f4fa;
  font-size: 11px;
  font-weight: 700;
}

.status-pill i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: currentColor;
}

.accepted .status-pill {
  border-color: #bfe4d6;
  color: #087650;
  background: #edf9f4;
}

.failed .status-pill {
  border-color: #f0c6c6;
  color: #b63232;
  background: #fff1f1;
}

.refresh-button {
  display: inline-flex;
  height: 28px;
  padding: 0 8px;
  align-items: center;
  gap: 5px;
  border: 1px solid var(--cl-border-strong);
  border-radius: 5px;
  color: #596372;
  background: #fff;
  font-size: 11px;
  cursor: pointer;
}

.refresh-button:hover:not(:disabled) {
  color: #29313c;
  background: #f7f8fa;
}

.refresh-button:disabled {
  cursor: default;
  opacity: 0.5;
}

.refresh-button svg {
  width: 14px;
  height: 14px;
}

.refresh-button svg.spinning {
  animation: result-spin 0.8s linear infinite;
}

.result-alert {
  display: flex;
  margin: 10px 14px 0;
  padding: 9px 11px;
  align-items: center;
  gap: 8px;
  border: 1px solid #efd5a8;
  border-radius: 6px;
  color: #81561a;
  background: #fff8e9;
  font-size: 11px;
}

.result-alert span {
  display: grid;
  width: 17px;
  height: 17px;
  place-items: center;
  border-radius: 50%;
  color: #fff;
  background: #c47a18;
  font-weight: 800;
}

.result-body {
  padding: 12px 14px 18px;
}

.verdict-strip {
  display: grid;
  grid-template-columns: minmax(138px, 0.75fr) minmax(0, 2.25fr);
  gap: 10px;
}

.verdict-primary {
  padding: 12px;
  align-items: flex-start;
  flex-direction: column;
  border: 1px solid #e6dcea;
  border-radius: 7px;
  background: #f6f2fa;
}

.accepted .verdict-primary {
  border-color: #c9e8dc;
  background: #ebf8f3;
}

.failed .verdict-primary {
  border-color: #f1cccc;
  background: #fff0f0;
}

.verdict-primary span,
.metrics dt {
  color: #7c8593;
  font-size: 10px;
  font-weight: 650;
  letter-spacing: 0.04em;
}

.verdict-primary strong {
  margin-top: 4px;
  color: #3f3a57;
  font-size: 17px;
  font-weight: 740;
}

.accepted .verdict-primary strong { color: #096e4c; }
.failed .verdict-primary strong { color: #b83131; }

.verdict-primary small {
  margin-top: 4px;
  color: #778190;
  font-size: 10px;
}

.metrics {
  display: grid;
  margin: 0;
  padding: 0;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  overflow: hidden;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
  background: #fff;
}

.metrics div {
  display: grid;
  min-width: 0;
  padding: 11px 12px;
  align-content: center;
  gap: 4px;
}

.metrics div + div {
  border-left: 1px solid #eef0f3;
}

.metrics dd {
  margin: 0;
  overflow: hidden;
  color: #333b47;
  font-size: 11px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cases-panel {
  margin-top: 12px;
  overflow: hidden;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
  background: #fff;
}

.cases-heading {
  display: flex;
  min-height: 36px;
  padding: 0 12px;
  align-items: center;
  justify-content: space-between;
  border-bottom: 1px solid var(--cl-border);
  background: #fafbfc;
}

.cases-heading strong {
  font-size: 11px;
}

.cases-heading span {
  color: #858f9d;
  font-size: 10px;
}

.cases-table {
  min-width: 580px;
}

.cases-panel {
  overflow-x: auto;
}

.case-row {
  display: grid;
  min-height: 36px;
  padding: 0 12px;
  grid-template-columns: 70px 92px 82px 92px minmax(150px, 1fr);
  align-items: center;
  gap: 8px;
  border-bottom: 1px solid #f0f2f4;
  color: #596372;
  font-size: 10px;
}

.case-row:last-child {
  border-bottom: 0;
}

.case-header {
  min-height: 30px;
  color: #929ba7;
  background: #fcfcfd;
  font-size: 9px;
  font-weight: 700;
  letter-spacing: 0.04em;
}

.case-no {
  color: #3c4552;
  font-weight: 650;
}

.case-status {
  font-weight: 700;
}

.case-status.accepted { color: #12805b; }
.case-status.failed { color: #c13d3d; }
.case-status.running { color: #b76912; }

.case-message {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.running-state {
  margin-top: 12px;
  padding: 12px;
  gap: 11px;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
  background: #fff;
}

.running-bars {
  display: flex;
  align-items: flex-end;
  gap: 3px;
}

.running-bars i {
  width: 3px;
  border-radius: 2px;
  background: var(--cl-accent);
  animation: result-bars 0.9s ease-in-out infinite alternate;
}

.running-bars i:nth-child(1) { height: 8px; }
.running-bars i:nth-child(2) { height: 15px; animation-delay: 0.15s; }
.running-bars i:nth-child(3) { height: 11px; animation-delay: 0.3s; }

.running-state strong {
  font-size: 11px;
}

.running-state p {
  margin: 2px 0 0;
  color: #7b8492;
  font-size: 10px;
}

.error-panel {
  margin-top: 12px;
  padding: 11px 12px;
  border: 1px solid #f0c8c8;
  border-radius: 7px;
  background: #fff5f5;
}

.error-panel strong {
  color: #9f3333;
  font-size: 11px;
}

.error-panel pre,
.code-details pre {
  margin: 8px 0 0;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font: 11px/1.65 var(--cl-font-mono);
}

.error-panel pre {
  color: #763b3b;
}

.code-details {
  margin-top: 12px;
  overflow: hidden;
  border: 1px solid var(--cl-border);
  border-radius: 7px;
  background: #fff;
}

.code-details summary {
  display: flex;
  min-height: 36px;
  padding: 0 12px;
  align-items: center;
  justify-content: space-between;
  color: #4c5665;
  background: #fafbfc;
  cursor: pointer;
  font-size: 11px;
  font-weight: 650;
}

.code-details summary small {
  color: #8b94a1;
  font-weight: 500;
}

.code-details pre {
  max-height: 300px;
  margin: 0;
  padding: 12px;
  color: #343d49;
  background: #fff;
}

.result-skeleton {
  display: grid;
  padding: 18px 16px;
  gap: 12px;
}

.result-skeleton span {
  height: 12px;
}

.result-skeleton .heading { width: 180px; }
.result-skeleton div { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.result-skeleton .metric { height: 52px; }
.result-skeleton .line { width: 78%; }

.result-empty {
  padding: 24px 16px;
  color: #7d8694;
  text-align: center;
  font-size: 12px;
}

@keyframes result-spin {
  to { transform: rotate(360deg); }
}

@keyframes result-bars {
  to { height: 5px; opacity: 0.45; }
}

@media (max-width: 720px) {
  .result-head {
    align-items: flex-start;
  }

  .status-pill {
    display: none;
  }

  .result-head p {
    max-width: 260px;
  }

  .verdict-strip {
    grid-template-columns: 1fr;
  }

  .metrics {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .metrics div:nth-child(3) {
    border-left: 0;
  }

  .metrics div:nth-child(n + 3) {
    border-top: 1px solid #eef0f3;
  }
}
</style>
