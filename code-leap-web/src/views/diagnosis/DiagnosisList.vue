<template>
  <div class="learning-page">
    <div class="page-head">
      <div>
        <h2 class="page-title">错题</h2>
        <p class="page-description">查看未通过的代码提交、错误原因和修改建议。</p>
      </div>
      <el-button :loading="loading || diagnosisLoading" @click="refreshAll">刷新</el-button>
    </div>

    <el-alert v-if="error" :title="error" type="warning" :closable="false" show-icon />

      <div v-if="dashboard" class="summary-grid">
        <el-card shadow="never"><span>已练题目</span><strong>{{ dashboard.totalStudied }}</strong></el-card>
        <el-card shadow="never"><span>已掌握</span><strong>{{ dashboard.mastered }}</strong></el-card>
        <el-card shadow="never"><span>待复习</span><strong>{{ dashboard.needsReview }}</strong></el-card>
        <el-card shadow="never"><span>待巩固</span><strong>{{ dashboard.learning }}</strong></el-card>
      </div>

      <el-card shadow="never" class="section">
        <template #header>
          <div class="section-head">
            <strong>错题记录</strong>
            <span>仅显示未通过的代码提交</span>
          </div>
        </template>

        <div class="filters">
          <el-input
            v-model="keyword"
            class="keyword"
            clearable
            placeholder="搜索题目标题或错误原因"
            @keyup.enter="search"
            @clear="search"
          />
          <div class="time-filter">
            <label>时间</label>
            <input v-model="startTime" class="date-input" type="datetime-local" @change="search">
            <span>至</span>
            <input v-model="endTime" class="date-input" type="datetime-local" @change="search">
          </div>
          <el-button type="primary" :loading="diagnosisLoading" @click="search">查询</el-button>
          <el-button @click="resetFilters">重置</el-button>
          <div class="quick-ranges">
            <el-button link type="primary" @click="applyRange(0)">今天</el-button>
            <el-button link type="primary" @click="applyRange(6)">最近 7 天</el-button>
            <el-button link type="primary" @click="applyRange(29)">最近 30 天</el-button>
          </div>
        </div>

        <el-alert v-if="diagnosisError" :title="diagnosisError" type="warning" :closable="false" show-icon />

        <div v-loading="diagnosisLoading">
          <el-empty v-if="!diagnoses.length" :description="emptyText" />
          <div v-else class="diagnosis-list">
            <article v-for="item in diagnoses" :key="item.submissionId" class="diagnosis-row">
              <div class="row-head">
                <div>
                  <router-link :to="'/problems/' + item.problemId"><strong>{{ item.problemTitle || '题目已删除' }}</strong></router-link>
                  <span>提交 #{{ item.submissionId }} · {{ formatTime(item.createTime) }}</span>
                </div>
                <el-tag :type="judgeStatusOf(item.submissionStatus).type">{{ judgeStatusOf(item.submissionStatus).label }}</el-tag>
              </div>
              <div class="diagnosis-copy">
                <template v-if="item.diagnosisStatus === 'COMPLETED' && item.diagnosis">
                  <el-tag type="success" effect="plain">诊断已完成</el-tag>
                  <p><strong>{{ item.diagnosis.summary }}</strong></p>
                  <p>{{ item.diagnosis.analysis || item.diagnosis.likelyCause }}</p>
                </template>
                <template v-else-if="['QUEUED', 'PROCESSING', 'RETRY_WAIT'].includes(item.diagnosisStatus)">
                  <el-tag effect="plain">{{ item.diagnosisStatus === 'RETRY_WAIT' ? '等待重试' : '诊断处理中' }}</el-tag>
                  <p>{{ item.diagnosisStatus === 'RETRY_WAIT' ? '本次分析遇到临时问题，系统将自动重试。' : 'AI 正在分析题目和代码。' }}</p>
                </template>
                <template v-else-if="item.diagnosisStatus === 'FAILED'">
                  <el-tag type="warning" effect="plain">诊断失败</el-tag>
                  <p>{{ item.message || '诊断暂时不可用' }}</p>
                </template>
                <template v-else>
                  <el-tag effect="plain">未生成诊断</el-tag>
                  <p>这条历史提交没有 AI 诊断记录。</p>
                </template>
              </div>
              <router-link :to="submissionDetailRoute(item.problemId, item.submissionId)" class="detail-link">查看提交与诊断详情</router-link>
            </article>
          </div>
        </div>

        <el-pagination
          v-if="total > pageSize"
          class="pager"
          layout="total, prev, pager, next"
          :total="total"
          :page-size="pageSize"
          :current-page="pageNum"
          @current-change="changePage"
        />
      </el-card>

      <el-card v-if="dashboard" shadow="never" class="section">
        <template #header><strong>继续练习</strong></template>
        <el-empty v-if="!dashboard.nextProblems.length" description="暂无练习题" />
        <div v-else class="next-grid">
          <router-link v-for="item in dashboard.nextProblems" :key="item.id" :to="'/problems/' + item.id">
            <el-card shadow="hover">
              <div class="next-head"><strong>{{ item.title }}</strong><el-tag size="small">{{ difficultyOf(item.difficulty).label }}</el-tag></div>
              <p>{{ item.reason }}</p>
            </el-card>
          </router-link>
        </div>
      </el-card>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { getLearningDashboard, listLearningDiagnoses } from '../../api/learning'
