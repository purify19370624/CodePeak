<template>
  <div class="runtime-monitor">
    <section class="monitor-hero" :class="`is-${heroStatus}`">
      <div class="hero-state">
        <span class="hero-signal" aria-hidden="true">
          <svg viewBox="0 0 24 24" fill="none"><path d="M3 12h4l2.2-5.5L13 17l2.4-5H21" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>
        </span>
        <div>
          <span class="eyebrow">系统状态</span>
          <h2>{{ heroTitle }}</h2>
          <p>{{ heroDescription }}</p>
        </div>
      </div>
      <div class="hero-controls">
        <div class="updated-at">
          <span>最后更新</span>
          <strong>{{ overview ? formatDateTime(overview.checkedAt) : '—' }}</strong>
        </div>
        <el-button :loading="loading || refreshing" :disabled="loading || refreshing" @click="load()">刷新数据</el-button>
        <label class="auto-refresh">
          <el-switch v-model="autoRefresh" :disabled="!overview" />
          <span>每 15 秒自动刷新</span>
        </label>
      </div>
    </section>

    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon class="monitor-alert">
      <template #default>{{ overview ? '当前展示的是上次成功采集的数据，后台会继续尝试恢复连接。' : '请确认后端服务可用，并检查当前账号的管理员权限。' }}</template>
    </el-alert>

    <div v-if="loading && !overview" class="loading-grid" aria-label="正在采集监控数据">
      <div v-for="index in 4" :key="index" class="skeleton-card"><i /><span /><small /></div>
    </div>

    <section v-else-if="!overview" class="empty-monitor">
      <span class="empty-icon">!</span>
      <h3>暂时无法获取运行数据</h3>
      <p>请确认后端服务可用，并检查当前账号的管理员权限。</p>
      <el-button type="primary" @click="load()">重新加载</el-button>
    </section>

    <template v-else>
      <section class="section-label">
        <div><span>01</span><h3>基础服务</h3></div>
        <p>实时探针结果，访问耗时包含本次检查</p>
      </section>
      <section class="component-grid" aria-label="基础服务状态">
        <article v-for="component in overview.components" :key="component.key" class="component-card" :class="component.status.toLowerCase()">
          <div class="component-top">
            <span class="component-icon" aria-hidden="true">
              <svg v-if="component.key === 'backend'" viewBox="0 0 24 24" fill="none"><rect x="4" y="5" width="16" height="5" rx="1.5" stroke="currentColor" stroke-width="1.6"/><rect x="4" y="14" width="16" height="5" rx="1.5" stroke="currentColor" stroke-width="1.6"/><path d="M7.5 7.5h.01M7.5 16.5h.01" stroke="currentColor" stroke-width="2.4" stroke-linecap="round"/></svg>
              <svg v-else-if="component.key === 'database'" viewBox="0 0 24 24" fill="none"><ellipse cx="12" cy="6" rx="7" ry="3" stroke="currentColor" stroke-width="1.6"/><path d="M5 6v6c0 1.7 3.1 3 7 3s7-1.3 7-3V6M5 12v6c0 1.7 3.1 3 7 3s7-1.3 7-3v-6" stroke="currentColor" stroke-width="1.6"/></svg>
              <svg v-else-if="component.key === 'redis'" viewBox="0 0 24 24" fill="none"><path d="m12 4 8 4-8 4-8-4 8-4Zm-8 8 8 4 8-4M4 16l8 4 8-4" stroke="currentColor" stroke-width="1.6" stroke-linejoin="round"/></svg>
              <svg v-else viewBox="0 0 24 24" fill="none"><path d="m8 7-5 5 5 5M16 7l5 5-5 5M14 4l-4 16" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"/></svg>
            </span>
            <span class="status-pill"><i />{{ component.status === 'UP' ? '运行正常' : '服务异常' }}</span>
          </div>
          <h3>{{ component.name }}</h3>
          <p>{{ component.detail }}</p>
          <div class="component-foot">
            <span>检查耗时</span>
            <strong>{{ component.key === 'backend' ? '即时响应' : `${component.latencyMs} ms` }}</strong>
          </div>
        </article>
      </section>

      <section class="section-label resource-label">
        <div><span>02</span><h3>运行资源</h3></div>
        <p>当前后端进程与 JVM 的即时快照</p>
      </section>
      <section class="resource-grid" aria-label="运行资源指标">
        <article class="metric-card">
          <div class="metric-head"><span>进程 CPU</span><small :class="{ warn: thresholdReached(overview.runtime.processCpuUsagePercent) }">{{ resourceHint(overview.runtime.processCpuUsagePercent) }}</small></div>
          <strong>{{ formatPercent(overview.runtime.processCpuUsagePercent) }}</strong>
          <div class="meter"><i :class="{ warn: thresholdReached(overview.runtime.processCpuUsagePercent) }" :style="{ width: meterWidth(overview.runtime.processCpuUsagePercent) }" /></div>
          <p>系统 CPU {{ formatPercent(overview.runtime.systemCpuUsagePercent) }} · {{ overview.runtime.availableProcessors }} 个可用核心</p>
        </article>
        <article class="metric-card">
          <div class="metric-head"><span>JVM 堆内存</span><small :class="{ warn: thresholdReached(overview.runtime.heapUsagePercent) }">{{ resourceHint(overview.runtime.heapUsagePercent) }}</small></div>
          <strong>{{ formatPercent(overview.runtime.heapUsagePercent) }}</strong>
          <div class="meter"><i :class="{ warn: thresholdReached(overview.runtime.heapUsagePercent) }" :style="{ width: meterWidth(overview.runtime.heapUsagePercent) }" /></div>
          <p>已用 {{ formatBytes(overview.runtime.heapUsedBytes) }} / 上限 {{ formatBytes(overview.runtime.heapMaxBytes) }}</p>
        </article>
        <article class="metric-card plain-metric">
          <div class="metric-head"><span>活跃线程</span><small>实时</small></div>
          <strong>{{ formatInteger(overview.runtime.liveThreads) }}</strong>
          <div class="metric-detail-row"><span>守护线程</span><b>{{ formatInteger(overview.runtime.daemonThreads) }}</b></div>
          <div class="metric-detail-row"><span>历史峰值</span><b>{{ formatInteger(overview.runtime.peakThreads) }}</b></div>
        </article>
        <article class="metric-card plain-metric">
          <div class="metric-head"><span>持续运行</span><small>本次启动</small></div>
          <strong class="uptime-value">{{ formatDuration(overview.uptimeSeconds) }}</strong>
          <div class="metric-detail-row"><span>可用处理器</span><b>{{ overview.runtime.availableProcessors }} 核</b></div>
          <div class="metric-detail-row"><span>堆已提交</span><b>{{ formatBytes(overview.runtime.heapCommittedBytes) }}</b></div>
        </article>
      </section>

      <section class="workload-grid">
        <article class="monitor-card judge-card">
          <header class="card-head">
            <div><h3>判题负载</h3><p>当前实例执行情况与全局等待队列</p></div>
            <span class="capacity-badge">可用容量 {{ formatInteger(overview.judge.capacityAvailable) }} / {{ formatInteger(overview.judge.capacityTotal) }}</span>
          </header>
          <div class="judge-stats">
            <div><span>活跃任务</span><strong>{{ formatInteger(overview.judge.activeTasks) }}</strong><small>当前实例正在执行</small></div>
            <div><span>等待队列</span><strong>{{ formatInteger(overview.judge.pendingTasks) }}</strong><small>数据库中的待判题任务</small></div>
            <div><span>最久等待</span><strong>{{ formatSeconds(overview.judge.oldestPendingSeconds) }}</strong><small>最早任务的已等待时间</small></div>
          </div>
          <div class="capacity-line">
            <div><span>并发容量占用</span><b>{{ formatPercent(capacityUsage) }}</b></div>
            <div class="meter"><i :style="{ width: meterWidth(capacityUsage) }" /></div>
          </div>
          <div class="result-distribution">
            <div class="subhead"><span>本次启动累计判题结果</span><b>{{ formatInteger(completedTotal) }} 次</b></div>
            <div class="result-grid">
              <div v-for="item in completedItems" :key="item.status" :class="item.tone"><span>{{ item.label }}</span><strong>{{ formatInteger(item.count) }}</strong></div>
            </div>
          </div>
          <footer class="card-foot">准入累计放行 {{ formatInteger(overview.judge.admissionAllowed) }} 次，拒绝 {{ formatInteger(overview.judge.admissionRejected) }} 次</footer>
        </article>

        <div class="side-stack">
          <article class="monitor-card pool-card">
            <header class="card-head"><div><h3>数据库连接池</h3><p>HikariCP 实时连接占用</p></div><span class="mini-state" :class="{ off: !overview.databasePool.available }">{{ overview.databasePool.available ? '采集中' : '不可用' }}</span></header>
            <template v-if="overview.databasePool.available">
              <div class="pool-main"><strong>{{ formatPercent(overview.databasePool.usagePercent) }}</strong><span>活跃连接占比</span></div>
              <div class="meter"><i :class="{ warn: thresholdReached(overview.databasePool.usagePercent, 95) }" :style="{ width: meterWidth(overview.databasePool.usagePercent) }" /></div>
              <div class="compact-stats"><div><span>活跃</span><b>{{ overview.databasePool.activeConnections }}</b></div><div><span>空闲</span><b>{{ overview.databasePool.idleConnections }}</b></div><div><span>等待线程</span><b>{{ overview.databasePool.waitingThreads }}</b></div><div><span>最大连接</span><b>{{ overview.databasePool.maxConnections }}</b></div></div>
            </template>
            <p v-else class="unavailable-note">连接池指标暂不可用，请先检查数据库连接。</p>
          </article>

          <article class="monitor-card traffic-card">
            <header class="card-head"><div><h3>HTTP 流量</h3><p>本次启动以来的接口请求</p></div></header>
            <div class="traffic-stats">
              <div><span>累计请求</span><strong>{{ formatInteger(overview.http.requests) }}</strong></div>
              <div><span>平均响应</span><strong>{{ formatLatency(overview.http.averageLatencyMs) }}</strong></div>
              <div :class="{ 'has-error': overview.http.serverErrors > 0 }"><span>5xx 错误</span><strong>{{ formatInteger(overview.http.serverErrors) }}</strong></div>
            </div>
          </article>
        </div>
      </section>

      <section class="monitor-card trend-card">
        <header class="card-head">
          <div><h3>资源趋势</h3><p>当前页面停留期间每 15 秒采样，最多保留最近 6 分钟</p></div>
          <div class="chart-legend"><span><i class="cpu-dot" />进程 CPU</span><span><i class="heap-dot" />JVM 堆</span></div>
        </header>
        <EChart :option="trendOption" aria-label="进程 CPU 与 JVM 堆内存使用率趋势" height="240px" />
      </section>
    </template>
  </div>
