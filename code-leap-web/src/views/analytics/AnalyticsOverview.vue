<template>
  <div class="analytics-page">
    <header class="analytics-heading">
      <div>
        <span class="eyebrow">LEARNING INSIGHTS</span>
        <h2>学情分析</h2>
        <p>按不同题目统计真实表现，定位薄弱知识点并安排下一步练习。</p>
      </div>
      <div class="heading-actions">
        <router-link to="/recommendation"><el-button>针对性练习</el-button></router-link>
        <el-button :loading="loading" @click="load">刷新数据</el-button>
      </div>
    </header>

    <div v-if="loading && !analytics" class="analytics-skeleton" aria-label="学情数据加载中">
      <span v-for="item in 4" :key="item" class="cl-skeleton stat" />
      <span v-for="item in 2" :key="'chart-' + item" class="cl-skeleton chart" />
      <span class="cl-skeleton wide" />
    </div>

    <el-alert v-else-if="error" :title="error" type="error" :closable="false" show-icon>
      <template #default><el-button size="small" @click="load">重新加载</el-button></template>
    </el-alert>

    <template v-else-if="analytics">
      <section class="summary-grid" aria-label="学习概览">
        <article>
          <span>已练题目</span>
          <strong>{{ analytics.summary.practicedProblems }}<small>题</small></strong>
          <p>同一道题重复提交只计一次</p>
        </article>
        <article>
          <span>已通过题目</span>
          <strong>{{ analytics.summary.passedProblems }}<small>题</small></strong>
          <p>至少有一次答案正确</p>
        </article>
        <article class="accent-card">
          <span>题目通过率</span>
          <strong>{{ formatPercent(analytics.summary.problemPassRate) }}</strong>
          <p>首次提交通过率 {{ formatPercent(analytics.summary.firstSubmissionPassRate) }}</p>
        </article>
        <article>
          <span>近 7 天练习</span>
          <strong>{{ analytics.summary.submissionsLast7Days }}<small>次</small></strong>
          <p>活跃 {{ analytics.summary.activeDaysLast7Days }} 天</p>
        </article>
      </section>

      <div v-if="weakPoints.length" class="weak-banner">
        <div>
          <span>优先关注</span>
          <strong>发现 {{ weakPoints.length }} 个薄弱知识点</strong>
        </div>
        <div class="weak-tags">
          <span v-for="item in weakPoints" :key="item.tagId">{{ item.tagName }}</span>
        </div>
        <router-link to="/recommendation">开始巩固 →</router-link>
      </div>

      <div class="chart-grid">
        <section class="panel chart-panel">
          <header class="panel-heading">
            <div>
              <h3>知识点掌握雷达</h3>
              <p>通过率占 70%，首次提交通过率占 30%</p>
            </div>
          </header>
          <EChart v-if="radarPoints.length" :option="radarOption" aria-label="知识点掌握度雷达图" height="310px" />
          <div v-else class="panel-empty">完成带知识点标签的题目后生成雷达图</div>
        </section>

        <section class="panel chart-panel">
          <header class="panel-heading">
            <div>
              <h3>错误类型分布</h3>
              <p>看清错误主要集中在哪个环节</p>
            </div>
          </header>
          <EChart v-if="analytics.errorDistribution.length" :option="errorOption" aria-label="判题错误类型分布环形图" height="310px" />
          <div v-else class="panel-empty">目前还没有未通过的提交</div>
        </section>
      </div>

      <section class="panel trend-panel">
        <header class="panel-heading">
          <div>
            <h3>近期练习趋势</h3>
            <p>最近 {{ analytics.practiceTrend.length }} 天的提交次数与通过次数</p>
          </div>
          <div class="trend-total">提交通过率 <strong>{{ formatPercent(analytics.summary.submissionPassRate) }}</strong></div>
        </header>
        <EChart :option="trendOption" aria-label="近期刷题趋势折线图" height="280px" />
      </section>

      <section class="panel knowledge-panel">
        <header class="panel-heading">
          <div>
            <h3>知识点掌握明细</h3>
            <p>练习少于 {{ MIN_SAMPLE_SIZE }} 题时仅标记为样本不足，不直接判为薄弱</p>
          </div>
        </header>
        <div v-if="analytics.knowledgePoints.length" class="knowledge-grid">
          <article v-for="item in analytics.knowledgePoints" :key="item.tagId" class="knowledge-card" :class="levelClass(item.masteryLevel)">
            <header>
              <div>
                <h4>{{ item.tagName }}</h4>
                <p>{{ item.description || '知识点练习表现' }}</p>
              </div>
              <span class="level-badge">{{ item.masteryLabel }}</span>
            </header>
            <div class="score-row">
              <strong>{{ item.masteryScore }}<small>分</small></strong>
              <span>掌握度</span>
            </div>
            <div class="score-track" aria-hidden="true"><i :style="{ width: scoreWidth(item.masteryScore) }" /></div>
            <dl>
              <div><dt>练习题数</dt><dd>{{ item.practicedProblems }}</dd></div>
              <div><dt>通过题数</dt><dd>{{ item.passedProblems }}</dd></div>
              <div><dt>首次通过</dt><dd>{{ item.firstSubmissionPassed }}</dd></div>
              <div><dt>题目通过率</dt><dd>{{ formatPercent(item.passRate) }}</dd></div>
            </dl>
            <p v-if="item.insufficientSample" class="sample-note">再练习 {{ MIN_SAMPLE_SIZE - item.practicedProblems }} 道不同题目后生成可靠等级</p>
          </article>
        </div>
        <div v-else class="panel-empty">还没有带知识点标签的练习记录</div>
      </section>

      <section class="panel ai-panel">
        <header class="ai-heading">
          <div class="ai-mark" aria-hidden="true">AI</div>
          <div>
            <h3>AI 学习教练</h3>
            <p>综合掌握度、错误分布和已有错误归因，生成学习建议。统计分数始终由后端计算。</p>
          </div>
          <el-button type="primary" :loading="adviceLoading" :disabled="!analytics.summary.totalSubmissions || deletingAdviceId !== null" @click="generateAdvice">
            {{ advice ? '重新生成分析' : adviceHistory.length ? '生成新分析' : '生成 AI 学情分析' }}
          </el-button>
        </header>
        <div v-if="adviceHistory.length" class="advice-history">
          <div class="advice-history-heading">
            <strong>历史分析记录</strong>
            <span>最近 {{ adviceHistory.length }} 条</span>
          </div>
          <div class="advice-history-list">
            <article
              v-for="record in adviceHistory"
              :key="record.id"
              class="advice-history-item"
              :class="{ active: selectedAdviceId === record.id }"
            >
              <button
                type="button"
                class="advice-history-open"
                :aria-expanded="selectedAdviceId === record.id"
                aria-controls="selected-advice-content"
                @click="selectAdvice(record)"
              >
                <time>{{ formatAdviceTime(record.generatedAt) }}</time>
                <span class="advice-history-summary">{{ record.summary }}</span>
                <span class="advice-history-toggle">
                  <small>{{ selectedAdviceId === record.id ? '收起完整分析' : '展开完整分析' }}</small>
                  <svg class="advice-history-chevron" viewBox="0 0 16 16" aria-hidden="true">
                    <path d="m4 6 4 4 4-4" />
                  </svg>
                </span>
              </button>
              <button
                type="button"
                class="advice-history-delete"
                :disabled="adviceLoading || deletingAdviceId !== null"
                title="删除记录"
                :aria-label="`删除 ${formatAdviceTime(record.generatedAt)} 的分析记录`"
                @click="deleteAdvice(record)"
              >
                <span v-if="deletingAdviceId === record.id" class="advice-delete-spinner" aria-hidden="true" />
                <svg v-else class="advice-delete-icon" viewBox="0 0 24 24" aria-hidden="true">
                  <path d="M4 7h16M9 7V4h6v3M7 7l1 13h8l1-13M10 11v5M14 11v5" />
                </svg>
              </button>
            </article>
          </div>
        </div>
        <div v-if="adviceError" class="ai-error"><span>{{ adviceError }}</span></div>
        <div v-if="advice" id="selected-advice-content" class="advice-content">
          <p class="advice-summary"><span>本轮结论</span>{{ advice.summary }}</p>

          <section v-if="advice.priorities?.length" class="priority-section" aria-labelledby="advice-priority-title">
            <header class="advice-section-heading">
              <h4 id="advice-priority-title">先处理这些</h4>
              <span>按优先级排序</span>
            </header>
            <article class="primary-priority">
              <span class="priority-kicker">首要任务</span>
              <h5>{{ advice.priorities[0].title }}</h5>
              <dl>
                <div><dt>依据</dt><dd>{{ advice.priorities[0].evidence }}</dd></div>
                <div class="priority-action"><dt>现在做</dt><dd>{{ advice.priorities[0].action }}</dd></div>
              </dl>
            </article>
            <ol v-if="advice.priorities.length > 1" class="secondary-priorities" start="2">
              <li v-for="(item, index) in advice.priorities.slice(1)" :key="item.title">
                <span class="priority-rank">{{ index + 2 }}</span>
                <div>
                  <h6>{{ item.title }}</h6>
                  <p><em>依据</em>{{ item.evidence }}</p>
                  <p class="secondary-action"><em>现在做</em>{{ item.action }}</p>
                </div>
              </li>
            </ol>
          </section>

          <div v-if="advice.actionPlan?.length || advice.focusPoints?.length" class="advice-details" :class="{ single: !advice.actionPlan?.length || !advice.focusPoints?.length }">
            <section v-if="advice.actionPlan?.length">
              <h4>接下来这样练</h4>
              <ol class="next-steps">
                <li v-for="(item, index) in advice.actionPlan" :key="item">
                  <span>{{ index + 1 }}</span><p>{{ item }}</p>
                </li>
              </ol>
            </section>
            <section v-if="advice.focusPoints?.length">
              <h4>知识点补充</h4>
              <div class="focus-list">
                <article v-for="item in advice.focusPoints" :key="item.knowledgePoint">
                  <strong>{{ item.knowledgePoint }}</strong>
                  <p>{{ item.analysis }}</p>
                  <p class="focus-action"><em>怎么练</em>{{ item.suggestion }}</p>
                </article>
              </div>
            </section>
          </div>
          <small class="advice-meta">{{ advice.modelName }} · {{ formatAdviceTime(advice.generatedAt) }}</small>
        </div>
        <div v-else-if="!adviceLoading" class="ai-placeholder">
          {{ adviceHistory.length ? '点击上方历史记录查看完整分析，或生成新的分析。' : analytics.summary.totalSubmissions ? '点击按钮后才会调用 AI，不会自动消耗模型额度。' : '先完成一次代码提交，再生成个性化学习建议。' }}
        </div>
      </section>

      <section v-if="recommendations.length" class="panel recommend-panel">
        <header class="panel-heading">
          <div>
            <h3>为你推荐的下一题</h3>
            <p>根据薄弱知识点、未通过状态和题目难度匹配</p>
          </div>
          <router-link to="/recommendation">查看全部推荐 →</router-link>
        </header>
        <div class="recommend-list">
          <router-link v-for="item in recommendations.slice(0, 3)" :key="item.problemId" :to="{ name: 'problem-detail', params: { id: item.problemId } }">
            <div>
              <span class="difficulty" :class="'difficulty-' + item.difficulty">{{ item.difficultyLabel }}</span>
              <strong><template v-if="item.problemNo != null">#{{ item.problemNo }}. </template>{{ item.title }}</strong>
            </div>
          </router-link>
        </div>
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import EChart from '../../components/EChart.vue'
import { deleteLearningAdvice, generateLearningAdvice, getLearningAdviceHistory, getLearningAnalytics, getLearningRecommendations } from '../../api/analytics'
import { useTheme } from '../../composables/useTheme'