import { judgeStatusOf, submissionDetailRoute } from '../../utils/judge'
import { difficultyOf } from '../../utils/problem'
import { useScrollPreserver } from '../../utils/scroll'

const loading = ref(false)
const diagnosisLoading = ref(false)
const error = ref('')
const diagnosisError = ref('')
const dashboard = ref(null)
const diagnoses = ref([])
const keyword = ref('')
const startTime = ref('')
const endTime = ref('')
const pageNum = ref(1)
const pageSize = 8
const total = ref(0)
const { preserveScroll } = useScrollPreserver()

const hasFilters = computed(() => Boolean(keyword.value.trim() || startTime.value || endTime.value))
const emptyText = computed(() => hasFilters.value ? '没有符合条件的错题' : '还没有错题记录')

async function loadDashboard() {
  loading.value = true
  error.value = ''
  try {
    dashboard.value = await getLearningDashboard()
  } catch (e) {
    error.value = e?.message || '错题统计加载失败'
  } finally {
    loading.value = false
  }
}

async function loadDiagnoses() {
  diagnosisLoading.value = true
  diagnosisError.value = ''
  try {
    const result = await listLearningDiagnoses({
      pageNum: pageNum.value,
      pageSize,
      keyword: keyword.value.trim() || undefined,
      startTime: toApiTime(startTime.value),
      endTime: toApiTime(endTime.value),
    })
    diagnoses.value = result.records || []
    total.value = result.total || 0
  } catch (e) {
    diagnosisError.value = e?.message || '错题记录加载失败'
    diagnoses.value = []
    total.value = 0
  } finally {
    diagnosisLoading.value = false
  }
}

function search() {
  pageNum.value = 1
  loadDiagnoses()
}

function resetFilters() {
  keyword.value = ''
  startTime.value = ''
  endTime.value = ''
  pageNum.value = 1
  loadDiagnoses()
}

function applyRange(daysBack) {
  const now = new Date()
  const from = new Date(now.getFullYear(), now.getMonth(), now.getDate() - daysBack, 0, 0, 0)
  const to = new Date(now.getFullYear(), now.getMonth(), now.getDate(), 23, 59, 59)
  startTime.value = localDateTime(from)
  endTime.value = localDateTime(to)
  search()
}

function localDateTime(value) {
  const pad = (part) => String(part).padStart(2, '0')
  return `${value.getFullYear()}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}T${pad(value.getHours())}:${pad(value.getMinutes())}:${pad(value.getSeconds())}`
}

function toApiTime(value) {
  if (!value) return undefined
  return value.length === 16 ? `${value}:00` : value
}

async function changePage(page) {
  pageNum.value = page
  await preserveScroll(loadDiagnoses)
}

async function refreshAll() {
  await Promise.all([loadDashboard(), loadDiagnoses()])
}

function formatTime(value) {
  return value ? new Date(value).toLocaleString('zh-CN') : '-'
}

onMounted(refreshAll)
</script>

<style scoped>
.learning-page {
  display: grid;
  gap: 18px;
}