</template>

<script setup>
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { getRuntimeMonitor } from '../../api/monitor'
import EChart from '../../components/EChart.vue'

const POLL_INTERVAL = 15000
const MAX_HISTORY = 24
const TERMINAL_STATUSES = [
  ['AC', '通过', 'good'],
  ['WA', '答案错误', 'warm'],
  ['TLE', '超时', 'warm'],
  ['MLE', '内存超限', 'warm'],
  ['OLE', '输出超限', 'warm'],
  ['RE', '运行错误', 'warm'],
  ['CE', '编译错误', 'neutral'],
  ['SE', '系统错误', 'bad'],
]

const overview = ref(null)
const loading = ref(true)
const refreshing = ref(false)
const autoRefresh = ref(true)
const error = ref('')
const history = ref([])
let pollTimer

const heroStatus = computed(() => overview.value?.status?.toLowerCase() || 'checking')
const heroTitle = computed(() => {
  if (!overview.value) return loading.value ? '正在采集运行状态' : '运行状态未知'
  return { healthy: '系统运行正常', warning: '部分指标需要关注', down: '基础服务发生异常' }[heroStatus.value] || '运行状态未知'
})
const heroDescription = computed(() => {
  if (!overview.value) return '正在检查后端、数据库与外部依赖'
  if (heroStatus.value === 'down') return '至少一项基础服务不可用，请优先排查下方标红的组件'
  if (heroStatus.value === 'warning') return '基础服务仍可响应，但配置或资源指标已进入关注区间'
  return '所有基础服务可用，当前资源使用处于正常范围'
})
const capacityUsage = computed(() => {
  const judge = overview.value?.judge
  if (!judge?.capacityTotal || judge.capacityAvailable == null) return null
  return Math.max(0, Math.min(100, ((judge.capacityTotal - judge.capacityAvailable) / judge.capacityTotal) * 100))
})
const completedItems = computed(() => TERMINAL_STATUSES.map(([status, label, tone]) => ({
  status, label, tone, count: overview.value?.judge?.completedByStatus?.[status] ?? 0,
})))
const completedTotal = computed(() => completedItems.value.reduce((sum, item) => sum + item.count, 0))
const trendOption = computed(() => ({
  animationDuration: 280,
  color: ['#2f6fed', '#16a085'],
  tooltip: { trigger: 'axis', confine: true, valueFormatter: (value) => value == null ? '—' : `${value}%` },
  grid: { left: 44, right: 22, top: 20, bottom: 30 },
  xAxis: {
    type: 'category', boundaryGap: false, data: history.value.map((item) => item.label),
    axisLine: { lineStyle: { color: '#dce4f0' } }, axisTick: { show: false },
    axisLabel: { color: '#8792a5', fontSize: 11, interval: 'auto' },
  },
  yAxis: {
    type: 'value', min: 0, max: 100, interval: 25,
    axisLabel: { color: '#8792a5', fontSize: 11, formatter: '{value}%' },
    splitLine: { lineStyle: { color: '#edf1f7', type: 'dashed' } },
  },
  series: [
    {
      name: '进程 CPU', type: 'line', smooth: 0.35, showSymbol: history.value.length < 3, symbolSize: 6,
      data: history.value.map((item) => item.cpu), lineStyle: { width: 2.5 },
      areaStyle: { color: 'rgba(47, 111, 237, 0.08)' },
    },
    {
      name: 'JVM 堆', type: 'line', smooth: 0.35, showSymbol: history.value.length < 3, symbolSize: 6,
      data: history.value.map((item) => item.heap), lineStyle: { width: 2.5 },
      areaStyle: { color: 'rgba(22, 160, 133, 0.06)' },
    },
  ],
}))