const MIN_SAMPLE_SIZE = 3
const STATUS_LABELS = { WA: '答案错误', CE: '编译错误', RE: '运行错误', TLE: '运行超时', MLE: '内存超限', OLE: '输出超限', SE: '系统错误' }
const STATUS_COLORS = { WA: '#ef6a67', CE: '#8b74d8', RE: '#f08c46', TLE: '#e8b33e', MLE: '#4f9ee8', OLE: '#3db6b0', SE: '#8d98a7' }

const loading = ref(true)
const error = ref('')
const analytics = ref(null)
const recommendations = ref([])
const advice = ref(null)
const adviceHistory = ref([])
const selectedAdviceId = ref(null)
const adviceLoading = ref(false)
const deletingAdviceId = ref(null)
const adviceError = ref('')
const { isDark } = useTheme()
const chartColors = computed(() => isDark.value
  ? { text: '#9aa7b5', strong: '#edf2f7', card: '#161c24', axis: '#344151', split: 'rgba(154,167,181,.14)' }
  : { text: '#687384', strong: '#27303b', card: '#ffffff', axis: '#dfe4ea', split: 'rgba(130,145,160,.15)' })

const weakPoints = computed(() => analytics.value?.knowledgePoints?.filter((item) => item.masteryLevel === 'WEAK') || [])
const radarPoints = computed(() => analytics.value?.knowledgePoints?.slice(0, 8) || [])