.page-head,
.section-head,
.row-head,
.next-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.page-head {
  margin-bottom: 6px;
}

.section-head span {
  margin: 0;
  color: var(--cl-text-secondary);
  font-size: 12px;
}

.learning-page :deep(.section) {
  overflow: hidden;
  border-radius: 10px;
}

.learning-page :deep(.section > .el-card__header) {
  padding: 17px 18px;
  border-bottom-color: var(--cl-border);
  background: #fbfcfd;
}

.learning-page :deep(.section > .el-card__body) {
  padding: 18px;
}

.summary-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 12px;
}

.summary-grid :deep(.el-card) {
  position: relative;
  overflow: hidden;
  border-radius: 9px;
}

.summary-grid :deep(.el-card::before) {
  position: absolute;
  top: 0;
  bottom: 0;
  left: 0;
  width: 3px;
  background: var(--cl-accent);
  content: '';
}

.summary-grid :deep(.el-card:nth-child(2)::before) { background: #22906a; }
.summary-grid :deep(.el-card:nth-child(3)::before) { background: #d79a34; }
.summary-grid :deep(.el-card:nth-child(4)::before) { background: #d15858; }

.summary-grid :deep(.el-card__body) {
  display: flex;
  min-height: 102px;
  padding: 18px 20px;
  justify-content: center;
  flex-direction: column;
  gap: 7px;
}

.summary-grid span {
  color: var(--cl-text-secondary);
  font-size: 12px;
  font-weight: 600;
}

.summary-grid strong {
  color: #252c36;
  font: 720 28px var(--cl-font-mono);
  letter-spacing: -0.04em;
}

.filters {
  display: flex;
  padding-bottom: 16px;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px;
  border-bottom: 1px solid var(--cl-border);
}

.keyword {
  width: 250px;
}

.time-filter {
  display: flex;
  align-items: center;
  gap: 8px;
  color: var(--cl-text-secondary);
  font-size: 12px;
}

.date-input {
  height: 34px;
  padding: 0 10px;
  border: 1px solid var(--cl-border-strong);
  border-radius: 6px;
  outline: 0;
  color: var(--cl-text);
  background: #fff;
  font: inherit;
}

.date-input:focus {
  border-color: var(--cl-accent);
  box-shadow: 0 0 0 3px rgba(233, 120, 18, 0.1);
}

.quick-ranges {
  display: flex;
  align-items: center;
}

.diagnosis-list {
  margin-top: 4px;
}

.diagnosis-row {
  padding: 18px 0;
  border-bottom: 1px solid #edf0f3;
}

.diagnosis-row:last-child {
  padding-bottom: 4px;
  border-bottom: 0;
}

.row-head > div > a {
  color: #29313c;
  font-size: 14px;
}

.row-head > div > a:hover {
  color: var(--cl-accent-dark);
}

.row-head span {
  display: block;
  margin-top: 4px;
  color: var(--cl-text-secondary);
  font-size: 11px;
}

.diagnosis-copy {
  margin: 12px 0;
  padding: 13px 15px;
  border: 1px solid #eee2d6;
  border-radius: 7px;
  background: #fff9f3;
}

.diagnosis-copy p {
  margin: 8px 0 0;
  color: #56483b;
  font-size: 13px;
  line-height: 1.7;
}

.detail-link {
  color: var(--cl-accent-dark);
  font-size: 12px;
  font-weight: 650;
}

.pager {
  justify-content: flex-end;
  margin-top: 18px;
}

.next-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.next-grid a {
  color: inherit;
}

.next-grid :deep(.el-card) {
  height: 100%;
}

.next-head strong {
  font-size: 13px;
}

.next-grid p {
  margin: 10px 0 0;
  color: var(--cl-text-secondary);
  font-size: 12px;
  line-height: 1.65;
}

@media (max-width: 820px) {
  .page-head {
    align-items: flex-start;
    flex-direction: column;
  }

  .summary-grid,
  .next-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .keyword,
  .time-filter {
    width: 100%;
  }

  .time-filter {
    flex-wrap: wrap;
  }
}

@media (max-width: 520px) {
  .summary-grid,
  .next-grid {
    grid-template-columns: 1fr;
  }

  .section-head {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
