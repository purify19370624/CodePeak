import { flushPromises, mount } from '@vue/test-utils'
import { h } from 'vue'
import { beforeEach, describe, expect, it, vi } from 'vitest'

const messageMocks = vi.hoisted(() => ({
  confirm: vi.fn(),
  success: vi.fn(),
}))

vi.mock('element-plus/es', () => ({
  ElAlert: { name: 'ElAlert', template: '<div><slot /></div>' },
  ElButton: { name: 'ElButton', template: '<button><slot /></button>' },
  ElMessage: { success: messageMocks.success },
  ElMessageBox: { confirm: messageMocks.confirm },
}))

vi.mock('../../api/analytics', () => ({
  deleteLearningAdvice: vi.fn(),
  generateLearningAdvice: vi.fn(),
  getLearningAdviceHistory: vi.fn(),
  getLearningAnalytics: vi.fn(),
  getLearningRecommendations: vi.fn(),
}))

import {
  deleteLearningAdvice,
  getLearningAdviceHistory,
  getLearningAnalytics,
  getLearningRecommendations,
} from '../../api/analytics'
import AnalyticsOverview from './AnalyticsOverview.vue'

const ElButtonStub = {
  inheritAttrs: false,
  props: { disabled: Boolean, loading: Boolean },
  emits: ['click'],
  setup(props, { attrs, emit, slots }) {
    return () => h('button', {
      ...attrs,
      type: 'button',
      disabled: props.disabled || props.loading,
      onClick: (event) => emit('click', event),
    }, slots.default?.())
  },
}

const confirmSpy = messageMocks.confirm
const successSpy = messageMocks.success

function adviceRecord(id, summary, generatedAt) {
  return {
    id,
    summary,
    priorities: [{ title: `${summary}的首要任务`, evidence: '最近几次提交反复出现答案错误', action: '先复盘一道答错的题' }],
    focusPoints: [],
    actionPlan: [`${summary}的练习安排`],
    modelName: 'test-model',
    generatedAt,
  }
}

function overview() {
  return {
    summary: {
      practicedProblems: 3,
      passedProblems: 2,
      problemPassRate: 66.7,
      firstSubmissionPassRate: 33.3,
      submissionsLast7Days: 5,
      activeDaysLast7Days: 3,
      submissionPassRate: 40,
      totalSubmissions: 5,
    },
    knowledgePoints: [],
    errorDistribution: [],
    practiceTrend: Array.from({ length: 14 }, (_, index) => ({ date: `2026-12-${String(index + 1).padStart(2, '0')}`, submissions: 0, accepted: 0 })),
  }
}

async function mountPage(records) {
  getLearningAnalytics.mockResolvedValue(overview())
  getLearningRecommendations.mockResolvedValue([])
  getLearningAdviceHistory.mockResolvedValue(records)
  const wrapper = mount(AnalyticsOverview, {
    global: {
      stubs: {
        EChart: true,
        ElButton: ElButtonStub,
        RouterLink: { template: '<a><slot /></a>' },
      },
    },
  })
  await flushPromises()
  return wrapper
}

