<template>
  <el-card v-loading="loading && !judge" class="inline-result" shadow="never">
    <template #header>
      <div class="result-head">
        <div>
          <h3>本次提交结果 <span>#{{ submissionId }}</span></h3>
          <p v-if="running">正在后台判题，结果会自动刷新；你可以留在本页继续修改代码。</p>
          <p v-else-if="judge">判题已完成，可以修改代码后直接再次提交。</p>
        </div>
        <div class="result-tools">
          <el-tag v-if="judge" :type="judgeStatusOf(judge.status).type" size="large">
            {{ judgeStatusOf(judge.status).label }}
          </el-tag>
          <el-button :loading="refreshing" :disabled="!judge" @click="refreshNow">刷新</el-button>
        </div>
      </div>
    </template>

    <el-alert
      v-if="pollError"
      :title="pollError"
      type="warning"
      :closable="false"
      show-icon
      class="block"
    />

    <template v-if="judge">
      <el-descriptions :column="2" border class="block">
        <el-descriptions-item label="语言">{{ languageLabel(judge.language) }}</el-descriptions-item>
        <el-descriptions-item label="运行时间">{{ judge.timeUsedMs ?? 0 }} ms</el-descriptions-item>
        <el-descriptions-item label="内存占用">{{ judge.memoryUsedKb ?? 0 }} KB</el-descriptions-item>
        <el-descriptions-item label="提交时间">{{ formatJudgeTime(judge.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="结束时间">{{ formatJudgeTime(judge.finishedAt) }}</el-descriptions-item>
        <el-descriptions-item label="测试点">{{ judge.cases?.length ?? 0 }} 个</el-descriptions-item>
      </el-descriptions>

      <el-card v-if="judge.cases?.length" shadow="never" class="block">
        <template #header>测试点结果（已执行 {{ judge.cases.length }} 个）</template>
        <el-table :data="judge.cases" size="small">
          <el-table-column prop="caseNo" label="测试点" width="80" />
          <el-table-column label="结果" width="110">
            <template #default="{ row }">
              <el-tag :type="judgeStatusOf(row.status).type" size="small">
                {{ judgeStatusOf(row.status).label }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="耗时" width="100">
            <template #default="{ row }">{{ row.timeUsedMs ?? 0 }} ms</template>
          </el-table-column>
          <el-table-column label="内存" width="110">
            <template #default="{ row }">{{ row.memoryUsedKb ?? 0 }} KB</template>
          </el-table-column>
          <el-table-column prop="message" label="说明" min-width="180">
            <template #default="{ row }">{{ row.message || '-' }}</template>
          </el-table-column>
        </el-table>
      </el-card>

      <el-card v-if="judge.errorMessage" shadow="never" class="block">
        <template #header>错误信息</template>
        <pre class="message">{{ judge.errorMessage }}</pre>
      </el-card>

      <el-collapse v-if="judge.code">
        <el-collapse-item title="本次提交代码" name="code">
          <pre class="message code-message">{{ judge.code }}</pre>
        </el-collapse-item>
      </el-collapse>
    </template>
  </el-card>
</template>

<script setup>
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { getJudge } from '../api/judge'
import { formatJudgeTime, isJudgeRunning, judgeStatusOf } from '../utils/judge'
import { languageLabel } from '../utils/problem'

const props = defineProps({
  submissionId: { type: [Number, String], required: true },
})

const judge = ref(null)
const loading = ref(true)
const refreshing = ref(false)
const pollError = ref('')
const running = computed(() => isJudgeRunning(judge.value?.status))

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
  timer = setTimeout(() => load(false), delay)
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
  margin-top: 16px;
  scroll-margin-top: 16px;
}
.result-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 16px;
}
.result-head h3 {
  margin: 0;
  font-size: 15px;
}
.result-head h3 span {
  color: var(--el-text-color-secondary);
  font-weight: 400;
}
.result-head p {
  margin: 5px 0 0;
  color: var(--el-text-color-secondary);
  font-size: 13px;
}
.result-tools {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}
.block {
  margin-bottom: 14px;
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
