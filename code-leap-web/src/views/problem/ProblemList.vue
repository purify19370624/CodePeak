<template>
  <div class="problem-page">
    <div class="catalog-layout">
      <button class="mobile-filter-trigger" type="button" :aria-expanded="filtersOpen" @click="filtersOpen = !filtersOpen">
        <span>筛选条件</span>
        <span class="mono">{{ activeFilterCount ? `${activeFilterCount} 项已选` : '全部题目' }}</span>
      </button>

      <aside class="filter-panel" :class="{ open: filtersOpen }">
        <div class="filter-title">
          <div>
            <strong>筛选题目</strong>
          </div>
          <button v-if="activeFilterCount" type="button" @click="reset">清空</button>
        </div>

        <div class="filter-section">
          <label>难度</label>
          <div class="option-list difficulty-options">
            <button
              type="button"
              :class="{ active: query.difficulty === null }"
              @click="setDifficulty(null)"
            >
              <span class="difficulty-dot all" />
              <span>全部难度</span>
            </button>
            <button
              v-for="item in DIFFICULTIES"
              :key="item.value"
              type="button"
              :class="{ active: query.difficulty === item.value }"
              @click="setDifficulty(item.value)"
            >
              <span class="difficulty-dot" :class="difficultyTone(item.value)" />
              <span>{{ item.label }}</span>
            </button>
          </div>
        </div>

        <div class="filter-section">
          <label for="problem-type-filter">题型</label>
          <el-select
            id="problem-type-filter"
            v-model="query.type"
            placeholder="全部题型"
            clearable
            class="filter-select"
            @change="search"
          >
            <el-option v-for="item in PROBLEM_TYPES" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
        </div>

        <div class="filter-section">
          <label for="problem-tag-filter">知识点</label>
          <el-select
            id="problem-tag-filter"
            v-model="query.tagId"
            placeholder="全部知识点"
            clearable
            filterable
            class="filter-select"
            @change="search"
          >
            <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" />
          </el-select>
        </div>

      </aside>

      <section class="catalog-panel">
        <div class="catalog-toolbar">
          <div class="search-box">
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <circle cx="11" cy="11" r="6.5" stroke="currentColor" stroke-width="1.8" />
              <path d="m16 16 4.2 4.2" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" />
            </svg>
            <input
              ref="searchInput"
              v-model="query.keyword"
              type="search"
              placeholder="搜索题目标题…"
              aria-label="搜索题目标题"
              @keyup.enter="search"
            >
            <button v-if="query.keyword" type="button" aria-label="清除搜索" @click="clearKeyword">×</button>
            <kbd>Enter</kbd>
          </div>
          <button class="search-button" type="button" @click="search">搜索</button>
          <div class="toolbar-count">
            <strong class="mono">{{ total }}</strong>
            <span>道题目</span>
          </div>
        </div>

        <div v-if="activeFilterCount" class="active-filters">
          <span>已筛选</span>
          <button v-if="query.difficulty !== null" type="button" @click="setDifficulty(null)">
            {{ difficultyOf(query.difficulty).label }} <b>×</b>
          </button>
          <button v-if="query.type" type="button" @click="clearType">
            {{ typeLabel(query.type) }} <b>×</b>
          </button>
          <button v-if="query.tagId !== null" type="button" @click="clearTag">
            {{ selectedTagName }} <b>×</b>
          </button>
        </div>

        <div class="table-wrap">
          <div v-if="loading && !rows.length" class="loading-table" aria-label="题目加载中">
            <div v-for="item in 7" :key="item" class="loading-row">
              <span class="cl-skeleton number" />
              <div>
                <span class="cl-skeleton title" />
                <span class="cl-skeleton subtitle" />
              </div>
              <span class="cl-skeleton short" />
              <span class="cl-skeleton short" />
            </div>
          </div>

          <div v-else-if="errorMessage" class="state-panel">
            <div class="state-icon">!</div>
            <strong>题目暂时没有加载出来</strong>
            <p>{{ errorMessage }}</p>
            <el-button type="primary" @click="load">重新加载</el-button>
          </div>

          <el-table
            v-else-if="rows.length"
            v-loading="loading"
            :data="rows"
            class="problem-table"
            row-key="id"
            @row-click="openProblem"
          >
            <el-table-column label="序号" width="72">
              <template #default="{ $index }">
                <span class="row-number mono">{{ String((pageNum - 1) * pageSize + $index + 1).padStart(2, '0') }}</span>
              </template>
            </el-table-column>
            <el-table-column label="题目" min-width="300">
              <template #default="{ row }">
                <div class="problem-cell">
                  <router-link class="problem-title" :to="`/problems/${row.id}`" @click.stop>
                    {{ row.title }}
                  </router-link>
                  <div class="problem-subline">
                    <span>{{ typeLabel(row.type) }}</span>
                    <span v-if="row.tags?.length">{{ row.tags[0].name }}</span>
                  </div>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="难度" width="96">
              <template #default="{ row }">
                <span class="difficulty-label" :class="difficultyTone(row.difficulty)">
                  {{ difficultyOf(row.difficulty).label }}
                </span>
              </template>
            </el-table-column>
            <el-table-column label="知识点" min-width="190">
              <template #default="{ row }">
                <div v-if="row.tags?.length" class="tag-list">
                  <span v-for="tag in row.tags.slice(0, 2)" :key="tag.id">{{ tag.name }}</span>
                  <span v-if="row.tags.length > 2" class="tag-more">+{{ row.tags.length - 2 }}</span>
                </div>
                <span v-else class="muted">未分类</span>
              </template>
            </el-table-column>
            <el-table-column width="124" align="right">
              <template #default="{ row }">
                <button class="row-action" type="button" @click.stop="openProblem(row)">
                  开始练习
                  <span aria-hidden="true">→</span>
                </button>
              </template>
            </el-table-column>
          </el-table>

          <div v-else class="state-panel">
            <div class="state-icon empty">0</div>
            <strong>没有找到符合条件的题目</strong>
            <p>换一个关键词，或清除当前筛选条件后再试。</p>
            <el-button @click="reset">查看全部题目</el-button>
          </div>
        </div>

        <div v-if="total > 0" class="catalog-footer">
          <span>第 {{ pageNum }} 页，共 {{ Math.ceil(total / pageSize) }} 页</span>
          <el-pagination
            background
            layout="prev, pager, next"
            :total="total"
            :page-size="pageSize"
            :current-page="pageNum"
            @current-change="changePage"
          />
        </div>
      </section>
    </div>
  </div>
