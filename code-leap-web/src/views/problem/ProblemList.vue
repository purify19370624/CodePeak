<template>
  <div class="problem-page">
    <SnowfallEffect />
    <ThemeToggle />

    <div class="catalog-shell">
      <aside class="side-rail">
        <div class="rail-inner">
          <router-link class="rail-brand" to="/" aria-label="CodeLeap 首页">
            <svg viewBox="0 0 24 24" fill="none" aria-hidden="true">
              <path d="M8.4 7 3.8 12l4.6 5M15.6 7l4.6 5-4.6 5M13.7 5.5l-3.4 13" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round" />
            </svg>
            <strong>CodeLeap</strong>
          </router-link>

          <nav class="rail-nav" aria-label="学习导航">
            <router-link :class="{ active: !analyticsView && !recommendationView }" to="/">
              <svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M4 4.5h12v11H4zM4 8h12M8 4.5v11" stroke="currentColor" stroke-width="1.5" /></svg>
              题目
            </router-link>
            <router-link :class="{ active: analyticsView }" :to="{ path: '/', query: { view: 'analytics' } }">
              <svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="M4 16V9m4 7V5m4 11v-4m4 4V7" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" /></svg>
              学情分析
            </router-link>
            <router-link :class="{ active: recommendationView }" :to="{ path: '/', query: { view: 'recommendation' } }">
              <svg viewBox="0 0 20 20" fill="none" aria-hidden="true"><path d="m10 3 1.7 3.5 3.8.5-2.8 2.7.7 3.8L10 11.7l-3.4 1.8.7-3.8L4.5 7l3.8-.5z" stroke="currentColor" stroke-width="1.5" stroke-linejoin="round" /></svg>
              推荐练习
            </router-link>
          </nav>

          <div class="rail-divider" />
          <section class="my-lists" aria-labelledby="my-lists-title">
            <header>
              <button
                class="lists-toggle"
                type="button"
                aria-controls="favorite-folders-panel"
                :aria-expanded="listsExpanded"
                @click="listsExpanded = !listsExpanded"
              >
                <h2 id="my-lists-title">我的题单</h2>
                <span>{{ favoriteCount }}</span>
                <svg :class="{ open: listsExpanded }" viewBox="0 0 16 16" fill="none" aria-hidden="true">
                  <path d="m4 6 4 4 4-4" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round" />
                </svg>
              </button>
              <button class="add-folder-button" type="button" aria-label="新建收藏夹" title="新建收藏夹" @click="openNewFolder(null)">＋</button>
            </header>
            <div
              id="favorite-folders-panel"
              class="lists-collapse"
              :class="{ open: listsExpanded }"
              :aria-hidden="!listsExpanded"
              :inert="!listsExpanded ? '' : null"
            >
              <div class="lists-collapse-inner">
                <div v-for="folder in favoriteFolders" :key="folder.id" class="favorite-folder">
                  <div class="folder-heading">
                    <button
                      class="folder-toggle"
                      type="button"
                      :aria-expanded="expandedFolderIds.has(folder.id)"
                      @click="toggleFolder(folder.id)"
                    >
                      <svg :class="{ open: expandedFolderIds.has(folder.id) }" viewBox="0 0 14 14" fill="none" aria-hidden="true">
                        <path d="m5 3 4 4-4 4" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" />
                      </svg>
                      <strong>{{ folder.name }}</strong>
                      <span>{{ folder.problemCount }}</span>
                    </button>
                    <button
                      class="folder-delete"
                      type="button"
                      :disabled="deletingFolderId === folder.id"
                      :aria-label="`删除收藏夹 ${folder.name}`"
                      :title="deletingFolderId === folder.id ? '正在删除' : '删除收藏夹'"
                      @click="deleteFolder(folder)"
                    >
                      <svg viewBox="0 0 16 16" fill="none" aria-hidden="true">
                        <path d="M3.5 5h9M6 5V3.5h4V5m-5 0 .5 7.5h5L11 5M6.5 7v3.5M9.5 7v3.5" stroke="currentColor" stroke-width="1.2" stroke-linecap="round" stroke-linejoin="round" />
                      </svg>
                    </button>
                  </div>
                  <div class="folder-collapse" :class="{ open: expandedFolderIds.has(folder.id) }">
                    <div class="folder-collapse-inner">
                      <div v-if="folder.problems.length" class="favorite-list">
                        <div v-for="item in folder.problems" :key="item.id" class="favorite-item">
                          <router-link :to="`/problems/${item.id}`">
                            <i :class="difficultyTone(item.difficulty)" />
                            <span><template v-if="item.problemNo != null">#{{ item.problemNo }} </template>{{ item.title }}</span>
                          </router-link>
                          <button
                            type="button"
                            :disabled="favoritePendingKey === `${folder.id}:${item.id}`"
                            :aria-label="`从 ${folder.name} 移除 ${item.title}`"
                            title="从收藏夹移除"
                            @click="removeFromFolder(folder, item)"
                          >×</button>
                        </div>
                      </div>
                      <p v-else class="favorite-empty">暂无题目</p>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </section>
        </div>
      </aside>

      <main class="catalog-main">
        <div class="catalog-body">
          <header class="catalog-actions">
            <button class="mobile-menu-button" type="button" aria-label="打开导航" @click="mobileMenuOpen = true">
              <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><path d="M5 7h14M5 12h14M5 17h14" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" /></svg>
            </button>
            <router-link class="mobile-brand" to="/">CodeLeap</router-link>
            <div class="catalog-actions-right">
              <a v-if="store.isAdmin" class="admin-workspace-link" :href="adminPortalUrl('/admin')">
                管理后台
              </a>
              <el-dropdown trigger="click" @command="onUserCommand">
                <button class="action-user" type="button" aria-label="打开用户菜单">
                  <el-avatar :size="32" :src="store.user?.avatar">{{ userInitial }}</el-avatar>
                  <span>{{ displayName }}</span>
                  <svg viewBox="0 0 16 16" fill="none" aria-hidden="true"><path d="m4 6 4 4 4-4" stroke="currentColor" stroke-width="1.5" stroke-linecap="round" stroke-linejoin="round" /></svg>
                </button>
                <template #dropdown>
                  <el-dropdown-menu>
                    <el-dropdown-item command="profile">个人主页</el-dropdown-item>
                    <el-dropdown-item v-if="store.isAdmin" command="admin">管理后台</el-dropdown-item>
                    <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
                  </el-dropdown-menu>
                </template>
              </el-dropdown>
            </div>
          </header>

          <AnalyticsOverview v-if="analyticsView" class="embedded-analytics" />
          <RecommendationList v-else-if="recommendationView" class="embedded-recommendation" />

          <div v-else class="workspace-columns">
            <section class="problem-center">
              <div class="problem-tools">
                <div class="search-box">
                  <svg viewBox="0 0 24 24" fill="none" aria-hidden="true"><circle cx="11" cy="11" r="6.5" stroke="currentColor" stroke-width="1.8" /><path d="m16 16 4.2 4.2" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" /></svg>
                  <input ref="searchInput" v-model="query.keyword" type="search" placeholder="搜索题目" aria-label="搜索题目" @keyup.enter="search">
                  <button v-if="query.keyword" type="button" aria-label="清空搜索" @click="clearKeyword">×</button>
                </div>
                <button class="search-action" type="button" @click="search">搜索</button>
                <el-select v-model="query.difficulty" placeholder="难度" clearable class="difficulty-select" aria-label="筛选难度" @change="search">
                  <el-option v-for="item in DIFFICULTIES" :key="item.value" :label="item.label" :value="item.value" />
                </el-select>
                <el-select v-model="query.tagId" placeholder="知识点" clearable filterable class="tag-select" aria-label="筛选知识点" @change="search">
                  <el-option v-for="tag in tags" :key="tag.id" :label="tag.name" :value="tag.id" />
                </el-select>
                <button v-if="activeFilterCount" class="reset-button" type="button" @click="reset">重置筛选</button>
              </div>

              <div v-if="activeFilterCount" class="active-filters">
                <button v-if="query.difficulty !== null" type="button" @click="setDifficulty(null)">{{ difficultyOf(query.difficulty).label }} <b>×</b></button>
                <button v-if="query.tagId !== null" type="button" @click="setTag(null)">{{ selectedTagName }} <b>×</b></button>
              </div>

              <div
                ref="problemListViewport"
                class="problem-list-viewport"
                @scroll.passive="handleListScroll"
              >
              <div v-if="loading && !rows.length" class="loading-list" aria-label="题目加载中">
                <div v-for="item in 8" :key="item">
                  <span class="cl-skeleton dot" /><span class="cl-skeleton number" />
                  <span class="cl-skeleton title" /><span class="cl-skeleton tag" />
                  <span class="cl-skeleton short" />
                </div>
              </div>

              <div v-else-if="errorMessage" class="list-state">
                <strong>题目列表暂时没有加载出来</strong>
                <p>{{ errorMessage }}</p>
                <el-button type="primary" @click="load">重新加载</el-button>
              </div>

              <div v-else-if="rows.length" class="problem-list">
                <div class="list-head" aria-hidden="true">
                  <span /><span>#</span><span>题目</span><span class="head-tags">标签</span><span>难度</span><span class="head-arrow" />
                </div>
                <div
                  v-for="(row, index) in rows"
                  :key="row.id"
                  class="problem-row"
                  role="link"
                  tabindex="0"
                  @click="openProblem(row)"
                  @keydown.enter="openProblem(row)"
                >
                  <span class="status-dot" title="待尝试" aria-label="待尝试" />
                  <span class="row-number">{{ row.problemNo ?? Math.max(1, total - index) }}.</span>
                  <div class="row-title-wrap">
                    <router-link class="problem-title" :to="`/problems/${row.id}`" @click.stop>{{ row.title }}</router-link>
                  </div>
                  <div v-if="row.tags?.length" class="row-tags" :title="row.tags.map((tag) => tag.name).join('、')">
                    <span v-for="tag in row.tags.slice(0, 2)" :key="tag.id || tag.name">{{ tag.name }}</span>
                    <span v-if="row.tags.length > 2" class="tag-more">+{{ row.tags.length - 2 }}</span>
                  </div>
                  <span v-else class="row-tags empty">—</span>
                  <span class="difficulty-label" :class="difficultyTone(row.difficulty)">{{ difficultyOf(row.difficulty).label }}</span>
                  <el-popover trigger="click" placement="bottom-end" :width="220" popper-class="favorite-folder-popper">
                    <template #reference>
                      <button
                        class="favorite-button"
                        :class="{ active: isFavorite(row.id) }"
                        type="button"
                        :aria-label="isFavorite(row.id) ? `管理 ${row.title} 的收藏夹` : `收藏 ${row.title}`"
                        :title="isFavorite(row.id) ? '管理收藏夹' : '加入我的题单'"
                        @click.stop
                      >{{ isFavorite(row.id) ? '★' : '☆' }}</button>
                    </template>
                    <div class="folder-picker" @click.stop>
                      <strong>加入收藏夹</strong>
                      <button
                        v-for="folder in favoriteFolders"
                        :key="folder.id"
                        type="button"
                        :class="{ selected: folderHasProblem(folder, row.id) }"
                        :disabled="favoritePendingKey === `${folder.id}:${row.id}`"
                        @click="toggleProblemInFolder(row, folder)"
                      >
                        <i>{{ folderHasProblem(folder, row.id) ? '✓' : '' }}</i>
                        <span>{{ folder.name }}</span>
                        <small>{{ folder.problemCount }}</small>
                      </button>
                      <button class="create-folder-option" type="button" @click="openNewFolder(row)">
                        <i>＋</i><span>新建收藏夹</span>
                      </button>
                    </div>
                  </el-popover>
                </div>
              </div>

              <div v-else class="list-state">
                <strong>没有找到符合条件的题目</strong>
                <p>换一个关键词，或放宽当前筛选条件后再试试。</p>
                <el-button @click="reset">查看全部题目</el-button>
              </div>

              <footer v-if="total > 0" ref="loadMoreTrigger" class="list-footer" aria-live="polite">
                <span class="list-count">已显示 {{ rows.length }} / {{ total }} 题</span>
                <button v-if="loadMoreError" class="load-more-retry" type="button" @click="retryLoadMore">
                  加载失败，点击重试
                </button>
                <span v-else-if="loadingMore" class="load-more-state">
                  <i aria-hidden="true" />正在加载更多题目…
                </span>
                <span v-else-if="!hasMore" class="load-more-state finished">已经到底了</span>
                <span v-else class="load-more-state">继续向下滚动加载更多</span>
              </footer>
              </div>
            </section>

            <aside class="right-rail">
              <section class="daily-card">
                <header>
                  <div><strong>每日 {{ dailyProblem?.limitN || 1 }} 题</strong><span>{{ todayLabel }}</span></div>
                </header>
                <div class="mini-calendar" aria-label="本月日历">
                  <span v-for="weekday in weekdays" :key="weekday" class="weekday">{{ weekday }}</span>
                  <span
                    v-for="(cell, index) in calendarCells"
                    :key="index"
                    :class="{
                      blank: !cell,
                      today: cell?.day === todayDate,
                      'has-submission': cell?.hasSubmission,
                      'no-submission': cell?.showStatus && !cell.hasSubmission,
                    }"
                  >
                    <template v-if="cell">
                      <b>{{ cell.day }}</b>
                      <i v-if="cell.showStatus" class="calendar-status-dot" />
                    </template>
                  </span>
                </div>
                <div v-if="dailyProblem" class="daily-body">
                  <span class="difficulty-label" :class="difficultyTone(dailyProblem.difficulty)">{{ difficultyOf(dailyProblem.difficulty).label }}</span>
                  <h2>{{ dailyProblem.title }}</h2>
                  <div class="daily-meta">
                    <span v-if="dailyProblem.problemNo != null" class="daily-number">#{{ dailyProblem.problemNo }}</span>
                    <span v-for="tag in dailyProblem.tags?.slice(0, 3)" :key="tag">{{ tag }}</span>
                    <span v-if="dailyProblem.tags?.length > 3" class="daily-tag-more">+{{ dailyProblem.tags.length - 3 }}</span>
                  </div>
                  <div v-if="dailyProblem.recommendations?.length > 1" class="daily-alternates">
                    <span>同组推荐</span>
                    <button v-for="item in dailyProblem.recommendations.slice(1)" :key="item.id" type="button" @click="openProblem(item)">
                      <b><template v-if="item.problemNo != null">#{{ item.problemNo }} </template>{{ item.title }}</b><em :class="difficultyTone(item.difficulty)">{{ difficultyOf(item.difficulty).label }}</em>
                    </button>
                  </div>
                  <button class="daily-start" type="button" @click="openProblem(dailyProblem)">开始答题</button>
                </div>
                <div v-else class="daily-placeholder">{{ dailyLoading ? '正在生成今日推荐' : '今日题目准备中' }}</div>
              </section>

            </aside>
          </div>
        </div>
      </main>
    </div>

    <el-drawer v-model="mobileMenuOpen" direction="ltr" size="min(86vw, 310px)" :with-header="false">
      <div class="mobile-panel">
        <router-link class="mobile-panel-brand" to="/" @click="mobileMenuOpen = false">CodeLeap</router-link>
        <nav class="mobile-panel-nav" aria-label="移动端导航">
          <router-link to="/" @click="mobileMenuOpen = false">题目</router-link>
          <router-link to="/diagnosis" @click="mobileMenuOpen = false">错题本</router-link>
          <router-link :class="{ active: analyticsView }" :to="{ path: '/', query: { view: 'analytics' } }" @click="mobileMenuOpen = false">学情分析</router-link>
          <router-link :class="{ active: recommendationView }" :to="{ path: '/', query: { view: 'recommendation' } }" @click="mobileMenuOpen = false">推荐练习</router-link>
          <router-link to="/profile" @click="mobileMenuOpen = false">个人主页</router-link>
          <a v-if="store.isAdmin" :href="adminPortalUrl('/admin')" @click="mobileMenuOpen = false">管理后台</a>
        </nav>
        <section class="mobile-panel-favorites">
          <h3>我的题单 <span>{{ favoriteCount }}</span></h3>
          <div v-for="folder in favoriteFolders" :key="folder.id" class="mobile-folder-group">
            <h4>
              <span class="mobile-folder-name">{{ folder.name }} <i>{{ folder.problemCount }}</i></span>
              <button
                type="button"
                :disabled="deletingFolderId === folder.id"
                :aria-label="`删除收藏夹 ${folder.name}`"
                @click="deleteFolder(folder)"
              >
                删除
              </button>
            </h4>
            <router-link v-for="item in folder.problems" :key="item.id" :to="`/problems/${item.id}`" @click="mobileMenuOpen = false">
              <i :class="difficultyTone(item.difficulty)" /><template v-if="item.problemNo != null">#{{ item.problemNo }} </template>{{ item.title }}
            </router-link>
            <p v-if="!folder.problems.length">暂无题目</p>
          </div>
        </section>
        <button class="mobile-logout" type="button" @click="onUserCommand('logout')">退出登录</button>
      </div>
    </el-drawer>

    <el-dialog v-model="folderDialogOpen" title="新建收藏夹" width="min(92vw, 380px)" append-to-body>
      <el-input
        v-model="newFolderName"
        maxlength="50"
        show-word-limit
        placeholder="输入收藏夹名称"
        @keyup.enter="submitNewFolder"
      />
      <template #footer>
        <el-button @click="folderDialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="creatingFolder" @click="submitNewFolder">创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup>
