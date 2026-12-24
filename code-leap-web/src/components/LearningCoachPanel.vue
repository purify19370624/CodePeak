<template>
  <el-card v-loading="loading" class="coach" shadow="never">
    <template #header>
      <div class="coach-head">
        <div>
          <h3>错题分析</h3>
          <p>查看本次未通过的原因和建议。</p>
        </div>
        <el-tag :type="masteryMeta.type">{{ masteryMeta.label }}</el-tag>
      </div>
    </template>

    <el-alert v-if="error" :title="error" type="warning" :closable="false" show-icon />

    <div v-else-if="learning" class="coach-body">
      <div v-if="learning.diagnosis" class="diagnosis">
        <div class="diagnosis-title">
          <el-tag effect="plain">{{ learning.diagnosis.title }}</el-tag>
          <strong>{{ learning.diagnosis.summary }}</strong>
        </div>
        <p>{{ learning.diagnosis.suggestion }}</p>
      </div>
      <div v-else class="waiting">
        <strong>{{ learning.latestStatus === 'PENDING' || learning.latestStatus === 'JUDGING' ? '正在判题' : '提交后显示错因分析' }}</strong>
        <p>{{ learning.nextAction }}</p>
      </div>

      <div class="next-action">
        <span>建议</span>
        <strong>{{ learning.nextAction }}</strong>
      </div>

      <div v-if="learning.hintCount > 0" class="hint-area">
        <div class="hint-toolbar">
          <div>
            <strong>提示</strong>
            <span>共 {{ learning.hintCount }} 条，可随时查看，不限顺序</span>
          </div>
        </div>
        <div class="hint-actions">
          <el-button
            v-for="level in hintLevels"
            :key="level"
            type="primary"
            plain
            :loading="hintLoadingLevel === level"
            @click="openHint(level)"
          >
            提示 {{ level }}
          </el-button>
        </div>
        <div v-for="item in revealedHints" :key="item.level" class="hint-item">
          <el-tag size="small" type="warning">提示 {{ item.level }}</el-tag>
          <span>{{ item.content }}</span>
        </div>
      </div>

      <div class="coach-actions">
        <el-button v-if="learning.masteryStatus === 'LEARNING'" type="primary" @click="$emit('retry')">
          修改代码并重试
        </el-button>
        <router-link v-if="learning.nextProblem" :to="'/problems/' + learning.nextProblem.id">
          <el-button type="primary">下一题：{{ learning.nextProblem.title }}</el-button>
        </router-link>
        <span v-if="learning.nextReviewAt" class="review-time">建议复习时间：{{ formatTime(learning.nextReviewAt) }}</span>
      </div>
    </div>
  </el-card>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { getLearningHint, getProblemLearning } from '../api/learning'

const props = defineProps({ problemId: { type: [Number, String], required: true } })
const emit = defineEmits(['retry', 'loaded'])

const loading = ref(false)
const hintLoadingLevel = ref(null)
const error = ref('')
const learning = ref(null)
const revealedHints = ref([])
let requestNo = 0
const hintLevels = computed(() => Array.from({ length: learning.value?.hintCount || 0 }, (_, index) => index + 1))

const masteryMeta = computed(() => {
  switch (learning.value?.masteryStatus) {
    case 'MASTERED': return { label: '已掌握', type: 'success' }
    case 'NEEDS_REVIEW': return { label: '待复习', type: 'warning' }
    case 'LEARNING': return { label: '待巩固', type: 'primary' }
    default: return { label: '未开始', type: 'info' }
  }
})

async function refresh() {
  const current = ++requestNo
  loading.value = true
  error.value = ''
  try {
    const result = await getProblemLearning(props.problemId)
    if (current !== requestNo) return
    learning.value = result
    revealedHints.value = []
    emit('loaded', result)
  } catch (e) {
    if (current !== requestNo) return
    error.value = e?.message || '错题信息加载失败'
  } finally {
    if (current === requestNo) loading.value = false
  }
}

async function openHint(level) {
  if (!learning.value) return
  if (revealedHints.value.some((item) => item.level === level)) {
    return
  }
  hintLoadingLevel.value = level
  try {
    const hint = await getLearningHint(props.problemId, level)
    revealedHints.value.push(hint)
  } finally {
    if (hintLoadingLevel.value === level) hintLoadingLevel.value = null
  }
}

function formatTime(value) {
  return value ? new Date(value).toLocaleDateString('zh-CN') : ''
}

watch(() => props.problemId, refresh, { immediate: true })
defineExpose({ refresh })
</script>

<style scoped>
.coach {
  margin-top: 0;
  overflow: hidden;
  border-color: var(--cl-border);
  border-radius: 8px;
}
.coach :deep(.el-card__header) {
  padding: 17px 18px;
  border-bottom-color: var(--cl-border);
  background: #fbfcfd;
}
.coach :deep(.el-card__body) {
  padding: 18px;
}
.coach-head, .diagnosis-title, .next-action, .hint-toolbar, .hint-actions, .coach-actions, .hint-item {
  display: flex; align-items: center; gap: 10px;
}
.coach-head, .hint-toolbar { justify-content: space-between; }
.coach-head h3 { margin: 0 0 3px; color: #252c36; font-size: 14px; }
.coach-head p, .waiting p { margin: 0; color: var(--cl-text-secondary); font-size: 12px; line-height: 1.6; }
.coach-body { display: grid; gap: 14px; }
.diagnosis {
  padding: 14px 15px;
  border: 1px solid #efe2d5;
  border-radius: 7px;
  background: #fff9f3;
}
.diagnosis-title { align-items: flex-start; flex-wrap: wrap; }
.diagnosis p { margin: 8px 0 0; color: #5a4735; line-height: 1.7; }
.waiting { padding: 14px 15px; border-radius: 7px; background: #f6f7f9; }
.waiting strong { color: #2e3540; font-size: 13px; }
.next-action {
  padding: 10px 12px;
  align-items: flex-start;
  border-radius: 6px;
  color: var(--cl-text-secondary);
  background: #f7f8fa;
  font-size: 12px;
}
.next-action > span { flex: 0 0 auto; color: #8a93a0; font-weight: 650; }
.next-action strong { color: #343c47; line-height: 1.55; }
.hint-area { padding: 14px 15px; border: 1px solid var(--cl-border); border-radius: 7px; }
.hint-toolbar { align-items: flex-start; }
.hint-toolbar strong { font-size: 12px; }
.hint-toolbar span { display: block; margin-top: 3px; color: var(--cl-text-secondary); font-size: 11px; }
.hint-actions { display: flex; margin-top: 10px; flex-wrap: wrap; gap: 8px; }
.hint-item { margin-top: 10px; align-items: flex-start; font-size: 12px; line-height: 1.6; }
.coach-actions { flex-wrap: wrap; }
.review-time { color: var(--cl-text-secondary); font-size: 11px; }
@media (max-width: 720px) {
  .coach-head, .hint-toolbar { align-items: flex-start; flex-direction: column; }
}
</style>