const radarOption = computed(() => ({
  color: ['#ff8a3d'],
  tooltip: {
    trigger: 'item',
    formatter: () => radarPoints.value.map((item) => item.tagName + '：' + item.masteryScore + ' 分（' + item.masteryLabel + '）').join('<br/>'),
    confine: true,
  },
  radar: {
    center: ['50%', '52%'], radius: '64%', splitNumber: 4, shape: 'polygon',
    indicator: radarPoints.value.map((item) => ({ name: item.tagName, max: 100 })),
    axisName: { color: chartColors.value.text, fontSize: 11 },
    splitArea: { areaStyle: { color: ['rgba(255,161,22,.025)', 'rgba(255,161,22,.075)'] } },
    splitLine: { lineStyle: { color: 'rgba(130,145,160,.2)' } },
    axisLine: { lineStyle: { color: 'rgba(130,145,160,.24)' } },
  },
  series: [{
    type: 'radar', symbol: 'circle', symbolSize: 5,
    data: [{ value: radarPoints.value.map((item) => item.masteryScore), name: '知识点掌握度' }],
    lineStyle: { width: 2 }, areaStyle: { opacity: 0.2 },
  }],
}))

const errorOption = computed(() => {
  const colors = chartColors.value
  const data = (analytics.value?.errorDistribution || []).map((item) => ({
    name: STATUS_LABELS[item.status] || item.status,
    value: item.count,
    itemStyle: { color: STATUS_COLORS[item.status] || '#8d98a7' },
  }))
  const total = data.reduce((sum, item) => sum + item.value, 0)
  return {
    tooltip: { trigger: 'item', formatter: '{b}<br/>{c} 次 · {d}%', confine: true },
    legend: { bottom: 0, icon: 'circle', itemWidth: 8, itemHeight: 8, textStyle: { color: colors.text, fontSize: 11 } },
    graphic: [{
      type: 'group', left: 'center', top: '38%',
      children: [
        { type: 'text', style: { text: String(total), fill: colors.strong, fontSize: 26, fontWeight: 700, textAlign: 'center' } },
        { type: 'text', top: 34, style: { text: '未通过提交', fill: colors.text, fontSize: 11, textAlign: 'center' } },
      ],
    }],
    series: [{
      type: 'pie', radius: ['52%', '72%'], center: ['50%', '43%'], avoidLabelOverlap: true,
      itemStyle: { borderColor: colors.card, borderWidth: 3, borderRadius: 4 },
      label: { show: false }, emphasis: { scaleSize: 5 }, data,
    }],
  }
})

