<template>
  <div v-loading="loading" class="result">
    <div class="result-head">
      <h2>提交结果 #{{ route.params.id }}</h2>
      <div class="head-actions">
        <el-button @click="router.push('/submissions')">提交记录</el-button>
        <el-button
          v-if="judge"
          type="primary"
          :loading="resubmitting"
          :disabled="!judge.code"
          @click="resubmit"
        >
          再次提交
        </el-button>
      </div>
    </div>
    <el-empty v-if="!loading && !judge" description="提交不存在" />
    <template v-else-if="judge">
      <div class="status-line">
        <el-tag :type="judgeStatusOf(judge.status).type" size="large">{{ judgeStatusOf(judge.status).label }}</el-tag>
        <span v-if="isJudgeRunning(judge.status)" class="muted">正在后台判题，请稍候...</span>
        <el-button :loading="refreshing" @click="refreshNow">刷新</el-button>
      </div>
      <el-alert
        v-if="pollError"
        :title="pollError"
        type="warning"
        :closable="false"
        show-icon
        class="block"
      />
      <el-card shadow="never" class="block">
        <el-descriptions :column="2" border>
          <el-descriptions-item label="题目">
            <router-link :to="`/problems/${judge.problemId}`">查看原题</router-link>
          </el-descriptions-item>
          <el-descriptions-item label="语言">{{ languageLabel(judge.language) }}</el-descriptions-item>
          <el-descriptions-item label="运行时间">{{ judge.timeUsedMs ?? 0 }} ms</el-descriptions-item>
          <el-descriptions-item label="内存占用">{{ judge.memoryUsedKb ?? 0 }} KB</el-descriptions-item>
          <el-descriptions-item label="提交时间">{{ formatJudgeTime(judge.createTime) }}</el-descriptions-item>
          <el-descriptions-item label="结束时间">{{ formatJudgeTime(judge.finishedAt) }}</el-descriptions-item>
        </el-descriptions>
      </el-card>
      <el-card v-if="judge.cases?.length" shadow="never" class="block">
        <template #header>测试点结果（已执行 {{ judge.cases.length }} 个）</template>
        <el-table :data="judge.cases" size="small">
          <el-table-column prop="caseNo" label="测试点" width="90" />
          <el-table-column label="结果" width="120">
            <template #default="{ row }">
              <el-tag :type="judgeStatusOf(row.status).type" size="small">
                {{ judgeStatusOf(row.status).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="耗时" width="110">
            <template #default="{ row }">{{ row.timeUsedMs ?? 0 }} ms</template>
          </el-table-column>
          <el-table-column label="内存" width="120">
            <template #default="{ row }">{{ row.memoryUsedKb ?? 0 }} KB</template>
          </el-table-column>
          <el-table-column prop="message" label="说明" min-width="220">
            <template #default="{ row }">{{ row.message || '-' }}</template>
          </el-table-column>
        </el-table>
      </el-card>
      <el-card v-if="judge.errorMessage" shadow="never" class="block">
        <template #header>错误信息</template>
        <pre class="message">{{ judge.errorMessage }}</pre>
      </el-card>
      <el-collapse v-if="judge.code" class="block">
        <el-collapse-item title="本次提交代码" name="code">
          <pre class="message code-message">{{ judge.code }}</pre>
        </el-collapse-item>
      </el-collapse>
    </template>
  </div>
</template>

<script setup>
import { onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getJudge, submitJudge, waitForJudge } from '../../api/judge'
import { formatJudgeTime, isJudgeRunning, judgeStatusOf } from '../../utils/judge'
import { languageLabel } from '../../utils/problem'

const route = useRoute()
const router = useRouter()
const judge = ref(null)
const loading = ref(true)
const refreshing = ref(false)
const resubmitting = ref(false)
const pollError = ref('')

let timer = null
let alive = true
let requestNo = 0
let retryDelay = 1000

function clearTimer() {
  if (timer) clearTimeout(timer)
  timer = null
}

function schedule(delay) {
  clearTimer()
  if (!alive || document.hidden) return
  timer = setTimeout(async () => {
    if (!alive || document.hidden) return
    const currentRequest = ++requestNo
    try {
      const value = await waitForJudge(route.params.id, { silent: true })
      if (!alive || currentRequest !== requestNo) return
      if (!value) {
        schedule(0)
        return
      }
      judge.value = value
      pollError.value = ''
      if (isJudgeRunning(value.status)) schedule(1000)
    } catch (error) {
      if (!alive || currentRequest !== requestNo) return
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
    const value = await getJudge(route.params.id, { silent: true })
    if (!alive || currentRequest !== requestNo) return
    const wasRunning = isJudgeRunning(judge.value?.status)
    judge.value = value
    pollError.value = ''
    if (isJudgeRunning(value.status)) {
      const delay = wasRunning ? Math.min(Math.round(retryDelay * 1.5), 5000) : 1000
      retryDelay = delay
      schedule(delay)
    }
  } catch (error) {
    if (!alive || currentRequest !== requestNo) return
    if (isRetryable(error)) {
      pollError.value = judge.value ? '网络暂时中断，正在自动重试' : '暂时无法获取判题状态，正在重试'
      retryDelay = Math.min(retryDelay * 2, 15000)
      schedule(retryDelay)
    } else {
      pollError.value = ''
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

async function resubmit() {
  if (!judge.value?.code) return
  resubmitting.value = true
  try {
    const id = await submitJudge({
      problemId: judge.value.problemId,
      language: judge.value.language,
      code: judge.value.code,
    })
    await router.push(`/submissions/${id}`)
  } finally {
    resubmitting.value = false
  }
}

function onVisibilityChange() {
  if (document.hidden) {
    clearTimer()
  } else if (!judge.value || isJudgeRunning(judge.value.status)) {
    load(true)
  }
}

onMounted(() => {
  document.addEventListener('visibilitychange', onVisibilityChange)
  load(false)
})
onUnmounted(() => {
  alive = false
  requestNo++
  clearTimer()
  document.removeEventListener('visibilitychange', onVisibilityChange)
})

watch(() => route.params.id, () => {
  judge.value = null
  loading.value = true
  pollError.value = ''
  retryDelay = 1000
  clearTimer()
  load(false)
})
</script>

<style scoped>
.result {
  min-height: 200px;
}
.result-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.result-head h2 {
  margin: 0;
}
.head-actions {
  display: flex;
  gap: 8px;
}
.status-line {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 16px;
}
.block {
  margin-bottom: 16px;
}
.muted {
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.message {
  margin: 0;
  max-height: 320px;
  overflow: auto;
  white-space: pre-wrap;
  word-break: break-word;
  font-family: ui-monospace, SFMono-Regular, Consolas, monospace;
  font-size: 12px;
}
.code-message {
  max-height: 420px;
}
</style>
