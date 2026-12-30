import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../api/recommendation', () => ({
  getPersonalizedRecommendations: vi.fn(),
}))

import { getPersonalizedRecommendations } from '../../api/recommendation'
import RecommendationList from './RecommendationList.vue'

const RouterLinkStub = {
  props: ['to'],
  template: '<a class="router-link"><slot /></a>',
}

function result(overrides = {}) {
  return {
    generatedAt: '2026-12-27T17:20:00',
    scoringMode: 'KNOWLEDGE_AND_DIFFICULTY',
    scoringModeLabel: '知识点 + 难度',
    configuredWeights: { knowledgePoint: 0.5, difficulty: 0.3, errorType: 0.2 },
    effectiveWeights: { knowledgePoint: 0.625, difficulty: 0.375, errorType: 0 },
    difficultyProfile: {
      targetDifficulty: 2,
      targetDifficultyLabel: '中等',
      recentSubmissionCount: 6,
      recentWeightedPassRate: 83.3,
      summary: '近期掌握较好，当前建议练习中等难度。',
    },
    focusPoints: [{
      tagId: 7,
      tagName: '二分查找',
      passRate: 50,
      practicedProblems: 4,
      passedProblems: 2,
      recentAiDiagnoses: 2,
      dominantErrorType: 'BOUNDARY_ERROR',
      dominantErrorTypeLabel: '边界错误',
      priorityScore: 60,
    }],
    recommendations: [{
      problemId: 101,
      problemNo: 34,
      title: '在排序数组中查找元素的第一个位置',
      difficulty: 2,
      difficultyLabel: '中等',
      knowledgePoints: ['二分查找', '数组'],
      matchedKnowledgePoints: ['二分查找'],
      recommendationScore: 73.1,
      knowledgeMatchScore: 60,
      difficultyMatchScore: 95,
      errorTypeMatchScore: null,
      reason: '你在「二分查找」的通过率为 50.0%（2/4），近期有 2 次 AI 归因指向该知识点，主要问题为边界错误。',
    }],
    message: '已按当前薄弱知识点与近期做题表现完成本轮推荐。',
    ...overrides,
  }
}

async function mountPage(payload) {
  getPersonalizedRecommendations.mockResolvedValue({
    status: 'READY',
    recommendation: payload,
    checkedAt: '2026-12-27T17:21:00',
  })
  const wrapper = mount(RecommendationList, {
    global: {
      stubs: {
        ElButton: { template: '<button type="button"><slot /></button>' },
        ElAlert: { props: ['title'], template: '<div class="alert-stub">{{ title }}<slot /></div>' },
        RouterLink: RouterLinkStub,
      },
    },
  })
  await flushPromises()
  return wrapper
}

describe('personalized recommendation page', () => {
  beforeEach(() => vi.clearAllMocks())

  it('shows the backend ranking, explanation, focus facts and effective weights', async () => {
    const wrapper = await mountPage(result())

    expect(getPersonalizedRecommendations).toHaveBeenCalledOnce()
    expect(wrapper.find('.page-head').exists()).toBe(false)
    expect(wrapper.get('.difficulty-panel .target-row strong').text()).toBe('中等')
    expect(wrapper.get('.focus-row').text()).toContain('二分查找')
    expect(wrapper.get('.focus-row').text()).toContain('AI 归因 · 边界错误 ×2')
    expect(wrapper.get('.focus-row').text()).toContain('通过 2/4')
    expect(wrapper.findAll('.weight-item').map((item) => item.text())).toEqual([
      '知识点62.5%',
      '难度37.5%',
    ])
    expect(wrapper.get('.formula-strip').text()).toContain('错误类型维度不参与得分')
    expect(wrapper.get('.results-head').text()).toContain('简单 → 中等 → 困难循序安排')

    const card = wrapper.get('.recommendation-card')
    expect(card.text()).toContain('#34')
    expect(card.text()).toContain('在排序数组中查找元素的第一个位置')
    expect(card.text()).toContain('中等')
    expect(card.text()).toContain('二分查找')
    expect(card.text()).toContain('数组')
    expect(card.text()).toContain('边界错误')
    expect(card.get('.score-dial strong').text()).toBe('73.1')
    expect(card.get('.card-footer').text()).toContain('第 1 步 · 中等巩固')
    expect(card.findAll('.knowledge-tags .is-matched').map((tag) => tag.text())).toEqual(['二分查找'])
    expect(card.find('.practice-link').exists()).toBe(true)
  })

  it('explains cold-start recommendations without pretending there is a weak point yet', async () => {
    const wrapper = await mountPage(result({
      scoringMode: 'DIFFICULTY_ONLY',
      effectiveWeights: { knowledgePoint: 0, difficulty: 1, errorType: 0 },
      focusPoints: [],
      recommendations: [{
        problemId: 8,
        problemNo: 1,
        title: '入门模拟题',
        difficulty: 1,
        difficultyLabel: '简单',
        knowledgePoints: ['模拟'],
        matchedKnowledgePoints: [],
        recommendationScore: 95,
        knowledgeMatchScore: 0,
        difficultyMatchScore: 95,
        errorTypeMatchScore: null,
        reason: '你还没有可用的知识点学情，先从简单难度开始。',
      }],
      message: '还没有学情记录，先从简单题开始。',
    }))

    expect(wrapper.find('.focus-row').exists()).toBe(false)
    expect(wrapper.get('.focus-empty').text()).toContain('从第一道题开始建立学情')
    expect(wrapper.findAll('.weight-item')).toHaveLength(1)
    expect(wrapper.get('.weight-item').text()).toContain('难度100%')
    expect(wrapper.get('.recommendation-card').text()).toContain('你还没有可用的知识点学情')
  })

  it('shows a pending state while the scheduled batch has not produced the first snapshot', async () => {
    getPersonalizedRecommendations.mockResolvedValue({
      status: 'PENDING',
      recommendation: null,
      checkedAt: '2026-12-27T17:21:00',
    })
    const wrapper = mount(RecommendationList, {
      global: {
        stubs: {
          ElButton: { template: '<button type="button"><slot /></button>' },
          ElAlert: { template: '<div><slot /></div>' },
          RouterLink: RouterLinkStub,
        },
      },
    })
    await flushPromises()

    expect(wrapper.find('.page-head').exists()).toBe(false)
    expect(wrapper.get('.pending-state').text()).toContain('推荐正在排队生成')
    expect(wrapper.get('.pending-state').text()).not.toContain('后台每 10 分钟批量更新一次推荐')
    expect(wrapper.get('.pending-state').text()).not.toContain('每 30 秒只读检查一次结果')
    expect(wrapper.find('.recommendation-card').exists()).toBe(false)
    wrapper.unmount()
  })
})