import { computed, defineAsyncComponent, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import SnowfallEffect from '../../components/SnowfallEffect.vue'
import ThemeToggle from '../../components/ThemeToggle.vue'
import { getActivityHeatmap } from '../../api/activity'
import {
  addFavoriteToFolder,
  createFavoriteFolder,
  deleteFavoriteFolder,
  getDailyProblem,
  listFavoriteFolders,
  listProblems,
  listTags,
  removeFavoriteFromFolder,
} from '../../api/problem'
import { useUserStore } from '../../stores/user'
import { adminPortalUrl } from '../../utils/portal'
import { DIFFICULTIES, difficultyOf } from '../../utils/problem'

const AnalyticsOverview = defineAsyncComponent(() => import('../analytics/AnalyticsOverview.vue'))
const RecommendationList = defineAsyncComponent(() => import('../recommendation/RecommendationList.vue'))

const route = useRoute()
const router = useRouter()
const store = useUserStore()
const rows = ref([])
const tags = ref([])
const dailyProblem = ref(null)
const dailyLoading = ref(true)
const total = ref(0)
const pageNum = ref(1)
const pageSize = 12
const loading = ref(false)
const loadingMore = ref(false)
const errorMessage = ref('')
const loadMoreError = ref('')
const loadMoreTrigger = ref(null)
const problemListViewport = ref(null)
const searchInput = ref(null)
const mobileMenuOpen = ref(false)
const favoriteFolders = ref([])
const favoritePendingKey = ref('')
const listsExpanded = ref(true)
const expandedFolderIds = ref(new Set())
const foldersInitialized = ref(false)
const folderDialogOpen = ref(false)
const newFolderName = ref('')
const pendingFolderProblemId = ref(null)
const creatingFolder = ref(false)
const deletingFolderId = ref(null)
const query = reactive({ keyword: '', difficulty: null, tagId: null })
let requestSequence = 0
let catalogLoaded = false

const displayName = computed(() => store.user?.nickname || store.user?.username || '用户')
const userInitial = computed(() => displayName.value.slice(0, 1).toUpperCase())
const activeFilterCount = computed(() => [query.difficulty !== null, query.tagId !== null && query.tagId !== ''].filter(Boolean).length)
const selectedTagName = computed(() => tags.value.find((tag) => tag.id === query.tagId)?.name || `知识点 #${query.tagId}`)
const analyticsView = computed(() => route.query.view === 'analytics')
const recommendationView = computed(() => route.query.view === 'recommendation')
const favoriteIds = computed(() => new Set(
  favoriteFolders.value.flatMap((folder) => folder.problems.map((item) => item.id)),
))
const favoriteCount = computed(() => favoriteIds.value.size)
const hasMore = computed(() => total.value > 0 && pageNum.value * pageSize < total.value)
const todayLabel = new Intl.DateTimeFormat('zh-CN', { month: 'long', day: 'numeric' }).format(new Date())
const todayDate = new Date().getDate()
const weekdays = ['日', '一', '二', '三', '四', '五', '六']
const monthSubmissionDates = ref(new Set())
const calendarStatusLoaded = ref(false)
const calendarCells = computed(() => {
  const now = new Date()
  const firstWeekday = new Date(now.getFullYear(), now.getMonth(), 1).getDay()
  const days = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const dates = Array.from({ length: days }, (_, index) => {
    const day = index + 1
    const date = `${now.getFullYear()}-${month}-${String(day).padStart(2, '0')}`
    return {
      day,
      showStatus: calendarStatusLoaded.value && day <= todayDate,
      hasSubmission: monthSubmissionDates.value.has(date),
    }
  })
  return [...Array.from({ length: firstWeekday }, () => null), ...dates]
})

async function load() {
  const sequence = ++requestSequence
  loading.value = true
  loadingMore.value = false
  errorMessage.value = ''
  loadMoreError.value = ''
  pageNum.value = 1
  rows.value = []
  total.value = 0
  if (problemListViewport.value) problemListViewport.value.scrollTop = 0
  try {
    const page = await listProblems({
      pageNum: 1,
      pageSize,
      keyword: query.keyword.trim() || undefined,
      difficulty: query.difficulty ?? undefined,
      type: 'PROGRAMMING',
      tagId: query.tagId === '' ? undefined : (query.tagId ?? undefined),
    })
    if (sequence !== requestSequence) return
    rows.value = page.records || []
    total.value = page.total || 0
  } catch (error) {
    if (sequence !== requestSequence) return
    errorMessage.value = error?.message || '请检查网络连接后重试'
  } finally {
    if (sequence === requestSequence) {
      loading.value = false
      await nextTick()
      loadMoreIfNearViewport()
    }
  }
}

async function loadMore() {
  if (loading.value || loadingMore.value || !hasMore.value || loadMoreError.value) return
  const sequence = requestSequence
  const nextPage = pageNum.value + 1
  loadingMore.value = true
  loadMoreError.value = ''
  try {
    const page = await listProblems({
      pageNum: nextPage,
      pageSize,
      keyword: query.keyword.trim() || undefined,
      difficulty: query.difficulty ?? undefined,
      type: 'PROGRAMMING',
      tagId: query.tagId === '' ? undefined : (query.tagId ?? undefined),
    })
    if (sequence !== requestSequence) return
    const knownIds = new Set(rows.value.map((row) => row.id))
    const incoming = (page.records || []).filter((row) => !knownIds.has(row.id))
    rows.value = [...rows.value, ...incoming]
    total.value = page.total ?? total.value
    pageNum.value = nextPage
  } catch (error) {
    if (sequence !== requestSequence) return
    loadMoreError.value = error?.message || '更多题目加载失败，请重试'
  } finally {
    if (sequence === requestSequence) {
      loadingMore.value = false
      await nextTick()
      loadMoreIfNearViewport()
    }
  }
}

function loadMoreIfNearViewport() {
  if (loading.value || loadingMore.value || !hasMore.value || loadMoreError.value) return
  const viewport = problemListViewport.value
  const trigger = loadMoreTrigger.value
  if (viewport && trigger
    && trigger.getBoundingClientRect().top <= viewport.getBoundingClientRect().bottom + 160) {
    loadMore()
  }
}

function handleListScroll() {
  loadMoreIfNearViewport()
}

function retryLoadMore() {
  loadMoreError.value = ''
  loadMore()
}

async function loadDailyProblem() {
  dailyLoading.value = true
  try {
    dailyProblem.value = await getDailyProblem()
  } catch {
    dailyProblem.value = null
  } finally {
    dailyLoading.value = false
  }
}

async function loadActivityCalendar() {
  try {
    const heatmap = await getActivityHeatmap()
    monthSubmissionDates.value = new Set(
      (heatmap?.days || []).filter((day) => day.count > 0).map((day) => day.date),
    )
  } catch {
    monthSubmissionDates.value = new Set()
  } finally {
    calendarStatusLoaded.value = true
  }
}

async function loadFavoriteFolders() {
  try {
    const folders = await listFavoriteFolders()
    favoriteFolders.value = folders || []
    if (!foldersInitialized.value) {
      const next = new Set()
      if (favoriteFolders.value[0]) next.add(favoriteFolders.value[0].id)
      expandedFolderIds.value = next
      foldersInitialized.value = true
    }
  } catch {
    favoriteFolders.value = []
  }
}

function isFavorite(problemId) {
  return favoriteIds.value.has(problemId)
}

function folderHasProblem(folder, problemId) {
  return folder.problems.some((item) => item.id === problemId)
}

function toggleFolder(folderId) {
  const next = new Set(expandedFolderIds.value)
  if (next.has(folderId)) next.delete(folderId)
  else next.add(folderId)
  expandedFolderIds.value = next
}

async function toggleProblemInFolder(row, folder) {
  const key = `${folder.id}:${row.id}`
  if (favoritePendingKey.value === key) return
  favoritePendingKey.value = key
  try {
    if (folderHasProblem(folder, row.id)) {
      await removeFavoriteFromFolder(folder.id, row.id)
    } else {
      await addFavoriteToFolder(folder.id, row.id)
      const next = new Set(expandedFolderIds.value)
      next.add(folder.id)
      expandedFolderIds.value = next
    }
    await loadFavoriteFolders()
  } catch {
    // 请求层已经显示错误提示，保留当前收藏状态。
  } finally {
    favoritePendingKey.value = ''
  }
}

async function removeFromFolder(folder, item) {
  await toggleProblemInFolder(item, folder)
}

async function deleteFolder(folder) {
  if (deletingFolderId.value === folder.id) return
  const detail = folder.problemCount
    ? `收藏夹中的 ${folder.problemCount} 道题会从该收藏夹移除，题目本身不会被删除。`
    : '删除后无法恢复。'
  try {
    await ElMessageBox.confirm(`确定删除收藏夹「${folder.name}」？${detail}`, '删除收藏夹', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  deletingFolderId.value = folder.id
  try {
    await deleteFavoriteFolder(folder.id)
    const next = new Set(expandedFolderIds.value)
    next.delete(folder.id)
    expandedFolderIds.value = next
    ElMessage.success('收藏夹已删除')
    await loadFavoriteFolders()
  } catch {
    // 请求层负责展示错误，保留当前收藏夹。
  } finally {
    deletingFolderId.value = null
  }
}

function openNewFolder(problem) {
  pendingFolderProblemId.value = problem?.id ?? null
  newFolderName.value = ''
  folderDialogOpen.value = true
}

async function submitNewFolder() {
  const name = newFolderName.value.trim()
  if (!name) {
    ElMessage.warning('请输入收藏夹名称')
    return
  }
  creatingFolder.value = true
  try {
    const folder = await createFavoriteFolder(name)
    if (pendingFolderProblemId.value !== null) {
      await addFavoriteToFolder(folder.id, pendingFolderProblemId.value)
    }
    const next = new Set(expandedFolderIds.value)
    next.add(folder.id)
    expandedFolderIds.value = next
    listsExpanded.value = true
    folderDialogOpen.value = false
    await loadFavoriteFolders()
  } catch {
    // 创建失败的提示由请求层统一处理。
  } finally {
    creatingFolder.value = false
    pendingFolderProblemId.value = null
  }
}

function search() {
  pageNum.value = 1
  load()
}

function reset() {
  Object.assign(query, { keyword: '', difficulty: null, tagId: null })
  search()
}

function setDifficulty(value) {
  query.difficulty = value
  search()
}

function setTag(value) {
  query.tagId = value
  search()
}

function clearKeyword() {
  query.keyword = ''
  search()
}

function openProblem(row) {
  router.push(`/problems/${row.id}`)
}

function difficultyTone(value) {
  if (value === 1) return 'easy'
  if (value === 2) return 'medium'
  return 'hard'
}

async function focusProblemSearch() {
  searchInput.value?.focus()
  searchInput.value?.scrollIntoView({ behavior: 'smooth', block: 'center' })
}

async function focusSearchFromQuery() {
  if (route.query.focus !== 'search') return
  await nextTick()
  await focusProblemSearch()
}

async function onUserCommand(command) {
  mobileMenuOpen.value = false
  if (command === 'profile') router.push('/profile')
  else if (command === 'admin') window.location.assign(adminPortalUrl('/admin'))
  else if (command === 'logout') {
    await store.logout()
    await router.push('/login')
  }
}

async function loadCatalogData() {
  if (catalogLoaded) return
  catalogLoaded = true
  try {
    tags.value = await listTags()
  } catch {
    tags.value = []
  }
  await Promise.all([load(), loadDailyProblem(), loadActivityCalendar(), focusSearchFromQuery()])
}

watch(() => route.query.focus, focusSearchFromQuery)
watch([analyticsView, recommendationView], ([showAnalytics, showRecommendation]) => {
  if (!showAnalytics && !showRecommendation) loadCatalogData()
})
onMounted(async () => {
  const favorites = loadFavoriteFolders()
  if (!analyticsView.value && !recommendationView.value) await Promise.all([favorites, loadCatalogData()])
  else await favorites
})
</script>

<style scoped>
.problem-page {
  position: relative;
  min-height: 100vh;
  isolation: isolate;
  color: #2f3338;
  background: #fff;
}

.problem-page :deep(.snowfall-canvas) {
  top: 0;
  height: 100vh;
}

.catalog-shell {
  position: relative;
  z-index: 2;
  display: grid;
  min-height: 100vh;
  grid-template-columns: 264px minmax(0, 1fr);
}

.side-rail {
  position: sticky;
  top: 0;
  height: 100vh;
  border-right: 1px solid #eceef0;
  background: rgba(255, 255, 255, 0.96);
}

.rail-inner {
  display: flex;
  height: 100%;
  padding: 16px 14px 14px;
  flex-direction: column;
  overflow-y: auto;
  scrollbar-width: thin;
}

.rail-brand {
  display: flex;
  min-height: 42px;
  padding: 0 8px;
  align-items: center;
  gap: 8px;
  color: #222;
}

.rail-brand svg {
  width: 25px;
  height: 25px;
  color: #ffa116;
}

.rail-brand strong {
  font-size: 20px;
  font-weight: 700;
  letter-spacing: -0.045em;
}

.rail-nav {
  display: grid;
  margin-top: 13px;
  gap: 3px;
}

.rail-nav a {
  display: flex;
  min-height: 43px;
  padding: 0 13px;
  align-items: center;
  gap: 11px;
  border-radius: 6px;
  color: #444950;
  font-size: 14px;
  font-weight: 550;
}

.rail-nav a svg {
  width: 19px;
  height: 19px;
}

.rail-nav a:hover {
  background: #f6f7f9;
}

.rail-nav a.active {
  color: #202327;
  background: #f0f2f5;
  font-weight: 650;
}

.rail-divider {
  height: 1px;
  margin: 14px 9px 12px;
  background: #e9ebee;
}

.my-lists {
  min-height: 0;
  padding: 1px 2px 0;
}

.my-lists > header {
  display: flex;
  min-height: 32px;
  align-items: center;
  gap: 3px;
}

.lists-toggle {
  display: flex;
  min-width: 0;
  height: 32px;
  padding: 0 4px 0 8px;
  flex: 1;
  align-items: center;
  gap: 6px;
  border: 0;
  border-radius: 5px;
  background: transparent;
  cursor: pointer;
}

.lists-toggle:hover { background: #f5f6f8; }

.lists-toggle h2 {
  margin: 0;
  color: #4e555d;
  font-size: 13px;
  font-weight: 650;
}

.lists-toggle span {
  display: grid;
  min-width: 20px;
  height: 20px;
  padding: 0 5px;
  place-items: center;
  border-radius: 10px;
  color: #7b838c;
  background: #eef1f4;
  font-size: 10px;
  font-variant-numeric: tabular-nums;
}

.lists-toggle svg {
  width: 13px;
  height: 13px;
  margin-left: auto;
  color: #9299a1;
  transition: transform 0.2s ease;
}

.lists-toggle svg.open { transform: rotate(180deg); }

.add-folder-button {
  width: 28px;
  height: 28px;
  padding: 0;
  flex: 0 0 auto;
  border: 0;
  border-radius: 5px;
  color: #727a83;
  background: transparent;
  cursor: pointer;
  font-size: 17px;
}

.add-folder-button:hover { color: #222; background: #eef1f4; }

.lists-collapse,
.folder-collapse {
  display: grid;
  grid-template-rows: 0fr;
  opacity: 0;
  transition: grid-template-rows 0.22s ease, opacity 0.16s ease;
}

.lists-collapse.open,
.folder-collapse.open {
  grid-template-rows: 1fr;
  opacity: 1;
}

.lists-collapse-inner,
.folder-collapse-inner {
  min-height: 0;
  overflow: hidden;
}

.favorite-folder + .favorite-folder {
  margin-top: 2px;
}

.folder-heading {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: 2px;
}

.folder-toggle {
  display: flex;
  min-width: 0;
  min-height: 32px;
  padding: 0 5px;
  flex: 1;
  align-items: center;
  gap: 5px;
  border: 0;
  border-radius: 5px;
  color: #606871;
  background: transparent;
  cursor: pointer;
  text-align: left;
}

.folder-toggle:hover { background: #f3f5f7; }

.folder-toggle svg {
  width: 12px;
  height: 12px;
  flex: 0 0 auto;
  color: #949ba3;
  transition: transform 0.18s ease;
}

.folder-toggle svg.open { transform: rotate(90deg); }
.folder-toggle strong { min-width: 0; overflow: hidden; font-size: 11px; font-weight: 600; text-overflow: ellipsis; white-space: nowrap; }
.folder-toggle span { margin-left: auto; color: #9aa0a7; font-size: 10px; font-variant-numeric: tabular-nums; }

.folder-delete {
  display: grid;
  width: 25px;
  height: 25px;
  padding: 0;
  flex: 0 0 auto;
  place-items: center;
  border: 0;
  border-radius: 5px;
  color: #a0a6ad;
  background: transparent;
  cursor: pointer;
  opacity: 0.7;
}

.folder-delete svg { width: 13px; height: 13px; }
.folder-delete:hover, .folder-delete:focus-visible { color: #df3935; background: #fff0ef; opacity: 1; }
.folder-delete:focus-visible { outline: 2px solid rgba(223, 57, 53, 0.25); outline-offset: 1px; }
.folder-delete:disabled { cursor: wait; opacity: 0.35; }

.favorite-list {
  display: grid;
  max-height: 30vh;
  padding-left: 12px;
  gap: 2px;
  overflow-y: auto;
  scrollbar-width: thin;
}

.favorite-item {
  display: flex;
  min-width: 0;
  min-height: 35px;
  align-items: center;
  border-radius: 5px;
}

.favorite-item:hover {
  background: #f3f5f7;
}

.favorite-item a {
  display: flex;
  min-width: 0;
  flex: 1;
  padding: 7px 4px 7px 8px;
  align-items: center;
  gap: 7px;
  color: #555c64;
  font-size: 11px;
}

.favorite-item i,
.mobile-panel-favorites i {
  width: 6px;
  height: 6px;
  flex: 0 0 auto;
  border-radius: 50%;
}

.favorite-item i.easy, .mobile-panel-favorites i.easy { background: #00af9b; }
.favorite-item i.medium, .mobile-panel-favorites i.medium { background: #ffa116; }
.favorite-item i.hard, .mobile-panel-favorites i.hard { background: #ef4743; }

.favorite-item a span {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.favorite-item > button {
  width: 28px;
  height: 28px;
  padding: 0;
  flex: 0 0 auto;
  border: 0;
  border-radius: 50%;
  color: #a0a6ad;
  background: transparent;
  cursor: pointer;
  font-size: 16px;
}

.favorite-item > button:hover {
  color: #df3935;
  background: #fff0ef;
}

.favorite-empty {
  margin: 3px 8px 0;
  color: #9a9fa6;
  font-size: 10px;
  line-height: 1.6;
}

.catalog-main {
  min-width: 0;
}

.catalog-body {
  display: grid;
  width: min(1592px, calc(100% - 44px));
  margin: 0 auto;
  padding: 9px 0 44px;
  grid-template-columns: minmax(0, 1fr) 300px;
  column-gap: 28px;
}

.catalog-body > .embedded-analytics,
.catalog-body > .embedded-recommendation {
  min-width: 0;
  grid-column: 1 / -1;
}

.catalog-actions {
  display: flex;
  height: 32px;
  margin-bottom: 6px;
  grid-column: 1 / -1;
  align-items: center;
  justify-content: flex-end;
  gap: 16px;
}

.catalog-actions-right {
  display: flex;
  align-items: center;
  gap: 15px;
}

.catalog-actions-right > button,
.catalog-actions-right > a {
  display: inline-flex;
  height: 32px;
  padding: 0;
  align-items: center;
  border: 0;
  color: #555b62;
  background: transparent;
  cursor: pointer;
}

.catalog-actions-right > button,
.catalog-actions-right > a { width: 32px; justify-content: center; }

.catalog-actions-right > .admin-workspace-link {
  width: auto;
  padding: 0 11px;
  border: 1px solid var(--cl-border);
  border-radius: 8px;
  background: #f5f5f5;
  font-size: 12px;
  font-weight: 650;
  white-space: nowrap;
  text-decoration: none;
}

.catalog-actions-right > button:hover,
.catalog-actions-right > a:hover { color: #111; background: #f2f3f5; border-radius: 50%; }
.catalog-actions-right svg { width: 19px; height: 19px; }

.action-user {
  display: inline-flex;
  height: 36px;
  padding: 0 5px 0 2px;
  align-items: center;
  gap: 7px;
  border: 0;
  border-radius: 18px;
  color: #444;
  background: #f3f4f6;
  cursor: pointer;
  font-size: 12px;
  font-weight: 600;
}

.action-user svg { width: 13px; height: 13px; color: #777; }
.mobile-menu-button, .mobile-brand { display: none; }

.workspace-columns {
  display: grid;
  min-width: 0;
  grid-column: 1 / -1;
  grid-template-columns: minmax(0, 1fr) 300px;
  align-items: start;
  gap: 28px;
}

.problem-center {
  display: flex;
  height: calc(100dvh - 110px);
  min-width: 0;
  min-height: 0;
  flex-direction: column;
}

.problem-list-viewport {
  min-height: 0;
  padding-right: 4px;
  flex: 1;
  overflow-y: auto;
  overscroll-behavior: contain;
  scrollbar-color: #d9dde2 transparent;
  scrollbar-gutter: stable;
  scrollbar-width: thin;
}

.problem-tools { display: flex; margin-bottom: 10px; align-items: center; gap: 8px; }
.search-box { display: flex; height: 36px; padding: 0 12px; flex: 1 1 250px; align-items: center; gap: 8px; border-radius: 18px; background: #f3f4f6; }
.search-box:focus-within { box-shadow: 0 0 0 2px rgba(0, 122, 255, 0.14); }
.search-box svg { width: 17px; height: 17px; flex: 0 0 auto; color: #777; }
.search-box input { width: 100%; min-width: 0; border: 0; outline: 0; color: #333; background: transparent; font-size: 13px; }
.search-box input::-webkit-search-cancel-button { display: none; }
.search-box button { padding: 0; border: 0; color: #999; background: transparent; cursor: pointer; font-size: 18px; }
.search-action, .reset-button { height: 36px; padding: 0 14px; border: 0; border-radius: 7px; cursor: pointer; font-size: 12px; font-weight: 600; white-space: nowrap; }
.search-action { color: #fff; background: #262626; }
.search-action:hover { background: #3b3b3b; }
.difficulty-select { width: 96px; }
.tag-select { width: 144px; }
.difficulty-select :deep(.el-select__wrapper), .tag-select :deep(.el-select__wrapper) { min-height: 36px; border-radius: 18px; background: #f3f4f6; box-shadow: none; }
.reset-button { color: var(--cl-action); background: transparent; }

.active-filters { display: flex; margin-bottom: 10px; flex-wrap: wrap; gap: 6px; }
.active-filters button { padding: 3px 8px; border: 0; border-radius: 999px; color: #555; background: #eef1f4; cursor: pointer; font-size: 11px; }
.active-filters b { margin-left: 3px; color: #999; }

.problem-list { display: grid; }
.list-head, .problem-row { display: grid; grid-template-columns: 26px 34px minmax(0, 1fr) 190px 58px 30px; align-items: center; column-gap: 5px; }
.list-head { position: sticky; z-index: 3; top: 0; min-height: 30px; padding: 0 8px; color: #a0a5ac; background: #fff; font-size: 10px; font-weight: 600; }
.problem-row { min-height: 43px; padding: 0 8px; border-radius: 5px; cursor: pointer; outline: none; }
.problem-row:hover, .problem-row:focus-visible { background: #f1f5fb; }
.status-dot { width: 8px; height: 8px; justify-self: center; border-radius: 50%; background: #d9dde2; }
.row-number { color: #666; font-size: 12px; font-variant-numeric: tabular-nums; }
.row-title-wrap { display: flex; min-width: 0; align-items: baseline; gap: 8px; }
.problem-title { overflow: hidden; color: #303030; font-size: 13px; font-weight: 550; text-overflow: ellipsis; white-space: nowrap; }
.problem-title:hover { color: var(--cl-action); }
.row-tags { display: flex; min-width: 0; align-items: center; gap: 4px; overflow: hidden; }
.row-tags span { display: inline-flex; height: 20px; padding: 0 6px; flex: 0 1 auto; align-items: center; overflow: hidden; border-radius: 4px; color: #596675; background: #edf1f5; font-size: 10px; line-height: 20px; text-overflow: ellipsis; white-space: nowrap; }
.row-tags span.tag-more { flex: 0 0 auto; padding: 0 4px; color: #89929d; background: transparent; }
.row-tags.empty { color: #bbb; font-size: 11px; }
.difficulty-label { font-size: 12px; font-weight: 550; white-space: nowrap; }
.difficulty-label.easy { color: #00af9b; }
.difficulty-label.medium { color: #ffa116; }
.difficulty-label.hard { color: #ef4743; }
.favorite-button {
  width: 28px;
  height: 28px;
  padding: 0;
  justify-self: center;
  border: 0;
  border-radius: 50%;
  color: #a7adb5;
  background: transparent;
  cursor: pointer;
  font-size: 18px;
  line-height: 1;
}

.favorite-button:hover {
  color: #ffa116;
  background: #fff4df;
}

.favorite-button.active {
  color: #ffa116;
}

.favorite-button:disabled {
  cursor: wait;
  opacity: 0.55;
}

.folder-picker {
  display: grid;
  gap: 2px;
}

.folder-picker > strong {
  padding: 3px 6px 7px;
  color: #3f454c;
  font-size: 12px;
  font-weight: 650;
}

.folder-picker button {
  display: flex;
  min-height: 34px;
  padding: 0 7px;
  align-items: center;
  gap: 7px;
  border: 0;
  border-radius: 5px;
  color: #555c64;
  background: transparent;
  cursor: pointer;
  font-size: 12px;
  text-align: left;
}

.folder-picker button:hover { background: #f3f5f7; }
.folder-picker button i { display: grid; width: 16px; height: 16px; place-items: center; border: 1px solid #cfd4da; border-radius: 4px; color: #fff; font-size: 10px; font-style: normal; }
.folder-picker button.selected i { border-color: #ffa116; background: #ffa116; }
.folder-picker button span { min-width: 0; flex: 1; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.folder-picker button small { color: #9aa0a7; font-size: 10px; }
.folder-picker .create-folder-option { margin-top: 4px; border-top: 1px solid #eceef1; border-radius: 0; color: var(--cl-action); }

.loading-list { display: grid; gap: 5px; }
.loading-list > div { display: grid; min-height: 43px; padding: 0 8px; grid-template-columns: 26px 34px minmax(0, 1fr) 120px 50px; align-items: center; gap: 5px; border-radius: 5px; background: #fafafa; }
.loading-list .dot { width: 8px; height: 8px; justify-self: center; border-radius: 50%; }
.loading-list .number { width: 22px; height: 10px; }
.loading-list .title { width: 68%; height: 11px; }
.loading-list .tag { width: 92px; height: 18px; border-radius: 4px; }
.loading-list .short { width: 38px; height: 10px; }
.list-state { display: grid; min-height: 260px; padding: 32px 16px; place-items: center; align-content: center; gap: 8px; border-top: 1px solid #edf0f3; text-align: center; }
.list-state strong { color: #333; font-size: 14px; }
.list-state p { margin: 0 0 6px; color: #8c8c8c; font-size: 12px; }
.list-footer {
  display: flex;
  min-height: 52px;
  padding: 14px 4px 2px;
  align-items: center;
  justify-content: space-between;
  color: #999;
  font-size: 11px;
}

.list-count { font-variant-numeric: tabular-nums; }
.load-more-state { display: inline-flex; align-items: center; gap: 7px; }
.load-more-state.finished { color: #a5a9af; }
.load-more-state i {
  width: 13px;
  height: 13px;
  border: 2px solid #dfe3e8;
  border-top-color: #6d747c;
  border-radius: 50%;
  animation: problem-load-spin 0.72s linear infinite;
}
.load-more-retry {
  padding: 5px 10px;
  border: 1px solid #e1e4e8;
  border-radius: 6px;
  color: #555c64;
  background: #fff;
  cursor: pointer;
  font-size: 11px;
}
.load-more-retry:hover { color: var(--cl-action); border-color: #b8d5ff; background: #f7fbff; }

@keyframes problem-load-spin {
  to { transform: rotate(360deg); }
}

.right-rail { position: sticky; top: 48px; display: grid; align-self: start; gap: 14px; }
.daily-card { overflow: hidden; border: 1px solid #e6e9ed; border-radius: 8px; background: #fff; }
.daily-card > header { display: flex; min-height: 43px; padding: 0 14px; align-items: center; justify-content: space-between; border-bottom: 1px solid #edf0f3; }
.daily-card header div { display: flex; align-items: baseline; gap: 8px; }
.daily-card header strong { color: #333; font-size: 13px; }
.daily-card header div span { color: #999; font-size: 11px; }
.mini-calendar { display: grid; padding: 10px 13px 9px; grid-template-columns: repeat(7, 1fr); gap: 3px 0; border-bottom: 1px solid #edf0f3; text-align: center; }
.mini-calendar > span { display: flex; height: 34px; align-items: center; flex-direction: column; justify-content: flex-start; gap: 2px; color: #555; font-size: 10px; }
.mini-calendar > span > b { display: grid; width: 23px; height: 23px; place-items: center; font-weight: 400; }
.mini-calendar .weekday { height: 20px; color: #999; }
.mini-calendar .blank { visibility: hidden; }
.mini-calendar .today { color: inherit; background: transparent; font-weight: inherit; }
.mini-calendar .today > b { border-radius: 50%; color: #fff; background: #2cbb5d; font-weight: 700; }
.calendar-status-dot { display: block; width: 5px; height: 5px; border-radius: 50%; background: #ef4743; }
.mini-calendar .has-submission .calendar-status-dot { background: #2cbb5d; }
.daily-body { padding: 15px 15px 15px; }
.daily-body h2 { margin: 5px 0 7px; color: #303030; font-size: 15px; font-weight: 600; line-height: 1.45; }
.daily-meta { display: flex; margin-bottom: 12px; flex-wrap: wrap; align-items: center; gap: 5px; }
.daily-meta > span { display: inline-flex; min-height: 20px; padding: 0 6px; align-items: center; border-radius: 4px; color: #697582; background: #f0f3f6; font-size: 10px; }
.daily-meta .daily-number { padding-left: 0; color: #444; background: transparent; font-weight: 650; }
.daily-meta .daily-tag-more { padding: 0 3px; color: #969da6; background: transparent; }
.daily-alternates { display: grid; margin: -5px 0 12px; padding-top: 8px; gap: 2px; border-top: 1px solid #eef0f3; }
.daily-alternates > span { margin-bottom: 2px; color: #a0a5ac; font-size: 10px; }
.daily-body .daily-alternates button { display: flex; width: 100%; height: auto; padding: 4px 0; align-items: center; justify-content: space-between; gap: 8px; border: 0; border-radius: 0; color: #555; background: transparent; cursor: pointer; text-align: left; }
.daily-body .daily-alternates button:hover { color: var(--cl-action); background: transparent; }
.daily-alternates b { overflow: hidden; font-size: 11px; font-weight: 550; text-overflow: ellipsis; white-space: nowrap; }
.daily-alternates em { flex: 0 0 auto; font-size: 10px; font-style: normal; }
.daily-alternates em.easy { color: #00af9b; } .daily-alternates em.medium { color: #ffa116; } .daily-alternates em.hard { color: #ef4743; }
.daily-start { width: 100%; height: 34px; border: 0; border-radius: 6px; color: #fff; background: #262626; cursor: pointer; font-size: 12px; font-weight: 600; }
.daily-placeholder { padding: 28px 14px; color: #999; font-size: 12px; text-align: center; }
.mobile-panel { display: flex; min-height: 100%; flex-direction: column; }
.mobile-panel-brand { padding: 4px 3px 16px; color: #222; font-size: 20px; font-weight: 700; }
.mobile-panel-nav { display: grid; padding-bottom: 12px; border-bottom: 1px solid #e7e9ec; gap: 3px; }
.mobile-panel-nav a { display: flex; min-height: 40px; padding: 0 10px; align-items: center; border-radius: 5px; color: #444; font-size: 13px; }
.mobile-panel-nav a.active { color: #222; background: #f0f2f5; font-weight: 650; }
.mobile-panel-favorites { display: grid; padding: 14px 0 20px; gap: 2px; }
.mobile-panel-favorites h3 { display: flex; margin: 0 8px 7px; align-items: center; justify-content: space-between; color: #444; font-size: 13px; }
.mobile-panel-favorites h3 span { color: #999; font-size: 11px; font-weight: 400; }
.mobile-folder-group { margin-bottom: 8px; }
.mobile-folder-group h4 { display: flex; margin: 0; padding: 5px 9px; align-items: center; justify-content: space-between; color: #737a82; font-size: 11px; font-weight: 600; }
.mobile-folder-name { min-width: 0; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mobile-folder-name i { margin-left: 4px; color: #aaa; font-size: 10px; font-style: normal; font-weight: 400; }
.mobile-folder-group h4 button { padding: 3px 5px; flex: 0 0 auto; border: 0; border-radius: 4px; color: #c95652; background: transparent; font: inherit; font-size: 10px; cursor: pointer; }
.mobile-folder-group h4 button:disabled { cursor: wait; opacity: 0.45; }
.mobile-panel-favorites a { display: flex; min-height: 36px; padding: 0 9px; align-items: center; gap: 7px; overflow: hidden; border-radius: 5px; color: #60676f; font-size: 12px; text-overflow: ellipsis; white-space: nowrap; }
.mobile-panel-favorites a:hover { background: #f3f5f7; }
.mobile-panel-favorites p { margin: 5px 9px; color: #999; font-size: 11px; }
.mobile-logout { min-height: 38px; margin-top: auto; border: 1px solid #e1e4e8; border-radius: 6px; color: #df3935; background: #fff; }

@media (max-width: 1280px) {
  .catalog-shell { grid-template-columns: 230px minmax(0, 1fr); }
  .catalog-body, .workspace-columns { grid-template-columns: minmax(0, 1fr); }
  .right-rail { display: none; }
}

@media (max-width: 920px) {
  .catalog-shell { grid-template-columns: 1fr; }
  .side-rail { display: none; }
  .catalog-body { width: min(100% - 28px, 760px); padding-top: 6px; }
  .catalog-actions { justify-content: space-between; }
  .mobile-menu-button { display: inline-flex; width: 34px; height: 34px; padding: 0; align-items: center; justify-content: center; border: 1px solid #e0e3e7; border-radius: 7px; color: #444; background: #fff; }
  .mobile-menu-button svg { width: 20px; height: 20px; }
  .mobile-brand { display: inline-block; margin-right: auto; margin-left: 9px; color: #222; font-size: 18px; font-weight: 700; letter-spacing: -0.04em; }
  .catalog-actions-right { gap: 8px; }
  .action-user span, .action-user > svg { display: none; }
}

@media (max-width: 760px) {
  .problem-tools { flex-wrap: wrap; }
  .search-box { flex: 1 1 calc(100% - 60px); }
  .difficulty-select, .tag-select { width: calc(50% - 4px); flex: 0 0 calc(50% - 4px); min-width: 0; }
  .list-head, .problem-row { grid-template-columns: 20px 30px minmax(0, 1fr) 42px 28px; }
  .list-head .head-tags, .list-head .head-arrow, .row-tags { display: none; }
  .loading-list > div { grid-template-columns: 20px 30px minmax(0, 1fr) 42px; }
  .loading-list .tag { display: none; }
}
</style>
