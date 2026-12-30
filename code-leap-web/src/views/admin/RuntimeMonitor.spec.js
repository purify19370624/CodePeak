import { flushPromises, mount } from '@vue/test-utils'
import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('../../api/monitor', () => ({
  getRuntimeMonitor: vi.fn(),
}))

vi.mock('../../components/EChart.vue', () => ({
  default: { name: 'EChart', props: ['option', 'height'], template: '<div class="chart-stub" />' },
}))

import { getRuntimeMonitor } from '../../api/monitor'
import RuntimeMonitor from './RuntimeMonitor.vue'

function snapshot(overrides = {}) {
  return {
    checkedAt: '2026-12-30T05:02:03Z',
    status: 'HEALTHY',
    uptimeSeconds: 93784,
    components: [
      { key: 'backend', name: '后端服务', status: 'UP', latencyMs: 0, detail: 'API 进程可正常响应' },
      { key: 'database', name: 'MySQL', status: 'UP', latencyMs: 4, detail: '连接有效' },
      { key: 'redis', name: 'Redis', status: 'UP', latencyMs: 2, detail: 'PING 正常' },
      { key: 'judge', name: 'go-judge', status: 'UP', latencyMs: 31, detail: '版本检查通过，鉴权已配置' },
    ],
    runtime: {
      processCpuUsagePercent: 12.4,
      systemCpuUsagePercent: 18.2,
      heapUsedBytes: 268435456,
      heapCommittedBytes: 536870912,
      heapMaxBytes: 1073741824,
      heapUsagePercent: 25,
      liveThreads: 42,
      daemonThreads: 14,
      peakThreads: 58,
      availableProcessors: 4,
    },
    databasePool: {
      available: true, activeConnections: 3, idleConnections: 7, totalConnections: 10,
      maxConnections: 20, waitingThreads: 0, usagePercent: 15,
    },
    judge: {
      capacityTotal: 4, capacityAvailable: 2, activeTasks: 2, pendingTasks: 5, oldestPendingSeconds: 12.5,
      admissionAllowed: 108, admissionRejected: 3,
      completedByStatus: { AC: 72, WA: 20, TLE: 8, MLE: 1, OLE: 0, RE: 2, CE: 4, SE: 1 },
    },
    http: { requests: 1832, serverErrors: 2, averageLatencyMs: 43.6 },
    ...overrides,
  }
}

describe('RuntimeMonitor', () => {
  beforeEach(() => {
    vi.clearAllMocks()
  })

  it('renders service health, runtime capacity and judge workload from one snapshot', async () => {
    getRuntimeMonitor.mockResolvedValue(snapshot())
    const wrapper = mount(RuntimeMonitor)
    await flushPromises()

    expect(wrapper.get('.monitor-hero').classes()).toContain('is-healthy')
    expect(wrapper.get('.hero-state h2').text()).toBe('系统运行正常')
    expect(wrapper.findAll('.component-card')).toHaveLength(4)
    expect(wrapper.get('.resource-grid').text()).toContain('12.4%')
    expect(wrapper.get('.resource-grid').text()).toContain('256 MB')
    expect(wrapper.get('.judge-stats').text()).toContain('12.5 秒')
    expect(wrapper.get('.result-distribution').text()).toContain('108 次')
    expect(wrapper.get('.traffic-stats').text()).toContain('1,832')
    expect(wrapper.find('.chart-stub').exists()).toBe(true)
    wrapper.unmount()
  })

  it('shows an actionable empty state when the first request fails', async () => {
    getRuntimeMonitor.mockRejectedValue(new Error('网络不可用'))
    const wrapper = mount(RuntimeMonitor)
    await flushPromises()

    expect(wrapper.get('.monitor-alert').text()).toContain('网络不可用')
    expect(wrapper.get('.empty-monitor').text()).toContain('暂时无法获取运行数据')
    expect(wrapper.findAll('.component-card')).toHaveLength(0)
    wrapper.unmount()
  })
})
