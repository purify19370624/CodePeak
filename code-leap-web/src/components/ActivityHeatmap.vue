<template>
  <section class="activity-card" aria-labelledby="activity-heatmap-title">
    <header class="activity-head">
      <div v-if="heatmap" class="activity-summary">
        <h2 id="activity-heatmap-title">
          {{ displayYear }}年共提交 <strong>{{ heatmap.totalSubmissions }}</strong> 次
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
      <div ref="periodControlRef" class="period-control" :class="{ 'is-open': periodMenuOpen }">
        <button
          ref="periodTriggerRef"
          type="button"
          class="period-trigger"
          aria-haspopup="listbox"
          :aria-expanded="periodMenuOpen"
          aria-controls="activity-period-menu"
          :aria-label="`统计年份：${displayYear}年`"
          @click="periodMenuOpen = !periodMenuOpen"
          @keydown.down.prevent="openPeriodMenu"
          @keydown.up.prevent="openPeriodMenu"
          @keydown.esc="periodMenuOpen = false"
        >
          <span>{{ displayYearLabel }}</span>
          <svg viewBox="0 0 16 16" fill="none" aria-hidden="true">
            <path d="m4 6 4 4 4-4" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
          </svg>
        </button>
        <Transition name="period-menu">
          <div
            v-if="periodMenuOpen"
            id="activity-period-menu"
            class="period-menu"
            role="listbox"
            aria-label="选择统计年份"
            @keydown="handlePeriodMenuKeydown"
          >
            <button
              v-for="option in yearOptions"
              :key="option.value"
              type="button"
              class="period-option"
              :class="{ selected: option.value === selectedYear }"
              role="option"
              :aria-selected="option.value === selectedYear"
              :data-year="option.value"
              @click="selectYear(option.value)"
            >
              <span class="period-option-label">{{ option.label }}</span>
              <svg v-if="option.value === selectedYear" viewBox="0 0 16 16" fill="none" aria-hidden="true">
                <path d="m3 8 3 3 7-7" stroke="currentColor" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round" />
              </svg>
            </button>
          </div>
        </Transition>
      </div>
    </header>

    <div
      v-if="loading"
      class="heatmap-skeleton"
      :style="{ gridTemplateColumns: `repeat(${skeletonWeeks}, 10px)` }"
      aria-label="正在加载提交日历"
    >
      <span v-for="item in skeletonWeeks" :key="item" />
    </div>

    <div v-else-if="error" class="heatmap-state" role="alert">
      <span>{{ error }}</span>
      <button type="button" @click="load()">重新加载</button>
    </div>

    <div v-else-if="heatmap" class="calendar-wrap">
      <div ref="calendarScrollRef" class="calendar-scroll">
        <div
          class="calendar-timeline"
          role="img"
          :aria-label="`${displayYearLabel}共提交 ${heatmap.totalSubmissions} 次，累计提交 ${heatmap.activeDays} 天，连续提交 ${heatmap.currentStreak} 天`"
        >
          <div
            v-for="month in monthGroups"
            :key="month.key"
            class="month-group"
            :data-month="month.key"
          >
            <div class="calendar-grid">
              <span
                v-for="(cell, index) in month.cells"
                :key="cell?.date || `pad-${month.key}-${index}`"
                class="calendar-cell"
                :class="cell ? `level-${levelOf(cell.count)}` : 'placeholder'"
                :title="cell ? `${formatDate(cell.date)} · ${cell.count} 次提交` : undefined"
                :data-date="cell?.date"
                :data-count="cell?.count"
              />
            </div>
            <div class="month-label">{{ month.label }}</div>
          </div>
        </div>
      </div>
    </div>
  </section>
</template>

<script setup>
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import { getActivityHeatmap } from '../api/activity'

const loading = ref(true)
const error = ref('')
const heatmap = ref(null)
const selectedYear = ref(null)
const availableYears = ref([])
const periodMenuOpen = ref(false)
const periodControlRef = ref(null)
const periodTriggerRef = ref(null)
const calendarScrollRef = ref(null)
const emit = defineEmits(['loaded'])
const fallbackYear = new Date().getFullYear()
let loadSequence = 0

function parseLocalDate(value) {
  return new Date(`${value}T12:00:00`)
}

const monthGroups = computed(() => {
  if (!heatmap.value?.days?.length) return []
  const groups = []
  heatmap.value.days.forEach((day) => {
    const date = parseLocalDate(day.date)
    const key = `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}`
    let group = groups.at(-1)
    if (group?.key !== key) {
      group = { key, label: `${date.getMonth() + 1}月`, days: [] }
      groups.push(group)
    }
    group.days.push(day)
  })
  return groups.map(({ days, ...group }) => {
    const leading = parseLocalDate(days[0].date).getDay()
    return {
      ...group,
      cells: [...Array.from({ length: leading }, () => null), ...days],
    }
  })
})

const displayYear = computed(() => selectedYear.value ?? fallbackYear)
const displayYearLabel = computed(() => `${displayYear.value}年`)
const yearOptions = computed(() => availableYears.value.map((year) => ({
  value: year,
  label: `${year}年`,
})))
const skeletonWeeks = 53

function levelOf(count) {
  if (count <= 0) return 0
  if (count === 1) return 1
  if (count <= 3) return 2
  if (count <= 6) return 3
  return 4
}

function formatDate(value) {
  const date = parseLocalDate(value)
  return `${date.getFullYear()}年${date.getMonth() + 1}月${date.getDate()}日`
}

async function openPeriodMenu() {
  periodMenuOpen.value = true
  await nextTick()
  const options = periodControlRef.value?.querySelectorAll('[role="option"]') || []
  const selected = Array.from(options).find((option) => option.getAttribute('aria-selected') === 'true') || options[0]
  selected?.focus()
}