function recordSample(data) {
  const date = new Date(data.checkedAt)
  history.value = [...history.value, {
    label: date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false }),
    cpu: data.runtime.processCpuUsagePercent,
    heap: data.runtime.heapUsagePercent,
  }].slice(-MAX_HISTORY)
}

async function load(silent = false) {
  if (loading.value && overview.value) return
  if (refreshing.value) return
  if (silent) refreshing.value = true
  else loading.value = true
  try {
    const data = await getRuntimeMonitor()
    overview.value = data
    recordSample(data)
    error.value = ''
  } catch (e) {
    error.value = e?.response?.data?.message || e?.message || '运行数据加载失败'
  } finally {
    loading.value = false
    refreshing.value = false
  }
}

function startPolling() {
  clearInterval(pollTimer)
  pollTimer = undefined
  if (!autoRefresh.value) return
  pollTimer = window.setInterval(() => {
    if (document.visibilityState === 'visible') load(true)
  }, POLL_INTERVAL)
}

function handleVisibility() {
  if (document.visibilityState === 'visible' && autoRefresh.value && overview.value) load(true)
}

watch(autoRefresh, startPolling)

onMounted(() => {
  load()
  startPolling()
  document.addEventListener('visibilitychange', handleVisibility)
})

onBeforeUnmount(() => {
  clearInterval(pollTimer)
  document.removeEventListener('visibilitychange', handleVisibility)
})

