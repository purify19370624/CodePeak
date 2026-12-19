<template>
  <section class="activity-card" aria-labelledby="activity-heatmap-title">
    <header class="activity-head">
      <div v-if="heatmap" class="activity-summary">
        <h2 id="activity-heatmap-title">
          过去一年共提交 <strong>{{ heatmap.totalSubmissions }}</strong> 次
        </h2>
        <p>
          <span>累计提交天数: <b>{{ heatmap.activeDays }}</b></span>
          <span>连续提交: <b>{{ heatmap.currentStreak }}</b></span>
        </p>
      </div>
      <div v-else class="summary-skeleton" aria-hidden="true">
        <span />
        <span />
      </div>
      <div class="period-control" aria-label="统计周期：过去一年">
        <span>过去一年</span>
        <svg viewBox="0 0 16 16" fill="none" aria-hidden="true">
          <path d="m4 6 4 4 4-4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
        </svg>
      </div>
    </header>

    <div v-if="loading" class="heatmap-skeleton" aria-label="正在加载提交日历">
      <span v-for="item in 53" :key="item" />
    </div>

    <div v-else-if="error" class="heatmap-state" role="alert">
      <span>{{ error }}</span>
      <button type="button" @click="load">重新加载</button>
    </div>

    <div v-else-if="heatmap" class="calendar-wrap">
      <div class="calendar-scroll">
        <div
          class="calendar-grid"
          :style="{ '--week-count': weekCount }"
          role="img"
          :aria-label="`过去一年共提交 ${heatmap.totalSubmissions} 次，累计提交 ${heatmap.activeDays} 天，连续提交 ${heatmap.currentStreak} 天`"
        >
          <span
            v-for="(cell, index) in cells"
            :key="cell?.date || `pad-${index}`"
            class="calendar-cell"
            :class="cell ? `level-${levelOf(cell.count)}` : 'placeholder'"
            :title="cell ? `${formatDate(cell.date)} · ${cell.count} 次提交` : undefined"
            :data-date="cell?.date"
            :data-count="cell?.count"
          />
        </div>
        <div class="month-row" :style="{ width: `${weekCount * 15 - 5}px` }">
          <span
            v-for="label in monthLabels"
            :key="label.key"
            :style="{ left: `${label.week * 15}px` }"
          >{{ label.text }}</span>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
import { computed, onMounted, ref } from 'vue'
import { getActivityHeatmap } from '../api/activity'

const loading = ref(true)
const error = ref('')
const heatmap = ref(null)
const emit = defineEmits(['loaded'])

function parseLocalDate(value) {
  return new Date(`${value}T12:00:00`)
}

const cells = computed(() => {
  if (!heatmap.value?.days?.length) return []
  const leading = parseLocalDate(heatmap.value.startDate).getDay()
  const result = Array.from({ length: leading }, () => null)
  result.push(...heatmap.value.days)
  while (result.length % 7 !== 0) result.push(null)
  return result
})

const weekCount = computed(() => Math.ceil(cells.value.length / 7))

const monthLabels = computed(() => {
  if (!heatmap.value?.days?.length) return []
  const leading = parseLocalDate(heatmap.value.startDate).getDay()
  const labels = []
  let previousMonth = null
  heatmap.value.days.forEach((day, index) => {
    const date = parseLocalDate(day.date)
    const monthKey = `${date.getFullYear()}-${date.getMonth()}`
    if (monthKey === previousMonth) return
    previousMonth = monthKey
    labels.push({
      key: monthKey,
      text: `${date.getMonth() + 1}月`,
      week: Math.floor((leading + index) / 7),
    })
  })
  return labels
})

function levelOf(count) {
  if (!count) return 0
  const max = Math.max(1, heatmap.value?.maxDailyCount || 1)
  const ratio = count / max
  if (ratio <= 0.25) return 1
  if (ratio <= 0.5) return 2
  if (ratio <= 0.75) return 3
  return 4
}

