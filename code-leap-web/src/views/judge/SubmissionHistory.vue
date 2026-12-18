<template>
  <div class="history-page">
    <header class="page-heading">
      <div>
        <h2 class="page-title">我的提交</h2>
        <p class="page-description">查看提交结果和运行信息。</p>
      </div>
      <router-link to="/">
        <el-button type="primary">继续刷题</el-button>
      </router-link>
    </header>

    <section class="history-panel">
      <div class="panel-head">
        <div>
          <strong>提交记录</strong>
          <span>共 {{ total }} 次提交</span>
        </div>
        <div v-if="problemId" class="problem-filter">
          <span>仅看当前题目</span>
          <button type="button" @click="clearProblemFilter">查看全部</button>
        </div>
      </div>

      <div v-if="loading && !rows.length" class="history-loading" aria-label="提交记录加载中">
        <div v-for="item in 5" :key="item" class="loading-row">
          <span class="cl-skeleton id" />
          <span class="cl-skeleton title" />
          <span class="cl-skeleton short" />
          <span class="cl-skeleton short" />
        </div>
      </div>

      <el-table
        v-else-if="rows.length"
        v-loading="loading"
        :data="rows"
        class="history-table"
        row-key="id"
      >
        <el-table-column prop="id" label="提交 ID" width="96">
          <template #default="{ row }"><span class="mono submission-id">#{{ row.id }}</span></template>
        </el-table-column>
        <el-table-column label="题目" min-width="240">
          <template #default="{ row }">
            <router-link v-if="row.problemTitle" class="problem-link" :to="`/problems/${row.problemId}`">
              {{ row.problemTitle }}
            </router-link>
            <span v-else class="muted">题目已删除</span>
          </template>
        </el-table-column>
        <el-table-column label="语言" width="110">
          <template #default="{ row }"><span class="language-badge">{{ languageLabel(row.language) }}</span></template>
        </el-table-column>
        <el-table-column label="结果" width="128">
          <template #default="{ row }">
            <span class="status-text" :class="statusTone(row.status)">
              <i />{{ judgeStatusOf(row.status).label }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="96">
          <template #default="{ row }"><span class="mono metric">{{ row.timeUsedMs ?? 0 }} ms</span></template>
        </el-table-column>
        <el-table-column label="内存" width="106">
          <template #default="{ row }"><span class="mono metric">{{ formatMemory(row.memoryUsedKb) }}</span></template>
        </el-table-column>
        <el-table-column label="提交时间" min-width="176">
          <template #default="{ row }"><span class="time">{{ formatJudgeTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column width="92" align="right">
          <template #default="{ row }">
            <button class="detail-action" type="button" @click="router.push(`/submissions/${row.id}`)">
              查看 <span aria-hidden="true">→</span>
            </button>
          </template>
        </el-table-column>
      </el-table>

      <div v-else class="history-empty">
        <div class="empty-mark" aria-hidden="true">&lt;/&gt;</div>
        <strong>还没有提交记录</strong>
        <p>提交代码后，结果会显示在这里。</p>
        <router-link to="/"><el-button type="primary">去题库选题</el-button></router-link>
      </div>

      <div v-if="total > pageSize" class="pager">
        <span>第 {{ page }} 页 · 共 {{ Math.ceil(total / pageSize) }} 页</span>
        <el-pagination
          v-model:current-page="page"
          :page-size="pageSize"
          :total="total"
          layout="prev, pager, next"
          background
          @current-change="changePage"
        />
      </div>
    </section>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getJudgeHistory } from '../../api/judge'
import { formatJudgeTime, judgeStatusOf } from '../../utils/judge'
import { languageLabel } from '../../utils/problem'
import { useScrollPreserver } from '../../utils/scroll'

const route = useRoute()
const router = useRouter()
const rows = ref([])
const total = ref(0)
const page = ref(Math.max(Number(route.query.page) || 1, 1))
const pageSize = 20
const problemId = ref(route.query.problemId ? String(route.query.problemId) : '')
const loading = ref(true)
const { preserveScroll } = useScrollPreserver()

async function load(targetPage = 1) {
  if (typeof targetPage !== 'number') targetPage = 1
  loading.value = true
  try {
    const data = await getJudgeHistory({
      pageNum: targetPage,
      pageSize,
      problemId: problemId.value || undefined,
    })
    rows.value = data.records ?? []
    total.value = data.total ?? 0
    page.value = targetPage
    const query = { page: String(targetPage) }
    if (problemId.value) query.problemId = problemId.value
    const queryChanged = String(route.query.page ?? '1') !== query.page ||
      String(route.query.problemId ?? '') !== String(query.problemId ?? '')
    if (queryChanged) await router.replace({ query })
    if (rows.value.length === 0 && targetPage > 1 && total.value > 0) {
      await load(Math.max(1, Math.ceil(total.value / pageSize)))
    }
  } finally {
    loading.value = false
  }
}