function selectYear(year) {
  periodMenuOpen.value = false
  periodTriggerRef.value?.focus()
  if (year === selectedYear.value) return
  selectedYear.value = year
  load(year)
}

function handlePeriodMenuKeydown(event) {
  const options = Array.from(periodControlRef.value?.querySelectorAll('[role="option"]') || [])
  if (!options.length) return
  const currentIndex = options.indexOf(document.activeElement)
  let nextIndex = null
  if (event.key === 'ArrowDown') nextIndex = (currentIndex + 1) % options.length
  if (event.key === 'ArrowUp') nextIndex = (currentIndex - 1 + options.length) % options.length
  if (event.key === 'Home') nextIndex = 0
  if (event.key === 'End') nextIndex = options.length - 1
  if (nextIndex !== null) {
    event.preventDefault()
    options[nextIndex].focus()
    return
  }
  if (event.key === 'Escape') {
    event.preventDefault()
    periodMenuOpen.value = false
    periodTriggerRef.value?.focus()
  }
}

function handleDocumentPointerDown(event) {
  if (periodMenuOpen.value && !periodControlRef.value?.contains(event.target)) {
    periodMenuOpen.value = false
  }
}

function normalizeYear(value) {
  const year = Number(value)
  return Number.isInteger(year) && year > 0 ? year : null
}

async function load(requestedYear = selectedYear.value) {
  const requestId = ++loadSequence
  loading.value = true
  error.value = ''
  heatmap.value = null
  let loaded = false
  try {
    const result = requestedYear == null
      ? await getActivityHeatmap()
      : await getActivityHeatmap(requestedYear)
    if (requestId !== loadSequence) return
    const resultYear = normalizeYear(result.year) ?? fallbackYear
    const years = (result.availableYears || [])
      .map(normalizeYear)
      .filter((year) => year !== null)
    const normalizedYears = [...new Set(years.length ? years : [resultYear])]
    if (!normalizedYears.includes(resultYear)) normalizedYears.push(resultYear)
    normalizedYears.sort((left, right) => right - left)
    heatmap.value = result
    selectedYear.value = resultYear
    availableYears.value = normalizedYears
    emit('loaded', { ...result, year: resultYear, periodLabel: `${resultYear}年` })
    loaded = true
  } catch (requestError) {
    if (requestId !== loadSequence) return
    heatmap.value = null
    error.value = requestError?.message || '提交日历加载失败，请稍后重试'
  } finally {
    if (requestId === loadSequence) {
      loading.value = false
      if (loaded) {
        await nextTick()
        scrollToLatestMonth()
      }
    }
  }
}

function scrollToLatestMonth() {
  const scroll = calendarScrollRef.value
  if (!scroll) return
  scroll.scrollLeft = Math.max(0, scroll.scrollWidth - scroll.clientWidth)
}

onMounted(() => {
  document.addEventListener('pointerdown', handleDocumentPointerDown)
  load()
})
onBeforeUnmount(() => {
  document.removeEventListener('pointerdown', handleDocumentPointerDown)
})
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
  position: relative;
  z-index: 2;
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
  position: relative;
  flex: 0 0 auto;
}

.period-trigger {
  display: inline-flex;
  height: 36px;
  padding: 0 12px;
  align-items: center;
  gap: 12px;
  border: 0;
  border-radius: 8px;
  color: #4d4f53;
  background: #f0f0f0;
  cursor: pointer;
  font: inherit;
  font-size: 14px;
  transition: background-color 0.16s ease, box-shadow 0.16s ease;
}

.period-trigger:hover,
.period-trigger:focus-visible,
.period-control.is-open .period-trigger {
  background: #e7e8ea;
}

.period-trigger:focus-visible {
  outline: 2px solid rgba(44, 187, 93, 0.35);
  outline-offset: 2px;
}

.period-trigger svg {
  width: 16px;
  height: 16px;
  transition: transform 0.16s ease;
}

.period-control.is-open .period-trigger svg {
  transform: rotate(180deg);
}

.period-menu {
  position: absolute;
  z-index: 20;
  top: calc(100% + 6px);
  right: 0;
  width: 148px;
  padding: 6px;
  border: 1px solid #e8e9eb;
  border-radius: 10px;
  background: #fff;
  box-shadow: 0 10px 28px rgba(31, 35, 41, 0.14);
}

.period-option {
  display: flex;
  width: 100%;
  min-height: 48px;
  padding: 7px 9px;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  border: 0;
  border-radius: 7px;
  color: #3f4246;
  background: transparent;
  cursor: pointer;
  font: inherit;
  text-align: left;
}

.period-option:hover,
.period-option:focus-visible {
  background: #f3f5f4;
  outline: none;
}

.period-option.selected {
  color: #168b38;
  background: #edf8ef;
}

.period-option-label {
  min-width: max-content;
  font-size: 14px;
  font-weight: 600;
  line-height: 20px;
  white-space: nowrap;
}

.period-option > svg {
  width: 16px;
  height: 16px;
  flex: 0 0 auto;
}

.period-menu-enter-active,
.period-menu-leave-active {
  transition: opacity 0.14s ease, transform 0.14s ease;
}

.period-menu-enter-from,
.period-menu-leave-to {
  opacity: 0;
  transform: translateY(-4px) scale(0.98);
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

.calendar-timeline {
  display: flex;
  width: max-content;
  align-items: flex-start;
  gap: 16px;
}

.month-group {
  flex: 0 0 auto;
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

.month-label {
  height: 24px;
  margin-top: 8px;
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

  .period-trigger {
    height: 32px;
    padding: 0 9px;
    gap: 5px;
    font-size: 12px;
  }

  .period-menu {
    width: 140px;
  }
}
</style>