const trendOption = computed(() => {
  const colors = chartColors.value
  const points = analytics.value?.practiceTrend || []
  return {
    color: ['#3b8eea', '#2bae76'],
    tooltip: { trigger: 'axis', confine: true },
    legend: { right: 8, top: 0, icon: 'roundRect', itemWidth: 12, itemHeight: 6, textStyle: { color: colors.text, fontSize: 11 } },
    grid: { left: 38, right: 18, top: 38, bottom: 28 },
    xAxis: {
      type: 'category', boundaryGap: false,
      data: points.map((item) => String(item.date).slice(5).replace('-', '/')),
      axisLine: { lineStyle: { color: colors.axis } }, axisTick: { show: false },
      axisLabel: { color: colors.text, fontSize: 10 },
    },
    yAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { color: colors.split, type: 'dashed' } }, axisLabel: { color: colors.text, fontSize: 10 } },
    series: [
      { name: '提交次数', type: 'line', smooth: 0.35, symbolSize: 6, data: points.map((item) => item.submissions), lineStyle: { width: 2.5 }, itemStyle: { color: '#3b8eea' }, areaStyle: { color: 'rgba(59,142,234,.10)' } },
      { name: '通过次数', type: 'line', smooth: 0.35, symbolSize: 6, data: points.map((item) => item.accepted), lineStyle: { width: 2 }, itemStyle: { color: '#2bae76' } },
    ],
  }
})

function formatPercent(value) { return Number(value || 0).toFixed(1) + '%' }
function levelClass(level) { return 'level-' + String(level).toLowerCase() }
function scoreWidth(score) { return Math.max(0, Math.min(100, score)) + '%' }
function formatAdviceTime(value) {
  if (!value) return ''
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? '' : date.toLocaleString('zh-CN', { hour12: false })
}

function selectAdvice(record) {
  if (record?.id != null && selectedAdviceId.value === record.id) {
    clearSelectedAdvice()
    adviceError.value = ''
    return
  }
  advice.value = record
  selectedAdviceId.value = record?.id ?? null
  adviceError.value = ''
}

function clearSelectedAdvice() {
  advice.value = null
  selectedAdviceId.value = null
}

