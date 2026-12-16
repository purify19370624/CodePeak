<template>
  <div>
    <div class="bar">
      <el-input
        v-model="query.keyword"
        placeholder="题目标题"
        clearable
        class="search"
        @keyup.enter="search"
        @clear="search"
      />
      <el-button type="primary" @click="search">搜索</el-button>
      <el-select v-model="query.difficulty" placeholder="难度" clearable class="select" @change="search">
        <el-option v-for="item in DIFFICULTIES" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="query.type" placeholder="题型" clearable class="select" @change="search">
        <el-option v-for="item in PROBLEM_TYPES" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
      <el-select v-model="query.tagId" placeholder="知识点" clearable filterable class="select" @change="search">
        <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" />
      </el-select>
      <el-button @click="reset">重置</el-button>
      <span class="spacer" />
      <el-button v-if="store.isAdmin" plain type="primary" @click="router.push('/admin/problems')">
        管理题目
      </el-button>
    </div>

    <el-table :data="rows" v-loading="loading" border class="table" @row-click="openProblem">
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="title" label="标题" min-width="260" />
      <el-table-column label="难度" width="90">
        <template #default="{ row }">
          <el-tag :type="difficultyOf(row.difficulty).type">{{ difficultyOf(row.difficulty).label }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="题型" width="100">
        <template #default="{ row }">{{ typeLabel(row.type) }}</template>
      </el-table-column>
      <el-table-column label="知识点" min-width="200">
        <template #default="{ row }">
          <el-tag v-for="tag in row.tags" :key="tag.id" type="info" class="tag">{{ tag.name }}</el-tag>
          <span v-if="!row.tags.length" class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="createTime" label="创建时间" width="180" />
    </el-table>

    <el-pagination
      class="pager"
      layout="total, prev, pager, next"
      :total="total"
      :page-size="pageSize"
      :current-page="pageNum"
      @current-change="changePage"
    />
  </div>
</template>

<script setup>
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { listProblems, listTags } from '../../api/problem'
import { useUserStore } from '../../stores/user'
import { DIFFICULTIES, PROBLEM_TYPES, difficultyOf, typeLabel } from '../../utils/problem'

const router = useRouter()
const store = useUserStore()

const rows = ref([])
const tags = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)
const query = reactive({ keyword: '', difficulty: null, type: null, tagId: null })

async function load() {
  loading.value = true
  try {
    const page = await listProblems({
      pageNum: pageNum.value,
      pageSize: pageSize.value,
      keyword: query.keyword || undefined,
      difficulty: query.difficulty ?? undefined,
      type: query.type || undefined,
      tagId: query.tagId ?? undefined,
    })
    rows.value = page.records
    total.value = page.total
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function reset() {
  Object.assign(query, { keyword: '', difficulty: null, type: null, tagId: null })
  search()
}

function changePage(page) {
  pageNum.value = page
  load()
}

function openProblem(row) {
  router.push(`/problems/${row.id}`)
}

onMounted(async () => {
  tags.value = await listTags()
  await load()
})
</script>

<style scoped>
.bar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}
.search {
  width: 220px;
}
.select {
  width: 140px;
}
.spacer {
  flex: 1;
}
.table {
  cursor: pointer;
}
.tag {
  margin-right: 4px;
}
.muted {
  color: var(--el-text-color-secondary);
}
.pager {
  margin-top: 12px;
}
</style>
