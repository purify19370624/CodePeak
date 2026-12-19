import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import ActivityHeatmap from './ActivityHeatmap.vue'
import { getActivityHeatmap } from '../api/activity'

vi.mock('../api/activity', () => ({
  getActivityHeatmap: vi.fn(),
}))

function makeHeatmap() {
  const start = new Date('2025-12-20T12:00:00')
  const days = Array.from({ length: 365 }, (_, index) => {
    const date = new Date(start)
    date.setDate(start.getDate() + index)
    const value = [date.getFullYear(), String(date.getMonth() + 1).padStart(2, '0'), String(date.getDate()).padStart(2, '0')].join('-')
    return { date: value, count: index === 364 ? 3 : index === 363 ? 1 : 0 }
  })
  return {
    startDate: '2025-12-20',
    endDate: '2026-12-19',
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
    getActivityHeatmap.mockResolvedValue(makeHeatmap())
  })

  it('renders 365 days, four green levels and the 13-month labels', async () => {
    const wrapper = mount(ActivityHeatmap)
    await flushPromises()

    expect(wrapper.find('.activity-summary').text()).toContain('过去一年共提交 4 次')
    expect(wrapper.find('.activity-summary').text()).toContain('累计提交天数: 2')
    expect(wrapper.findAll('.calendar-cell:not(.placeholder)')).toHaveLength(365)
    expect(wrapper.findAll('.month-row span')).toHaveLength(13)
    expect(wrapper.findAll('.calendar-cell.level-4')).toHaveLength(1)
    expect(wrapper.findAll('.calendar-cell.level-2')).toHaveLength(1)
    expect(wrapper.findAll('.calendar-cell.level-0')).toHaveLength(363)
  })
})
