import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ActivityHeatmap from './ActivityHeatmap.vue'
import { getActivityHeatmap } from '../api/activity'

vi.mock('../api/activity', () => ({
  getActivityHeatmap: vi.fn(),
}))

function formatLocalDate(date) {
  return [date.getFullYear(), String(date.getMonth() + 1).padStart(2, '0'), String(date.getDate()).padStart(2, '0')].join('-')
}

function makeHeatmap(year = 2026, availableYears = [2026, 2025]) {
  const start = new Date(year, 0, 1, 12)
  const end = new Date(year, 11, 31, 12)
  const nextYear = new Date(year + 1, 0, 1, 12)
  const dayCount = Math.round((nextYear.getTime() - start.getTime()) / 86400000)
  const days = Array.from({ length: dayCount }, (_, index) => {
    const date = new Date(start)
    date.setDate(start.getDate() + index)
    const value = formatLocalDate(date)
    return { date: value, count: index === dayCount - 1 ? 3 : index === dayCount - 2 ? 1 : 0 }
  })
  return {
    startDate: formatLocalDate(start),
    endDate: formatLocalDate(end),
    year,
    availableYears,
    totalSubmissions: 4,
    activeDays: 2,
    currentStreak: 2,
    longestStreak: 2,
    maxDailyCount: 3,
    days,
  }
}

describe('ActivityHeatmap', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    getActivityHeatmap.mockImplementation((year = 2026) => Promise.resolve(makeHeatmap(year)))
  })

  it('renders separate month groups, count-based green levels and complete month labels', async () => {
    const wrapper = mount(ActivityHeatmap)
    await flushPromises()

    expect(wrapper.find('.activity-summary').text()).toContain('2026年共提交 4 次')
    expect(wrapper.find('.activity-summary').text()).toContain('累计提交天数: 2')
    expect(wrapper.findAll('.calendar-cell:not(.placeholder)')).toHaveLength(365)
    expect(wrapper.findAll('.month-group')).toHaveLength(12)
    expect(wrapper.findAll('.month-label').map((label) => label.text())).toEqual([
      '1月', '2月', '3月', '4月', '5月', '6月',
      '7月', '8月', '9月', '10月', '11月', '12月',
    ])
    expect(wrapper.findAll('.calendar-cell.level-1')).toHaveLength(1)
    expect(wrapper.findAll('.calendar-cell.level-2')).toHaveLength(1)
    expect(wrapper.findAll('.calendar-cell.level-0')).toHaveLength(363)
    expect(wrapper.findAll('.calendar-cell.level-3')).toHaveLength(0)
    expect(wrapper.findAll('.calendar-cell.level-4')).toHaveLength(0)
    expect(getActivityHeatmap).toHaveBeenCalledWith()
  })

  it('keeps the same count levels when the yearly maximum changes', async () => {
    const heatmap = makeHeatmap()
    heatmap.days.at(-1).count = 7
    heatmap.maxDailyCount = 7
    getActivityHeatmap.mockResolvedValueOnce(heatmap)
    const wrapper = mount(ActivityHeatmap)
    await flushPromises()

    expect(wrapper.findAll('.calendar-cell.level-1')).toHaveLength(1)
    expect(wrapper.findAll('.calendar-cell.level-4')).toHaveLength(1)
  })

  it('lists registration years returned by the backend and reloads the selected year', async () => {
    const wrapper = mount(ActivityHeatmap)
    await flushPromises()

    const trigger = wrapper.get('.period-trigger')
    expect(trigger.attributes('aria-expanded')).toBe('false')
    await trigger.trigger('click')

    expect(trigger.attributes('aria-expanded')).toBe('true')
    expect(wrapper.find('#activity-period-menu').exists()).toBe(true)
    expect(wrapper.findAll('[role="option"]').map((option) => option.text())).toEqual([
      '2026年',
      '2025年',
    ])

    await wrapper.get('[data-year="2025"]').trigger('click')
    await flushPromises()

    expect(getActivityHeatmap).toHaveBeenLastCalledWith(2025)
    expect(wrapper.find('.period-trigger').text()).toContain('2025年')
    expect(wrapper.find('.activity-summary').text()).toContain('2025年共提交 4 次')
    expect(wrapper.find('.calendar-cell:not(.placeholder)').attributes('data-date')).toBe('2025-01-01')
    expect(wrapper.findAll('.calendar-cell:not(.placeholder)')).toHaveLength(365)
    expect(wrapper.find('#activity-period-menu').exists()).toBe(false)
  })

  it('shows the latest month after loading and after changing the year', async () => {
    const scrollWidth = vi.spyOn(Element.prototype, 'scrollWidth', 'get').mockReturnValue(1200)
    const clientWidth = vi.spyOn(Element.prototype, 'clientWidth', 'get').mockReturnValue(400)
    const scrollPosition = vi.spyOn(Element.prototype, 'scrollLeft', 'set')
    try {
      const wrapper = mount(ActivityHeatmap)
      await flushPromises()
      await wrapper.vm.$nextTick()

      expect(wrapper.find('.calendar-scroll').exists()).toBe(true)
      expect(scrollPosition).toHaveBeenLastCalledWith(800)
      const callsAfterInitialLoad = scrollPosition.mock.calls.length

      await wrapper.get('.period-trigger').trigger('click')
      await wrapper.get('[data-year="2025"]').trigger('click')
      await flushPromises()
      await wrapper.vm.$nextTick()

      expect(scrollPosition.mock.calls.length).toBeGreaterThan(callsAfterInitialLoad)
      expect(scrollPosition).toHaveBeenLastCalledWith(800)
    } finally {
      scrollWidth.mockRestore()
      clientWidth.mockRestore()
      scrollPosition.mockRestore()
    }
  })

  it('only shows the current year and ignores malformed year values', async () => {
    getActivityHeatmap.mockResolvedValueOnce(makeHeatmap(2026, [null, '', 'bad', 2026]))
    const wrapper = mount(ActivityHeatmap)
    await flushPromises()

    await wrapper.get('.period-trigger').trigger('click')

    expect(wrapper.findAll('[role="option"]').map((option) => option.text())).toEqual(['2026年'])
    expect(wrapper.find('#activity-period-menu').text()).not.toBe('年')
  })
})