function formatDate(value) {
  const date = parseLocalDate(value)
  return `${date.getFullYear()}年${date.getMonth() + 1}月${date.getDate()}日`
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    heatmap.value = await getActivityHeatmap()
    emit('loaded', heatmap.value)
  } catch (requestError) {
    heatmap.value = null
    error.value = requestError?.message || '提交日历加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped>
.activity-card {
  min-width: 0;
  overflow: hidden;
  padding: 20px 20px 14px;
  border: 0;
  border-radius: 8px;
  background: #fff;
}

.activity-head {
  display: flex;
  min-height: 66px;
  align-items: flex-start;
  justify-content: space-between;
  gap: 20px;
}

.activity-summary h2 {
  margin: 0;
  color: #2c2c2c;
  font-size: 22px;
  font-weight: 400;
  letter-spacing: -0.02em;
  line-height: 1.35;
}

.activity-summary h2 strong {
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.activity-summary p {
  display: flex;
  margin: 4px 0 0;
  gap: 28px;
  color: #777b82;
  font-size: 14px;
}

.activity-summary b {
  color: #666a70;
  font-weight: 650;
  font-variant-numeric: tabular-nums;
}

.period-control {
  display: inline-flex;
  height: 36px;
  padding: 0 12px;
  flex: 0 0 auto;
  align-items: center;
  gap: 12px;
  border-radius: 8px;
  color: #4d4f53;
  background: #f0f0f0;
  font-size: 14px;
}

.period-control svg {
  width: 16px;
  height: 16px;
}

.calendar-wrap {
  min-width: 0;
  max-width: 100%;
  margin-top: 12px;
  padding-bottom: 2px;
}

.calendar-scroll {
  max-width: 100%;
  overflow-x: auto;
  overflow-y: hidden;
  padding: 1px 1px 5px;
  scrollbar-color: #d8d8d8 transparent;
  scrollbar-width: thin;
}

.calendar-grid {
  display: grid;
  width: max-content;
  grid-auto-columns: 10px;
  grid-auto-flow: column;
  grid-template-rows: repeat(7, 10px);
  gap: 5px;
}

.calendar-cell {
  display: block;
  width: 10px;
  height: 10px;
  border-radius: 2px;
  background: #ebebeb;
  outline: 0 solid rgba(44, 187, 93, 0.35);
  transition: outline-color 0.12s ease, transform 0.12s ease;
}

.calendar-cell:not(.placeholder):hover {
  z-index: 1;
  outline-width: 2px;
  transform: scale(1.12);
}

.calendar-cell.level-1 {
  background: #c7efcf;
}

.calendar-cell.level-2 {
  background: #7add88;
}

.calendar-cell.level-3 {
  background: #3bc852;
}

.calendar-cell.level-4 {
  background: #0b9f25;
}

.calendar-cell.placeholder {
  visibility: hidden;
}

.month-row {
  position: relative;
  height: 24px;
  margin-top: 8px;
}

.month-row span {
  position: absolute;
  top: 0;
  color: #969aa0;
  font-size: 14px;
  line-height: 20px;
  white-space: nowrap;
}

.summary-skeleton span {
  display: block;
  width: 320px;
  height: 20px;
  margin-bottom: 10px;
  border-radius: 5px;
  background: linear-gradient(90deg, #f1f2f3 25%, #f8f8f8 50%, #f1f2f3 75%);
  background-size: 200% 100%;
  animation: summary-shimmer 1.4s linear infinite;
}

.summary-skeleton span:last-child {
  width: 210px;
  height: 14px;
}

.heatmap-skeleton {
  display: grid;
  height: 100px;
  margin-top: 10px;
  grid-template-columns: repeat(53, 10px);
  grid-template-rows: repeat(7, 10px);
  gap: 5px;
  overflow: hidden;
}

.heatmap-skeleton span {
  border-radius: 2px;
  background: #f0f1f2;
}

.heatmap-state {
  display: flex;
  min-height: 120px;
  align-items: center;
  justify-content: center;
  gap: 12px;
  color: #8a8d92;
  font-size: 13px;
}

.heatmap-state button {
  padding: 5px 10px;
  border: 1px solid #dcdfe3;
  border-radius: 6px;
  color: #3d4045;
  background: #fff;
  cursor: pointer;
}

@keyframes summary-shimmer {
  to { background-position: -200% 0; }
}

@media (max-width: 720px) {
  .activity-card {
    padding: 18px 16px 14px;
  }

  .activity-head {
    min-height: 74px;
  }

  .activity-summary h2 {
    font-size: 20px;
  }

  .activity-summary p {
    gap: 14px;
    font-size: 12px;
  }

  .period-control {
    height: 32px;
    padding: 0 9px;
    gap: 5px;
    font-size: 12px;
  }
}
</style>