describe('AnalyticsOverview advice history', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    confirmSpy.mockResolvedValue('confirm')
    successSpy.mockImplementation(() => {})
    deleteLearningAdvice.mockResolvedValue(true)
  })

  it('toggles a history record open and closed while keeping its summary truncated', async () => {
    const latest = adviceRecord(2, '最新的完整学习建议', '2026-12-27T10:30:00')
    const older = adviceRecord(1, '较早的完整学习建议', '2026-12-26T09:20:00')
    const wrapper = await mountPage([latest, older])

    expect(wrapper.findAll('.advice-history-item')).toHaveLength(2)
    expect(wrapper.findAll('.advice-history-summary').map((item) => item.text())).toEqual([latest.summary, older.summary])
    expect(wrapper.find('.advice-content').exists()).toBe(false)
    expect(wrapper.findAll('.advice-history-open[aria-expanded="true"]')).toHaveLength(0)
    expect(wrapper.get('.advice-history-delete').find('.advice-delete-icon').exists()).toBe(true)
    expect(wrapper.get('.advice-history-delete').text()).toBe('')
    expect(wrapper.get('.ai-placeholder').text()).toContain('点击上方历史记录查看完整分析')

    await wrapper.findAll('.advice-history-open')[1].trigger('click')

    expect(wrapper.findAll('.advice-history-open').map((item) => item.attributes('aria-expanded'))).toEqual(['false', 'true'])
    expect(wrapper.get('.advice-content').text()).toContain(older.summary)
    expect(wrapper.get('.advice-content').text()).toContain(`${older.summary}的首要任务`)
    expect(wrapper.get('.advice-content').text()).toContain(`${older.summary}的练习安排`)
    expect(wrapper.get('.advice-content').text()).not.toContain(latest.summary)
    expect(wrapper.findAll('.advice-history-toggle small')[1].text()).toBe('收起完整分析')

    await wrapper.findAll('.advice-history-open')[1].trigger('click')

    expect(wrapper.find('.advice-content').exists()).toBe(false)
    expect(wrapper.findAll('.advice-history-open').map((item) => item.attributes('aria-expanded'))).toEqual(['false', 'false'])
    expect(wrapper.findAll('.advice-history-item.active')).toHaveLength(0)
    expect(wrapper.findAll('.advice-history-summary').map((item) => item.text())).toEqual([latest.summary, older.summary])
    expect(wrapper.get('.ai-placeholder').text()).toContain('点击上方历史记录查看完整分析')
  })

  it('deletes the selected record after confirmation and clears its expanded content', async () => {
    const latest = adviceRecord(2, '准备删除的记录', '2026-12-27T10:30:00')
    const older = adviceRecord(1, '需要保留的记录', '2026-12-26T09:20:00')
    const wrapper = await mountPage([latest, older])
    await wrapper.findAll('.advice-history-open')[0].trigger('click')

    await wrapper.findAll('.advice-history-delete')[0].trigger('click')
    await flushPromises()

    expect(confirmSpy).toHaveBeenCalledWith(expect.stringContaining('删除后无法恢复'), '删除分析记录', expect.objectContaining({ type: 'warning' }))
    expect(deleteLearningAdvice).toHaveBeenCalledWith(latest.id)
    expect(wrapper.findAll('.advice-history-item')).toHaveLength(1)
    expect(wrapper.text()).not.toContain(latest.summary)
    expect(wrapper.find('.advice-content').exists()).toBe(false)
    expect(successSpy).toHaveBeenCalledWith('分析记录已删除')
  })

  it('keeps a record when deletion is cancelled', async () => {
    const record = adviceRecord(1, '暂不删除的记录', '2026-12-26T09:20:00')
    confirmSpy.mockRejectedValueOnce('cancel')
    const wrapper = await mountPage([record])

    await wrapper.get('.advice-history-delete').trigger('click')
    await flushPromises()

    expect(deleteLearningAdvice).not.toHaveBeenCalled()
    expect(wrapper.findAll('.advice-history-item')).toHaveLength(1)
    expect(wrapper.text()).toContain(record.summary)
  })

  it('puts the first priority first and does not render removed or legacy sections', async () => {
    const record = adviceRecord(1, '先降低答案错误', '2026-12-27T10:30:00')
    record.priorities.push({ title: '再补数组练习样本', evidence: '数组目前只练了2题', action: '再做1道数组题' })
    record.strengths = ['不应展示的历史优势']
    record.practiceSuggestions = ['不应展示的重复建议']
    const wrapper = await mountPage([record])

    await wrapper.get('.advice-history-open').trigger('click')

    expect(wrapper.get('.primary-priority').text()).toContain('首要任务')
    expect(wrapper.get('.primary-priority').text()).toContain('先降低答案错误的首要任务')
    expect(wrapper.findAll('.secondary-priorities li')).toHaveLength(1)
    expect(wrapper.get('.secondary-priorities').text()).toContain('再补数组练习样本')
    expect(wrapper.text()).not.toContain('当前优势')
    expect(wrapper.text()).not.toContain('不应展示的历史优势')
    expect(wrapper.text()).not.toContain('针对性练习建议')
    expect(wrapper.text()).not.toContain('不应展示的重复建议')
  })
})