async function deleteAdvice(record) {
  if (record?.id == null || deletingAdviceId.value !== null || adviceLoading.value) return
  try {
    await ElMessageBox.confirm('确定删除这条分析记录吗？删除后无法恢复。', '删除分析记录', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }

  deletingAdviceId.value = record.id
  adviceError.value = ''
  try {
    await deleteLearningAdvice(record.id)
    adviceHistory.value = adviceHistory.value.filter((item) => item.id !== record.id)
    if (selectedAdviceId.value === record.id) clearSelectedAdvice()
    ElMessage.success('分析记录已删除')
  } catch (requestError) {
    adviceError.value = requestError?.response?.data?.message || requestError?.message || '删除分析记录失败，请稍后重试'
  } finally {
    if (deletingAdviceId.value === record.id) deletingAdviceId.value = null
  }
}

function rememberAdvice(record) {
  if (record?.id == null) return
  adviceHistory.value = [record, ...adviceHistory.value.filter((item) => item.id !== record.id)].slice(0, 20)
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [overview, recommended, history] = await Promise.all([
      getLearningAnalytics({ trendDays: 14 }),
      getLearningRecommendations().catch(() => []),
      getLearningAdviceHistory().catch(() => []),
    ])
    const selectedId = selectedAdviceId.value
    analytics.value = overview
    recommendations.value = Array.isArray(recommended) ? recommended : []
    adviceHistory.value = Array.isArray(history) ? history : []
    if (selectedId !== null) {
      const selected = adviceHistory.value.find((item) => item.id === selectedId)
      if (selected) selectAdvice(selected)
      else clearSelectedAdvice()
    }
  } catch (requestError) {
    error.value = requestError?.message || '学情分析加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

async function generateAdvice() {
  if (adviceLoading.value || !analytics.value?.summary?.totalSubmissions) return
  adviceLoading.value = true
  adviceError.value = ''
  try {
    advice.value = await generateLearningAdvice()
    selectAdvice(advice.value)
    rememberAdvice(advice.value)
  } catch (requestError) {
    adviceError.value = requestError?.response?.data?.message || requestError?.message || '生成学习建议失败，请稍后重试'
  } finally {
    adviceLoading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.analytics-page { display: grid; gap: 18px; padding-bottom: 42px; color: var(--cl-text, #29313b); }
.analytics-heading { display: flex; align-items: flex-end; justify-content: space-between; gap: 24px; }
.eyebrow { color: var(--cl-accent-dark, #b66b00); font-size: 10px; font-weight: 800; letter-spacing: .16em; }
.analytics-heading h2 { margin: 5px 0 4px; font-size: clamp(24px, 2.4vw, 34px); letter-spacing: -.035em; }
.analytics-heading p { margin: 0; color: var(--cl-text-secondary, #657080); font-size: 13px; }
.heading-actions { display: flex; flex: 0 0 auto; gap: 8px; }
.analytics-skeleton { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; }
.analytics-skeleton .stat { height: 132px; }
.analytics-skeleton .chart { height: 380px; grid-column: span 2; }
.analytics-skeleton .wide { height: 280px; grid-column: 1 / -1; }
.summary-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 12px; }
.summary-grid article { position: relative; overflow: hidden; min-height: 126px; padding: 18px 19px; border: 1px solid var(--cl-border); border-radius: 12px; background: var(--cl-surface); }
.summary-grid article::after { position: absolute; width: 64px; height: 64px; right: -18px; top: -18px; border-radius: 50%; background: var(--cl-surface-subtle); content: ''; }
.summary-grid article > * { position: relative; z-index: 1; }
.summary-grid span { color: var(--cl-text-secondary); font-size: 12px; font-weight: 600; }
.summary-grid strong { display: block; margin-top: 9px; color: var(--cl-text); font-size: 28px; letter-spacing: -.03em; font-variant-numeric: tabular-nums; }
.summary-grid strong small { margin-left: 4px; color: var(--cl-text-muted); font-size: 11px; font-weight: 550; }
.summary-grid p { margin: 7px 0 0; color: var(--cl-text-muted); font-size: 11px; }
.summary-grid .accent-card { border-color: #f3d6a6; background: linear-gradient(135deg, var(--cl-accent-soft), var(--cl-surface) 78%); }
.weak-banner { display: flex; align-items: center; gap: 14px; padding: 13px 16px; border: 1px solid #f2c4bd; border-radius: 10px; background: var(--cl-danger-soft); }
.weak-banner > div:first-child { display: grid; flex: 0 0 auto; gap: 2px; }
.weak-banner > div:first-child span { color: #b55a50; font-size: 10px; font-weight: 700; }
.weak-banner strong { color: #923c35; font-size: 13px; }
.weak-tags { display: flex; min-width: 0; flex: 1; flex-wrap: wrap; gap: 6px; }
.weak-tags span { padding: 4px 9px; border: 1px solid rgba(191,67,57,.18); border-radius: 999px; color: #a33e36; background: rgba(255,255,255,.48); font-size: 11px; font-weight: 650; }
.weak-banner a { flex: 0 0 auto; color: #a33e36; font-size: 12px; font-weight: 700; }
.chart-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.panel { min-width: 0; padding: 18px 20px; border: 1px solid var(--cl-border); border-radius: 12px; background: var(--cl-surface); }
.chart-panel { padding-bottom: 8px; }
.panel-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.panel-heading h3, .ai-heading h3 { margin: 0; font-size: 15px; }
.panel-heading p, .ai-heading p { margin: 4px 0 0; color: var(--cl-text-muted); font-size: 11px; line-height: 1.55; }
.panel-heading > a { color: var(--cl-action); font-size: 12px; font-weight: 650; }
.panel-empty { display: grid; min-height: 260px; place-items: center; padding: 20px; color: var(--cl-text-muted); font-size: 12px; text-align: center; }
.trend-total { color: var(--cl-text-muted); font-size: 11px; white-space: nowrap; }
.trend-total strong { margin-left: 4px; color: #2bae76; font-size: 15px; }
.knowledge-grid { display: grid; margin-top: 16px; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 11px; }
.knowledge-card { min-width: 0; padding: 15px; border: 1px solid var(--cl-border); border-radius: 10px; background: var(--cl-surface-subtle); }
.knowledge-card.level-weak { border-color: #efbdb7; box-shadow: inset 3px 0 0 #e65b54; }
.knowledge-card.level-needs_improvement { box-shadow: inset 3px 0 0 #eea33b; }
.knowledge-card.level-proficient { box-shadow: inset 3px 0 0 #2cbb87; }
.knowledge-card header { display: flex; align-items: flex-start; justify-content: space-between; gap: 8px; }
.knowledge-card h4 { margin: 0; font-size: 13px; }
.knowledge-card header p { margin: 3px 0 0; overflow: hidden; color: var(--cl-text-muted); font-size: 10px; text-overflow: ellipsis; white-space: nowrap; }
.level-badge { flex: 0 0 auto; padding: 3px 7px; border-radius: 999px; color: #586372; background: #e9edf1; font-size: 9px; font-weight: 750; }
.level-weak .level-badge { color: #a53b34; background: #fbdad6; }
.level-needs_improvement .level-badge { color: #996019; background: #fce8ca; }
.level-basic .level-badge { color: #256b9f; background: #daeefb; }
.level-proficient .level-badge { color: #167250; background: #d8f2e7; }
.score-row { display: flex; margin-top: 15px; align-items: baseline; gap: 6px; }
.score-row strong { font-size: 25px; letter-spacing: -.03em; }
.score-row small { margin-left: 2px; color: var(--cl-text-muted); font-size: 10px; font-weight: 500; }
.score-row > span { color: var(--cl-text-muted); font-size: 10px; }
.score-track { height: 5px; margin-top: 8px; overflow: hidden; border-radius: 99px; background: #e4e9ee; }
.score-track i { display: block; height: 100%; border-radius: inherit; background: #7c8da1; }
.level-weak .score-track i { background: #e65b54; }.level-needs_improvement .score-track i { background: #eea33b; }.level-basic .score-track i { background: #4b9fe2; }.level-proficient .score-track i { background: #2cbb87; }
.knowledge-card dl { display: grid; margin: 13px 0 0; grid-template-columns: repeat(4, 1fr); gap: 4px; }
.knowledge-card dl div { display: grid; gap: 2px; }
.knowledge-card dt { color: var(--cl-text-muted); font-size: 9px; }
.knowledge-card dd { margin: 0; font-size: 11px; font-weight: 700; }
.sample-note { margin: 11px 0 0; padding-top: 9px; border-top: 1px dashed var(--cl-border); color: var(--cl-text-muted); font-size: 10px; line-height: 1.5; }
.ai-panel { border-color: #cbd8ea; background: linear-gradient(135deg, rgba(65,127,207,.07), var(--cl-surface) 42%); }
.ai-heading { display: flex; align-items: center; gap: 12px; }
.ai-heading > div:nth-child(2) { min-width: 0; flex: 1; }
.ai-mark { display: grid; flex: 0 0 38px; height: 38px; place-items: center; border-radius: 11px; color: #fff; background: linear-gradient(135deg, #2f77cf, #6c8ee8); font-size: 12px; font-weight: 800; letter-spacing: .04em; }
.ai-placeholder { margin-top: 15px; padding: 16px; border-radius: 8px; color: var(--cl-text-muted); background: var(--cl-surface-subtle); font-size: 12px; text-align: center; }
.ai-error { margin-top: 13px; padding: 10px 12px; border: 1px solid #efc5c1; border-radius: 7px; color: #a23d36; background: var(--cl-danger-soft); font-size: 12px; }
.advice-history { margin-top: 14px; padding: 11px 12px; border: 1px solid var(--cl-border); border-radius: 8px; background: var(--cl-surface-subtle); }
.advice-history-heading { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
.advice-history-heading strong { font-size: 11px; }
.advice-history-heading span { color: var(--cl-text-muted); font-size: 10px; }
.advice-history-list { display: grid; max-height: 196px; margin-top: 9px; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 7px; overflow-y: auto; }
.advice-history-item { display: flex; min-width: 0; align-items: stretch; border: 1px solid var(--cl-border); border-radius: 6px; color: var(--cl-text-secondary); background: var(--cl-surface); transition: border-color .16s ease, background-color .16s ease; }
.advice-history-item:hover { border-color: #91b9eb; }
.advice-history-item.active { border-color: #6da6e8; box-shadow: inset 0 0 0 1px rgba(59,142,234,.16); background: rgba(59,142,234,.06); }
.advice-history-open { display: grid; min-width: 0; flex: 1; padding: 9px 6px 9px 10px; gap: 4px; border: 0; border-radius: 6px; color: inherit; background: transparent; cursor: pointer; text-align: left; }
.advice-history-open:focus-visible { outline: 2px solid #4386da; outline-offset: -2px; }
.advice-history-open time { color: var(--cl-text-muted); font-size: 9px; }
.advice-history-summary { overflow: hidden; font-size: 11px; font-weight: 600; text-overflow: ellipsis; white-space: nowrap; }
.advice-history-toggle { display: inline-flex; width: max-content; align-items: center; gap: 3px; color: var(--cl-text-muted); }
.advice-history-toggle small { font-size: 9px; }
.advice-history-chevron { width: 11px; height: 11px; fill: none; stroke: currentColor; stroke-width: 1.7; stroke-linecap: round; stroke-linejoin: round; transition: transform .18s ease; }
.advice-history-item.active .advice-history-open small { color: var(--cl-action); }
.advice-history-item.active .advice-history-toggle { color: var(--cl-action); }
.advice-history-item.active .advice-history-chevron { transform: rotate(180deg); }
.advice-history-delete { display: grid; width: 28px; height: 28px; flex: 0 0 28px; align-self: center; margin-right: 6px; padding: 0; place-items: center; border: 0; border-radius: 6px; color: #d64545; background: transparent; cursor: pointer; transition: color .16s ease, background-color .16s ease; }
.advice-history-delete:hover:not(:disabled) { color: #bd2f2f; background: rgba(214,69,69,.11); }
.advice-history-delete:focus-visible { outline: 2px solid rgba(214,69,69,.55); outline-offset: 1px; }
.advice-history-delete:disabled { opacity: .45; cursor: not-allowed; }
.advice-delete-icon { width: 17px; height: 17px; fill: none; stroke: currentColor; stroke-width: 1.7; stroke-linecap: round; stroke-linejoin: round; }
.advice-delete-spinner { width: 14px; height: 14px; box-sizing: border-box; border: 2px solid rgba(214,69,69,.24); border-top-color: currentColor; border-radius: 50%; animation: advice-delete-spin .7s linear infinite; }
@keyframes advice-delete-spin { to { transform: rotate(360deg); } }
.advice-content { display: grid; margin-top: 16px; gap: 14px; }
.advice-summary { display: grid; margin: 0; padding: 11px 15px; grid-template-columns: auto minmax(0, 1fr); align-items: start; gap: 10px; border-left: 3px solid #4386da; border-radius: 0 7px 7px 0; background: rgba(67,134,218,.08); font-size: 13px; font-weight: 600; line-height: 1.7; }
.advice-summary > span { margin-top: 2px; padding: 2px 6px; border-radius: 4px; color: var(--cl-action); background: var(--cl-surface); font-size: 10px; font-weight: 700; white-space: nowrap; }
.priority-section { padding: 15px 16px 16px; border: 1px solid var(--cl-border-strong); border-radius: 12px; background: var(--cl-accent-soft); }
.advice-section-heading { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; }
.advice-section-heading h4 { margin: 0; color: var(--cl-text); font-size: 14px; }
.advice-section-heading span { color: var(--cl-text-muted); font-size: 10px; }
.primary-priority { margin-top: 11px; padding: 18px 19px 17px; border: 1px solid var(--cl-border); border-left: 5px solid var(--cl-accent); border-radius: 10px; background: var(--cl-surface); box-shadow: 0 5px 16px rgba(82, 57, 28, .07); }
.priority-kicker { display: inline-flex; padding: 3px 8px; border-radius: 999px; color: var(--cl-accent-dark); background: var(--cl-accent-soft); font-size: 10px; font-weight: 750; letter-spacing: .04em; }
.primary-priority h5 { margin: 8px 0 14px; color: var(--cl-text); font-size: clamp(18px, 1.8vw, 22px); font-weight: 720; letter-spacing: -.015em; line-height: 1.4; }
.primary-priority dl { display: grid; margin: 0; gap: 10px; }
.primary-priority dl > div { display: grid; grid-template-columns: 52px minmax(0, 1fr); align-items: start; gap: 10px; }
.primary-priority dt { padding-top: 1px; color: var(--cl-text-muted); font-size: 11px; font-weight: 650; }
.primary-priority dd { margin: 0; color: var(--cl-text-secondary); font-size: 12px; line-height: 1.7; }
.primary-priority .priority-action { padding-top: 10px; border-top: 1px dashed var(--cl-border); }
.primary-priority .priority-action dt { color: var(--cl-accent-dark); }
.primary-priority .priority-action dd { color: var(--cl-text); font-weight: 600; }
.secondary-priorities { display: grid; margin: 10px 0 0; padding: 0; gap: 8px; list-style: none; }
.secondary-priorities li { display: grid; padding: 12px 14px; grid-template-columns: 26px minmax(0, 1fr); align-items: start; gap: 10px; border: 1px solid var(--cl-border); border-radius: 8px; background: var(--cl-surface); }
.priority-rank { display: grid; width: 24px; height: 24px; margin-top: 1px; place-items: center; border-radius: 50%; color: var(--cl-text-secondary); background: var(--cl-surface-subtle); font-size: 11px; font-weight: 750; }
.secondary-priorities h6 { margin: 1px 0 5px; color: var(--cl-text); font-size: 13px; font-weight: 650; line-height: 1.5; }
.secondary-priorities p { margin: 2px 0 0; color: var(--cl-text-secondary); font-size: 11px; line-height: 1.65; }
.secondary-priorities em { margin-right: 6px; color: var(--cl-text-muted); font-style: normal; font-weight: 650; }
.secondary-priorities .secondary-action { color: var(--cl-text); font-weight: 550; }
.secondary-priorities .secondary-action em { color: var(--cl-accent-dark); }
.advice-details { display: grid; grid-template-columns: minmax(0, .8fr) minmax(0, 1.2fr); gap: 12px; }
.advice-details.single { grid-template-columns: 1fr; }
.advice-details > section { min-width: 0; padding: 14px 15px; border: 1px solid var(--cl-border); border-radius: 10px; background: var(--cl-surface); }
.advice-details h4 { margin: 0 0 10px; color: var(--cl-text); font-size: 12px; }
.next-steps { display: grid; margin: 0; padding: 0; gap: 10px; list-style: none; }
.next-steps li { display: grid; grid-template-columns: 22px minmax(0, 1fr); align-items: start; gap: 8px; }
.next-steps li > span { display: grid; width: 21px; height: 21px; place-items: center; border-radius: 6px; color: var(--cl-accent-dark); background: var(--cl-accent-soft); font-size: 10px; font-weight: 750; }
.next-steps p { margin: 1px 0 0; color: var(--cl-text-secondary); font-size: 12px; line-height: 1.7; }
.focus-list { display: grid; gap: 8px; }
.advice-details.single .focus-list { grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); }
.focus-list article { padding: 10px 11px; border-radius: 8px; background: var(--cl-surface-subtle); }
.focus-list strong { color: var(--cl-text); font-size: 12px; }
.focus-list p { margin: 4px 0 0; color: var(--cl-text-secondary); font-size: 11px; line-height: 1.65; }
.focus-list .focus-action { color: var(--cl-action); }
.focus-action em { margin-right: 6px; color: var(--cl-text-muted); font-style: normal; font-weight: 650; }
.advice-meta { color: var(--cl-text-muted); font-size: 10px; text-align: right; }
.recommend-panel { padding-bottom: 14px; }
.recommend-list { display: grid; margin-top: 14px; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 9px; }
.recommend-list > a { padding: 12px 13px; border: 1px solid var(--cl-border); border-radius: 8px; background: var(--cl-surface-subtle); transition: .16s ease; }
.recommend-list > a:hover { border-color: #91b9eb; transform: translateY(-1px); }
.recommend-list > a > div { display: flex; align-items: center; gap: 8px; }
.recommend-list strong { overflow: hidden; color: var(--cl-action); font-size: 12px; font-weight: 650; text-overflow: ellipsis; white-space: nowrap; }
.recommend-list > a:hover strong { text-decoration: underline; }
.difficulty { flex: 0 0 auto; padding: 2px 6px; border-radius: 4px; font-size: 9px; font-weight: 700; }
.difficulty-1 { color: #24845d; background: #def4e9; }.difficulty-2 { color: #a86712; background: #fbe8c6; }.difficulty-3 { color: #ae423d; background: #f9deda; }
@media (max-width: 1080px) { .knowledge-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); } }
@media (max-width: 820px) {
  .analytics-heading { align-items: flex-start; flex-direction: column; }
  .summary-grid, .analytics-skeleton { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .chart-grid { grid-template-columns: 1fr; }
  .weak-banner { align-items: flex-start; flex-wrap: wrap; }
  .weak-tags { flex-basis: 100%; order: 3; }
  .ai-heading { align-items: flex-start; flex-wrap: wrap; }
  .ai-heading .el-button { margin-left: 50px; }
  .recommend-list, .advice-history-list { grid-template-columns: 1fr; }
  .advice-details { grid-template-columns: 1fr; }
  .advice-details .focus-list { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 560px) {
  .summary-grid, .analytics-skeleton { grid-template-columns: 1fr; }
  .analytics-skeleton .chart { grid-column: 1; }
  .knowledge-grid, .advice-details .focus-list { grid-template-columns: 1fr; }
  .knowledge-card dl { grid-template-columns: repeat(2, 1fr); }
  .advice-summary { grid-template-columns: 1fr; gap: 5px; }
  .advice-summary > span { width: max-content; margin-top: 0; }
  .primary-priority { padding: 15px; }
  .primary-priority dl > div { grid-template-columns: 1fr; gap: 3px; }
}
</style>