function clearProblemFilter() {
  problemId.value = ''
  load(1)
}

async function changePage(targetPage) {
  await preserveScroll(() => load(targetPage))
}

function statusTone(status) {
  if (status === 'AC') return 'accepted'
  if (status === 'PENDING' || status === 'JUDGING') return 'running'
  return 'failed'
}

function formatMemory(value) {
  const kb = Number(value || 0)
  return kb >= 1024 ? `${(kb / 1024).toFixed(1)} MB` : `${kb} KB`
}

onMounted(() => load(page.value))

watch(() => [route.query.problemId, route.query.page], ([nextProblem, nextPage]) => {
  const normalizedProblem = nextProblem ? String(nextProblem) : ''
  const normalizedPage = Math.max(Number(nextPage) || 1, 1)
  if (normalizedProblem === problemId.value && normalizedPage === page.value) return
  problemId.value = normalizedProblem
  page.value = normalizedPage
  load(page.value)
})
</script>

<style scoped>
.history-panel {
  overflow: hidden;
  border: 1px solid var(--cl-border);
  border-radius: 10px;
  background: #fff;
}

.panel-head {
  display: flex;
  min-height: 62px;
  padding: 0 18px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-bottom: 1px solid var(--cl-border);
  background: #fbfcfd;
}

.panel-head > div:first-child {
  display: flex;
  align-items: baseline;
  gap: 9px;
}

.panel-head strong {
  color: #292f38;
  font-size: 14px;
}

.panel-head span {
  color: #7e8795;
  font-size: 11px;
}

.problem-filter {
  display: flex;
  align-items: center;
  gap: 9px;
}

.problem-filter span {
  padding: 4px 8px;
  border-radius: 5px;
  color: #7a491c;
  background: var(--cl-accent-soft);
}

.problem-filter button {
  padding: 0;
  border: 0;
  color: var(--cl-accent-dark);
  background: transparent;
  font-size: 11px;
  font-weight: 650;
  cursor: pointer;
}

.history-table {
  width: 100%;
}

.history-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.history-table :deep(td.el-table__cell) {
  height: 58px;
}

.submission-id {
  color: #7b8492;
  font-size: 11px;
}

.problem-link {
  color: #28313d;
  font-weight: 650;
}

.problem-link:hover {
  color: var(--cl-accent-dark);
}

.language-badge {
  display: inline-flex;
  padding: 3px 7px;
  border-radius: 4px;
  color: #55606f;
  background: #f1f3f5;
  font-size: 11px;
  font-weight: 600;
}

.status-text {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  font-weight: 650;
}

.status-text i {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: currentColor;
}

.status-text.accepted { color: #12805b; }
.status-text.failed { color: #c13b3b; }
.status-text.running { color: #b56a16; }

.metric,
.time {
  color: #6f7988;
  font-size: 11px;
}

.detail-action {
  padding: 0;
  border: 0;
  color: var(--cl-accent-dark);
  background: transparent;
  font-size: 11px;
  font-weight: 650;
  cursor: pointer;
}

.detail-action span {
  display: inline-block;
  margin-left: 2px;
  transition: transform 0.16s ease;
}

.detail-action:hover span {
  transform: translateX(3px);
}

.muted {
  color: #8a93a0;
  font-size: 12px;
}

.history-loading {
  padding: 0 18px;
}

.loading-row {
  display: grid;
  height: 58px;
  grid-template-columns: 55px minmax(160px, 1fr) 90px 90px;
  align-items: center;
  gap: 28px;
  border-bottom: 1px solid #f0f2f4;
}

.loading-row span {
  display: block;
  height: 11px;
}

.loading-row .id { width: 38px; }
.loading-row .title { width: 62%; }
.loading-row .short { width: 54px; }

.history-empty {
  display: flex;
  min-height: 390px;
  padding: 36px 20px;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  text-align: center;
}

.empty-mark {
  display: grid;
  width: 48px;
  height: 48px;
  margin-bottom: 14px;
  place-items: center;
  border-radius: 10px;
  color: #a45b1d;
  background: var(--cl-accent-soft);
  font: 700 14px var(--cl-font-mono);
}

.history-empty strong {
  font-size: 15px;
}

.history-empty p {
  margin: 6px 0 18px;
  color: var(--cl-text-secondary);
  font-size: 13px;
}

.pager {
  display: flex;
  padding: 14px 18px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-top: 1px solid var(--cl-border);
}

.pager > span {
  color: #808997;
  font-size: 11px;
}

@media (max-width: 680px) {
  .panel-head {
    padding-top: 12px;
    padding-bottom: 12px;
    align-items: flex-start;
    flex-direction: column;
  }

  .pager {
    align-items: flex-start;
    flex-direction: column;
  }
}
</style>