function finite(value) {
  return typeof value === 'number' && Number.isFinite(value)
}

function formatInteger(value) {
  return finite(value) ? new Intl.NumberFormat('zh-CN').format(value) : '—'
}

function formatPercent(value) {
  return finite(value) ? `${value.toFixed(1)}%` : '—'
}

function formatBytes(value) {
  if (!finite(value)) return '—'
  if (value < 1024) return `${value} B`
  const units = ['KB', 'MB', 'GB', 'TB']
  let size = value / 1024
  let unit = 0
  while (size >= 1024 && unit < units.length - 1) {
    size /= 1024
    unit += 1
  }
  return `${size >= 100 ? size.toFixed(0) : size.toFixed(1)} ${units[unit]}`
}

function formatDuration(seconds) {
  if (!finite(seconds)) return '—'
  const days = Math.floor(seconds / 86400)
  const hours = Math.floor((seconds % 86400) / 3600)
  const minutes = Math.floor((seconds % 3600) / 60)
  if (days > 0) return `${days} 天 ${hours} 小时`
  if (hours > 0) return `${hours} 小时 ${minutes} 分`
  return minutes > 0 ? `${minutes} 分钟` : `${Math.floor(seconds)} 秒`
}

function formatSeconds(value) {
  if (!finite(value)) return '—'
  if (value < 60) return `${value.toFixed(1)} 秒`
  return `${Math.floor(value / 60)} 分 ${Math.floor(value % 60)} 秒`
}