</template>

<script setup>
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { listProblems, listTags } from '../../api/problem'
import { DIFFICULTIES, PROBLEM_TYPES, difficultyOf, typeLabel } from '../../utils/problem'
import { useScrollPreserver } from '../../utils/scroll'

const route = useRoute()
const router = useRouter()

const rows = ref([])
const tags = ref([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 10
const loading = ref(false)
const errorMessage = ref('')
const filtersOpen = ref(false)
const searchInput = ref(null)
const query = reactive({ keyword: '', difficulty: null, type: null, tagId: null })
const { preserveScroll } = useScrollPreserver()

const activeFilterCount = computed(() => [query.difficulty !== null, Boolean(query.type), query.tagId !== null].filter(Boolean).length)
const selectedTagName = computed(() => tags.value.find((tag) => tag.id === query.tagId)?.name || `知识点 #${query.tagId}`)

async function load() {
  loading.value = true
  errorMessage.value = ''
  try {
    const page = await listProblems({
      pageNum: pageNum.value,
      pageSize,
      keyword: query.keyword.trim() || undefined,
      difficulty: query.difficulty ?? undefined,
      type: query.type || undefined,
      tagId: query.tagId ?? undefined,
    })
    rows.value = page.records || []
    total.value = page.total || 0
  } catch (error) {
    rows.value = []
    total.value = 0
    errorMessage.value = error?.message || '请检查网络连接后重试'
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  filtersOpen.value = false
  load()
}

function reset() {
  Object.assign(query, { keyword: '', difficulty: null, type: null, tagId: null })
  search()
}

function setDifficulty(value) {
  query.difficulty = value
  search()
}

function clearKeyword() {
  query.keyword = ''
  search()
}

function clearType() {
  query.type = null
  search()
}

function clearTag() {
  query.tagId = null
  search()
}

async function changePage(page) {
  pageNum.value = page
  await preserveScroll(load)
}

function openProblem(row) {
  router.push(`/problems/${row.id}`)
}

function difficultyTone(value) {
  if (value === 1) return 'easy'
  if (value === 2) return 'medium'
  return 'hard'
}

async function focusSearchFromQuery() {
  if (route.query.focus !== 'search') return
  await nextTick()
  searchInput.value?.focus()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

watch(() => route.query.focus, focusSearchFromQuery)
onMounted(async () => {
  try {
    tags.value = await listTags()
  } catch {
    tags.value = []
  }
  await Promise.all([load(), focusSearchFromQuery()])
})
</script>

<style scoped>
.problem-page {
  width: min(1440px, calc(100% - 48px));
  margin: 0 auto;
  padding: 28px 0 52px;
}

.catalog-layout {
  display: grid;
  grid-template-columns: 224px minmax(0, 1fr);
  align-items: start;
  gap: 18px;
}

.filter-panel,
.catalog-panel {
  border: 1px solid var(--cl-border);
  border-radius: 10px;
  background: var(--cl-surface);
}

.filter-panel {
  position: sticky;
  top: calc(var(--cl-header-height) + 18px);
  overflow: hidden;
}

.filter-title {
  display: flex;
  padding: 18px 18px 14px;
  align-items: flex-start;
  justify-content: space-between;
  border-bottom: 1px solid var(--cl-border);
}

.filter-title div {
  display: grid;
  gap: 2px;
}

.filter-title strong {
  font-size: 14px;
}

.filter-title span {
  color: var(--cl-text-secondary);
  font-size: 11px;
}

.filter-title button {
  padding: 2px 0;
  border: 0;
  color: var(--cl-accent-dark);
  background: transparent;
  font-size: 12px;
  cursor: pointer;
}

.filter-section {
  display: grid;
  padding: 16px 18px;
  gap: 9px;
  border-bottom: 1px solid #eef0f3;
}

.filter-section label {
  color: #7b8492;
  font-size: 11px;
  font-weight: 700;
  letter-spacing: 0.06em;
}

.option-list {
  display: grid;
  gap: 4px;
}

.difficulty-options button {
  display: flex;
  min-height: 34px;
  padding: 0 9px;
  align-items: center;
  gap: 9px;
  border: 0;
  border-radius: 6px;
  color: #4e5868;
  background: transparent;
  font-size: 12px;
  cursor: pointer;
  text-align: left;
}

.difficulty-options button:hover {
  background: #f7f8fa;
}

.difficulty-options button.active {
  color: #2b3038;
  background: #f1f3f5;
  font-weight: 650;
}

.difficulty-dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.difficulty-dot.all { background: #98a2b3; }
.difficulty-dot.easy { background: #24936c; }
.difficulty-dot.medium { background: #d88920; }
.difficulty-dot.hard { background: #d94f4f; }

.filter-select {
  width: 100%;
}

.catalog-panel {
  min-width: 0;
  overflow: hidden;
}

.catalog-toolbar {
  display: flex;
  padding: 16px 18px;
  align-items: center;
  gap: 9px;
}

.search-box {
  display: flex;
  width: min(500px, 100%);
  height: 38px;
  padding: 0 9px 0 12px;
  align-items: center;
  gap: 8px;
  border: 1px solid var(--cl-border-strong);
  border-radius: 7px;
  background: #fff;
  transition: border-color 0.16s ease, box-shadow 0.16s ease;
}

.search-box:focus-within {
  border-color: var(--cl-accent);
  box-shadow: 0 0 0 3px rgba(233, 120, 18, 0.1);
}

.search-box svg {
  flex: 0 0 auto;
  width: 17px;
  height: 17px;
  color: #7f8997;
}

.search-box input {
  min-width: 0;
  height: 100%;
  flex: 1;
  border: 0;
  outline: 0;
  color: var(--cl-text);
  background: transparent;
  font-size: 13px;
}

.search-box input::-webkit-search-cancel-button {
  display: none;
}

.search-box > button {
  width: 24px;
  height: 24px;
  border: 0;
  border-radius: 4px;
  color: #7c8593;
  background: transparent;
  cursor: pointer;
  font-size: 18px;
  line-height: 1;
}

.search-box kbd {
  padding: 2px 6px;
  border: 1px solid #dfe3e8;
  border-radius: 4px;
  color: #8a94a3;
  background: #f8f9fa;
  font: 10px var(--cl-font-mono);
}

.search-button {
  height: 38px;
  padding: 0 17px;
  border: 1px solid var(--cl-accent);
  border-radius: 7px;
  color: #fff;
  background: var(--cl-accent);
  font-size: 13px;
  font-weight: 650;
  cursor: pointer;
}

.search-button:hover {
  background: #d86b0d;
}

.toolbar-count {
  display: flex;
  margin-left: auto;
  align-items: baseline;
  gap: 4px;
  color: var(--cl-text-secondary);
  font-size: 12px;
}

.toolbar-count strong {
  color: #27303b;
  font-size: 16px;
}

.active-filters {
  display: flex;
  padding: 0 18px 13px;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
}

.active-filters > span {
  color: #7c8593;
  font-size: 11px;
}

.active-filters button {
  padding: 4px 8px;
  border: 1px solid #eed8c3;
  border-radius: 5px;
  color: #7c4618;
  background: #fff7ef;
  font-size: 11px;
  cursor: pointer;
}

.active-filters b {
  margin-left: 3px;
  font-weight: 700;
}

.table-wrap {
  min-height: 420px;
  border-top: 1px solid var(--cl-border);
}

.problem-table {
  width: 100%;
  cursor: pointer;
}

.problem-table :deep(.el-table__row:last-child td.el-table__cell) {
  border-bottom: 0;
}

.problem-table :deep(.el-table__inner-wrapper::before) {
  display: none;
}

.problem-table :deep(td.el-table__cell) {
  height: 68px;
  padding: 9px 0;
}

.row-number {
  color: #9aa3af;
  font-size: 12px;
}

.problem-cell {
  display: grid;
  gap: 4px;
}

.problem-title {
  width: fit-content;
  max-width: 100%;
  overflow: hidden;
  color: #252b34;
  font-size: 14px;
  font-weight: 650;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.problem-title:hover {
  color: var(--cl-accent-dark);
}

.problem-subline {
  display: flex;
  align-items: center;
  gap: 9px;
  color: #8a93a0;
  font-size: 11px;
}

.problem-subline span + span::before {
  margin-right: 9px;
  color: #d4d9df;
  content: '·';
}

.difficulty-label {
  font-size: 12px;
  font-weight: 650;
}

.difficulty-label.easy { color: #16875f; }
.difficulty-label.medium { color: #b86a0f; }
.difficulty-label.hard { color: #cd4444; }

.tag-list {
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.tag-list span {
  padding: 3px 7px;
  border-radius: 4px;
  color: #5f6876;
  background: #f2f4f6;
  font-size: 11px;
  white-space: nowrap;
}

.tag-list .tag-more {
  color: #8a93a0;
  background: transparent;
}

.muted {
  color: #9aa3af;
  font-size: 12px;
}

.row-action {
  display: inline-flex;
  padding: 6px 0;
  align-items: center;
  gap: 5px;
  border: 0;
  color: var(--cl-accent-dark);
  background: transparent;
  font-size: 12px;
  font-weight: 650;
  cursor: pointer;
}

.row-action span {
  transition: transform 0.16s ease;
}

.problem-table :deep(.el-table__row:hover) .row-action span {
  transform: translateX(3px);
}

.loading-table {
  padding: 0 18px;
}

.loading-row {
  display: grid;
  grid-template-columns: 36px minmax(220px, 1fr) 70px 90px;
  height: 68px;
  align-items: center;
  gap: 24px;
  border-bottom: 1px solid #f0f2f4;
}

.loading-row div {
  display: grid;
  gap: 7px;
}

.loading-row span {
  display: block;
  height: 11px;
}

.loading-row .number { width: 24px; }
.loading-row .title { width: min(310px, 80%); }
.loading-row .subtitle { width: 120px; height: 8px; }
.loading-row .short { width: 58px; }

.state-panel {
  display: flex;
  min-height: 420px;
  padding: 36px 20px;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  text-align: center;
}

.state-icon {
  display: grid;
  width: 42px;
  height: 42px;
  margin-bottom: 13px;
  place-items: center;
  border-radius: 50%;
  color: #b95800;
  background: var(--cl-accent-soft);
  font: 700 18px var(--cl-font-mono);
}

.state-icon.empty {
  color: #6e7785;
  background: #f1f3f5;
}

.state-panel strong {
  font-size: 15px;
}

.state-panel p {
  max-width: 420px;
  margin: 6px 0 16px;
  color: var(--cl-text-secondary);
  font-size: 13px;
}

.catalog-footer {
  display: flex;
  padding: 14px 18px;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  border-top: 1px solid var(--cl-border);
  color: var(--cl-text-secondary);
  font-size: 12px;
}

.mobile-filter-trigger {
  display: none;
}

@media (max-width: 820px) {
  .problem-page {
    width: min(100% - 28px, 1440px);
    padding: 20px 0 40px;
  }

  .catalog-layout {
    display: block;
  }

  .mobile-filter-trigger {
    display: flex;
    width: 100%;
    min-height: 42px;
    margin-bottom: 10px;
    padding: 0 13px;
    align-items: center;
    justify-content: space-between;
    border: 1px solid var(--cl-border);
    border-radius: 8px;
    color: #3f4753;
    background: #fff;
    font-size: 13px;
    font-weight: 650;
  }

  .mobile-filter-trigger span:last-child {
    color: var(--cl-text-secondary);
    font-size: 11px;
    font-weight: 500;
  }

  .filter-panel {
    position: static;
    display: none;
    margin-bottom: 12px;
  }

  .filter-panel.open {
    display: block;
  }

  .option-list {
    grid-template-columns: repeat(4, minmax(0, 1fr));
  }
}

@media (max-width: 620px) {
  .catalog-toolbar {
    flex-wrap: wrap;
  }

  .search-box {
    width: 100%;
  }

  .search-button {
    flex: 1;
  }

  .toolbar-count {
    margin-left: 0;
  }

  .search-box kbd {
    display: none;
  }

  .catalog-footer {
    align-items: flex-start;
    flex-direction: column;
  }

  .option-list {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
