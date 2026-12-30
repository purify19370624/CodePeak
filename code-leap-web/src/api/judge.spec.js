import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('./http', () => ({ default: { get: vi.fn(), post: vi.fn() } }))

import http from './http'
import { getJudgeDiagnosis, triggerJudgeDiagnosis } from './judge'

describe('judge diagnosis API', () => {
  beforeEach(() => vi.clearAllMocks())

  it('keeps status reads free of model-triggering side effects', () => {
    getJudgeDiagnosis(7)
    expect(http.get).toHaveBeenCalledWith('/api/diagnoses/7', { silent: true })
    expect(http.post).not.toHaveBeenCalled()
  })

  it('uses a separate POST command to create a diagnosis', () => {
    triggerJudgeDiagnosis(7)
    expect(http.post).toHaveBeenCalledWith('/api/diagnoses/7', null, { silent: true })
  })
})
