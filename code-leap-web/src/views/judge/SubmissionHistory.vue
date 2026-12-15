<template>
  <div v-loading="loading" class="history">
    <div class="head">
      <h2>我的提交</h2>
      <div v-if="problemId" class="filter">
        <el-tag type="info">仅看题目 #{{ problemId }}</el-tag>
        <el-button link type="primary" @click="clearProblemFilter">查看全部</el-button>
      </div>
    </div>

    <el-table :data="rows" stripe empty-text="还没有提交记录">
      <el-table-column prop="id" label="提交 ID" width="100" />
      <el-table-column label="题目" min-width="220">
        <template #default="{ row }">
          <router-link v-if="row.problemTitle" :to="`/problems/${row.problemId}`">
            {{ row.problemTitle }}
          </router-link>
          <span v-else class="muted">题目 #{{ row.problemId }}（已删除）</span>
        </template>
      </el-table-column>
      <el-table-column label="语言" width="110">
        <template #default="{ row }">{{ languageLabel(row.language) }}</template>
      </el-table-column>
      <el-table-column label="结果" width="120">
        <template #default="{ row }">
          <el-tag :type="judgeStatusOf(row.status).type">{{ judgeStatusOf(row.status).label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="耗时" width="100">
        <template #default="{ row }">{{ row.timeUsedMs ?? 0 }} ms</template>
      </el-table-column>
      <el-table-column label="内存" width="110">
        <template #default="{ row }">{{ row.memoryUsedKb ?? 0 }} KB</template>
      </el-table-column>
      <el-table-column label="提交时间" min-width="180">
        <template #default="{ row }">{{ formatJudgeTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="router.push(`/submissions/${row.id}`)">查看</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div v-if="total > pageSize" class="pager">
      <el-pagination
        v-model:current-page="page"
        :page-size="pageSize"
        :total="total"
        layout="prev, pager, next, total"
        background
        @current-change="load"
      />
    </div>
  </div>
</template>

<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { getJudgeHistory } from '../../api/judge'
import { formatJudgeTime, judgeStatusOf } from '../../utils/judge'
import { languageLabel } from '../../utils/problem'

const route = useRoute()
const router = useRouter()
const rows = ref([])
const total = ref(0)
const page = ref(Math.max(Number(route.query.page) || 1, 1))
const pageSize = 20
const problemId = ref(route.query.problemId ? String(route.query.problemId) : '')
const loading = ref(true)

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
    router.replace({ query })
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
.history {
  min-height: 240px;
}
.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  margin-bottom: 16px;
}
.head h2 {
  margin: 0;
}
.filter {
  display: flex;
  align-items: center;
  gap: 8px;
}
.muted {
  color: var(--el-text-color-secondary);
}
.pager {
  display: flex;
  justify-content: flex-end;
  margin-top: 18px;
}
</style>
