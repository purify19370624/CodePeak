import { describe, expect, it } from 'vitest'
import { submissionDetailRoute } from './judge'

describe('submissionDetailRoute', () => {
  it('opens the selected submission in the problem history pane', () => {
    expect(submissionDetailRoute(12, 65)).toEqual({
      name: 'problem-detail',
      params: { id: 12 },
      query: { tab: 'history', submissionId: '65' },
    })
  })
})