function formatLatency(value) {
  if (!finite(value)) return '—'
  return value >= 1000 ? `${(value / 1000).toFixed(2)} s` : `${value.toFixed(value < 10 ? 1 : 0)} ms`
}

function formatDateTime(value) {
  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return '—'
  return date.toLocaleString('zh-CN', { month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false })
}

function meterWidth(value) {
  return `${finite(value) ? Math.max(0, Math.min(100, value)) : 0}%`
}

function thresholdReached(value, threshold = 90) {
  return finite(value) && value >= threshold
}

function resourceHint(value) {
  if (!finite(value)) return '等待采样'
  if (value >= 90) return '高负载'
  if (value >= 75) return '接近上限'
  return '运行平稳'
}
</script>

<style scoped>
.runtime-monitor { padding-bottom: 12px; color: #25334d; }
.monitor-hero { position: relative; display: flex; min-height: 132px; padding: 25px 28px; align-items: center; justify-content: space-between; gap: 24px; overflow: hidden; border: 1px solid #cfe1fb; border-radius: 16px; background: linear-gradient(122deg, #fff 10%, #f1f7ff 100%); box-shadow: 0 10px 32px rgba(45, 79, 145, .07); }
.monitor-hero::after { position: absolute; right: 27%; bottom: -55px; width: 210px; height: 150px; border: 1px solid rgba(47, 111, 237, .08); border-radius: 50%; content: ''; transform: rotate(-12deg); }
.monitor-hero.is-warning { border-color: #f2d8ae; background: linear-gradient(122deg, #fff 10%, #fff9ed 100%); }
.monitor-hero.is-down { border-color: #f3c8c8; background: linear-gradient(122deg, #fff 10%, #fff4f3 100%); }
.hero-state { position: relative; z-index: 1; display: flex; align-items: center; gap: 17px; }
.hero-signal { display: grid; width: 52px; height: 52px; flex: 0 0 auto; place-items: center; border-radius: 15px; color: #16875d; background: #dff7ed; box-shadow: 0 9px 20px rgba(22, 135, 93, .14); }
.hero-signal svg { width: 29px; height: 29px; }
.is-warning .hero-signal { color: #b36b08; background: #fff0d4; box-shadow: 0 9px 20px rgba(179, 107, 8, .13); }
.is-down .hero-signal { color: #cf3f3c; background: #ffe2e0; box-shadow: 0 9px 20px rgba(207, 63, 60, .13); }
.is-checking .hero-signal { color: #3d7de4; background: #e5efff; }
.eyebrow { color: #7c899e; font-size: 12px; font-weight: 650; letter-spacing: .08em; }
.hero-state h2 { margin: 2px 0 3px; color: #17243b; font-size: 22px; letter-spacing: -.02em; }
.hero-state p { margin: 0; color: #6c7b92; font-size: 13px; }
.hero-controls { position: relative; z-index: 1; display: flex; align-items: center; gap: 12px; }
.updated-at { display: grid; margin-right: 5px; text-align: right; }
.updated-at span { color: #8995a8; font-size: 11px; }
.updated-at strong { color: #3c4c66; font: 600 12px var(--cl-font-mono); }
.auto-refresh { display: inline-flex; align-items: center; gap: 7px; color: #5d6d84; font-size: 12px; white-space: nowrap; }
.monitor-alert { margin-top: 14px; }
.section-label { display: flex; margin: 25px 2px 11px; align-items: center; justify-content: space-between; }
.section-label > div { display: flex; align-items: center; gap: 9px; }
.section-label span { color: #2f6fed; font: 700 11px var(--cl-font-mono); }
.section-label h3 { margin: 0; color: #25334d; font-size: 15px; }
.section-label p { margin: 0; color: #8a96a8; font-size: 12px; }
.component-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.component-card, .metric-card, .monitor-card { border: 1px solid #e4ebf5; border-radius: 14px; background: #fff; box-shadow: 0 7px 24px rgba(45, 79, 145, .055); }
.component-card { position: relative; min-width: 0; padding: 18px 19px 14px; overflow: hidden; }
.component-card::before { position: absolute; top: 0; right: 0; left: 0; height: 3px; background: #35b982; content: ''; }
.component-card.down::before { background: #e35450; }
.component-top { display: flex; align-items: center; justify-content: space-between; }
.component-icon { display: grid; width: 38px; height: 38px; place-items: center; border-radius: 10px; color: #3776df; background: #edf4ff; }
.component-icon svg { width: 22px; height: 22px; }
.status-pill { display: inline-flex; align-items: center; gap: 5px; color: #18825d; font-size: 11px; font-weight: 650; }
.status-pill i { width: 6px; height: 6px; border-radius: 50%; background: #28b47c; box-shadow: 0 0 0 3px rgba(40, 180, 124, .13); }
.down .status-pill { color: #c9413d; }
.down .status-pill i { background: #e35450; box-shadow: 0 0 0 3px rgba(227, 84, 80, .13); }
.component-card h3 { margin: 13px 0 3px; color: #1e2e48; font-size: 16px; }
.component-card p { min-height: 37px; margin: 0; color: #738097; font-size: 12px; line-height: 1.5; }
.component-foot { display: flex; margin-top: 13px; padding-top: 10px; align-items: center; justify-content: space-between; border-top: 1px solid #eef2f7; color: #8b96a8; font-size: 11px; }
.component-foot strong { color: #43536d; font: 600 11px var(--cl-font-mono); }
.resource-label { margin-top: 25px; }
.resource-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; }
.metric-card { min-width: 0; padding: 18px 19px 15px; }
.metric-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.metric-head span { color: #596a82; font-size: 12px; font-weight: 650; }
.metric-head small { padding: 2px 7px; border-radius: 999px; color: #19805e; background: #eaf8f2; font-size: 10px; }
.metric-head small.warn { color: #ad6105; background: #fff0d7; }
.metric-card > strong { display: block; margin: 10px 0 10px; color: #1b2b44; font-size: 29px; font-weight: 720; letter-spacing: -.04em; line-height: 1.1; }
.metric-card > strong.uptime-value { font-size: 24px; letter-spacing: -.025em; }
.meter { height: 6px; overflow: hidden; border-radius: 99px; background: #edf1f6; }
.meter i { display: block; min-width: 2px; height: 100%; border-radius: inherit; background: linear-gradient(90deg, #4f8ff7, #2f6fed); transition: width .35s ease; }
.meter i.warn { background: linear-gradient(90deg, #f1ae45, #e47938); }
.metric-card p { margin: 10px 0 0; overflow: hidden; color: #8a95a6; font-size: 11px; text-overflow: ellipsis; white-space: nowrap; }
.metric-detail-row { display: flex; padding: 6px 0; align-items: center; justify-content: space-between; border-top: 1px solid #eef2f7; color: #8a95a6; font-size: 11px; }
.metric-detail-row b { color: #46566f; font: 600 11px var(--cl-font-mono); }
.workload-grid { display: grid; margin-top: 14px; grid-template-columns: minmax(0, 1.65fr) minmax(290px, 1fr); gap: 14px; }
.monitor-card { min-width: 0; padding: 21px 22px; }
.card-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 14px; }
.card-head h3 { margin: 0 0 3px; color: #1e2e48; font-size: 15px; }
.card-head p { margin: 0; color: #8995a8; font-size: 11px; }
.capacity-badge, .mini-state { padding: 4px 9px; border-radius: 999px; color: #315fae; background: #edf4ff; font-size: 10px; font-weight: 650; white-space: nowrap; }
.mini-state { color: #1a8461; background: #eaf8f2; }
.mini-state.off { color: #a24440; background: #fff0ef; }
.judge-stats { display: grid; margin-top: 19px; grid-template-columns: repeat(3, 1fr); overflow: hidden; border: 1px solid #e9eef6; border-radius: 11px; background: #fafcff; }
.judge-stats > div { display: grid; min-width: 0; padding: 14px 15px; }
.judge-stats > div + div { border-left: 1px solid #e9eef6; }
.judge-stats span { color: #78869b; font-size: 11px; }
.judge-stats strong { margin: 3px 0 1px; color: #20314b; font: 700 23px var(--cl-font-mono); }
.judge-stats small { overflow: hidden; color: #9aa4b3; font-size: 10px; text-overflow: ellipsis; white-space: nowrap; }
.capacity-line { margin-top: 18px; }
.capacity-line > div:first-child { display: flex; margin-bottom: 7px; align-items: center; justify-content: space-between; color: #65758d; font-size: 11px; }
.capacity-line b { color: #334863; font: 650 11px var(--cl-font-mono); }
.result-distribution { margin-top: 19px; }
.subhead { display: flex; margin-bottom: 8px; align-items: center; justify-content: space-between; color: #687990; font-size: 11px; }
.subhead b { color: #3b4e69; font: 650 11px var(--cl-font-mono); }
.result-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 7px; }
.result-grid > div { display: flex; padding: 8px 9px; align-items: center; justify-content: space-between; border-radius: 8px; color: #53667f; background: #f5f8fc; font-size: 10px; }
.result-grid strong { color: #263a56; font: 700 12px var(--cl-font-mono); }
.result-grid .good { color: #167a58; background: #ebf9f2; }
.result-grid .warm { color: #9b650e; background: #fff7e8; }
.result-grid .bad { color: #b13e3a; background: #fff0ef; }
.card-foot { margin-top: 16px; padding-top: 11px; border-top: 1px solid #edf1f6; color: #8b96a7; font-size: 10px; }
.side-stack { display: grid; min-width: 0; gap: 14px; }
.pool-main { display: flex; margin-top: 14px; align-items: baseline; gap: 8px; }
.pool-main strong { color: #20314b; font: 720 25px var(--cl-font-sans); letter-spacing: -.035em; }
.pool-main span { color: #8a96a8; font-size: 11px; }
.pool-card .meter { margin-top: 7px; }
.compact-stats { display: grid; margin-top: 15px; grid-template-columns: repeat(4, 1fr); gap: 6px; }
.compact-stats > div { display: grid; padding: 7px 8px; border-radius: 8px; background: #f6f9fd; gap: 1px; }
.compact-stats span { color: #8b96a7; font-size: 10px; }
.compact-stats b { color: #3e506a; font: 650 12px var(--cl-font-mono); }
.traffic-stats { display: grid; margin-top: 14px; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.traffic-stats > div { display: grid; padding: 9px 10px; border-radius: 9px; background: #f6f9fd; gap: 2px; }
.traffic-stats span { color: #8995a7; font-size: 10px; }
.traffic-stats strong { color: #324760; font: 680 15px var(--cl-font-mono); }
.traffic-stats .has-error { background: #fff1f0; }
.traffic-stats .has-error strong { color: #c64642; }
.unavailable-note { margin: 18px 0 4px; color: #9a6c6b; font-size: 12px; }
.trend-card { margin-top: 14px; }
.chart-legend { display: flex; align-items: center; gap: 15px; color: #718097; font-size: 11px; }
.chart-legend span { display: inline-flex; align-items: center; gap: 5px; }
.chart-legend i { width: 7px; height: 7px; border-radius: 50%; }
.cpu-dot { background: #2f6fed; }
.heap-dot { background: #16a085; }
.loading-grid { display: grid; margin-top: 25px; grid-template-columns: repeat(4, 1fr); gap: 14px; }
.skeleton-card { display: grid; height: 174px; padding: 20px; align-content: start; border: 1px solid #e4ebf5; border-radius: 14px; background: #fff; gap: 13px; }
.skeleton-card i, .skeleton-card span, .skeleton-card small { display: block; border-radius: 7px; background: linear-gradient(90deg, #edf2f8, #f8fafc, #edf2f8); background-size: 200% 100%; animation: shimmer 1.4s infinite; }
.skeleton-card i { width: 38px; height: 38px; }
.skeleton-card span { width: 58%; height: 17px; }
.skeleton-card small { width: 86%; height: 11px; }
.empty-monitor { display: grid; min-height: 300px; margin-top: 16px; place-items: center; align-content: center; border: 1px solid #e4ebf5; border-radius: 16px; background: #fff; text-align: center; }
.empty-icon { display: grid; width: 45px; height: 45px; place-items: center; border-radius: 50%; color: #c84a46; background: #ffefed; font-size: 22px; font-weight: 750; }
.empty-monitor h3 { margin: 12px 0 4px; color: #263851; font-size: 16px; }
.empty-monitor p { margin: 0 0 15px; color: #8290a4; font-size: 12px; }
@keyframes shimmer { to { background-position: -200% 0; } }
@media (max-width: 1180px) {
  .monitor-hero { align-items: flex-start; flex-direction: column; }
  .hero-controls { width: 100%; }
  .updated-at { margin-right: auto; text-align: left; }
  .component-grid, .resource-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 880px) {
  .workload-grid { grid-template-columns: 1fr; }
  .side-stack { grid-template-columns: repeat(2, minmax(0, 1fr)); }
}
@media (max-width: 620px) {
  .monitor-hero { padding: 20px; }
  .hero-controls { align-items: flex-start; flex-wrap: wrap; }
  .updated-at { width: 100%; }
  .component-grid, .resource-grid, .side-stack, .loading-grid { grid-template-columns: 1fr; }
  .section-label p { display: none; }
  .judge-card { padding: 18px 15px; }
  .judge-stats > div { padding: 11px 9px; }
  .judge-stats strong { font-size: 19px; }
  .result-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .trend-card { padding-inline: 14px; }
  .chart-legend { display: none; }
}
@media (prefers-reduced-motion: reduce) {
  .skeleton-card i, .skeleton-card span, .skeleton-card small { animation: none; }
  .meter i { transition: none; }
}
</style>
