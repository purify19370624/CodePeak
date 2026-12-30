import http from 'k6/http'
import { check } from 'k6'
import exec from 'k6/execution'
import { Counter, Trend } from 'k6/metrics'

const BASE_URL = (__ENV.API_BASE_URL || 'http://127.0.0.1:8080').replace(/\/+$/, '')
const VUS = positiveInteger(__ENV.VUS, 1000)
const DURATION = __ENV.DURATION || '30s'
const RAMP_UP = __ENV.RAMP_UP || '10s'
const RAMP_DOWN = __ENV.RAMP_DOWN || '5s'
const SCENARIO = __ENV.SCENARIO || 'health'
const API_TOKEN = __ENV.API_TOKEN || ''
const REQUEST_TIMEOUT = __ENV.REQUEST_TIMEOUT || '10s'
const MAX_ERROR_RATE = Number.parseFloat(__ENV.MAX_ERROR_RATE || '0.2')
const STEADY_START_DELAY_MS = durationMs(RAMP_UP)
const STEADY_DURATION_MS = durationMs(DURATION)

const steadyRequests = new Counter('steady_requests_total')
const steadySuccessfulRequests = new Counter('steady_successful_requests_total')
const steadySuccessDuration = new Trend('steady_success_duration', true)

const ROUTES = {
  health: ['/api/health/live'],
  tags: ['/api/problem/tags'],
  list: ['/api/problem/list?pageNum=1&pageSize=20'],
  // 模拟一次题库浏览中常见的列表与标签读取，不包含写请求。
  read: [
    '/api/problem/list?pageNum=1&pageSize=20',
    '/api/problem/list?pageNum=1&pageSize=20',
    '/api/problem/tags',
  ],
}

if (!Object.hasOwn(ROUTES, SCENARIO)) {
  throw new Error(`不支持的 SCENARIO: ${SCENARIO}，可选值：${Object.keys(ROUTES).join(', ')}`)
}
if (SCENARIO !== 'health' && !API_TOKEN) {
  throw new Error(`${SCENARIO} 场景需要设置 API_TOKEN，脚本不会把令牌写入结果文件`)
}

export const options = {
  scenarios: {
    fixed_concurrency: {
      // 分批建立连接，避免压低服务端 accept 队列后在首个瞬间制造大量假失败。
      executor: 'ramping-vus',
      startVUs: 0,
      stages: [
        { duration: RAMP_UP, target: VUS },
        { duration: DURATION, target: VUS },
        { duration: RAMP_DOWN, target: 0 },
      ],
      gracefulRampDown: '5s',
      gracefulStop: '10s',
    },
  },
  thresholds: {
    // 失联或大面积错误时快速熔断，避免继续制造没有统计意义的请求。
    http_req_failed: [{
      threshold: `rate<${MAX_ERROR_RATE}`,
      abortOnFail: true,
      delayAbortEval: '5s',
    }],
  },
  discardResponseBodies: true,
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  userAgent: 'CodeLeap-loadtest/1.0',
}

function positiveInteger(value, fallback) {
  const parsed = Number.parseInt(value || '', 10)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback
}

function durationMs(value) {
  const match = /^(\d+(?:\.\d+)?)(ms|s|m|h)$/.exec(String(value).trim())
  if (!match) throw new Error(`无法解析时间参数：${value}，请使用如 500ms、10s、2m 的格式`)
  const multipliers = { ms: 1, s: 1000, m: 60_000, h: 3_600_000 }
  return Number.parseFloat(match[1]) * multipliers[match[2]]
}

function headers() {
  return API_TOKEN ? { Authorization: `Bearer ${API_TOKEN}` } : {}
}

function routeForCurrentIteration() {
  const routes = ROUTES[SCENARIO]
  if (__ENV.TARGET_PATH) return __ENV.TARGET_PATH
  // VU 与 iteration 均由 k6 提供，轮询可让 read 场景按 2:1 混合列表和标签请求。
  return routes[(__VU + __ITER) % routes.length]
}

export function setup() {
  const path = __ENV.TARGET_PATH || ROUTES[SCENARIO][0]
  const response = http.get(`${BASE_URL}${path}`, {
    headers: headers(),
    timeout: REQUEST_TIMEOUT,
    tags: { phase: 'preflight' },
  })
  if (response.status !== 200) {
    exec.test.abort(`压测前检查失败：GET ${path} 返回 HTTP ${response.status}。请检查地址、令牌和服务状态。`)
  }
  const rampStartsAt = Date.now()
  return {
    steadyStartsAt: rampStartsAt + STEADY_START_DELAY_MS,
    steadyEndsAt: rampStartsAt + STEADY_START_DELAY_MS + STEADY_DURATION_MS,
  }
}

export default function (data) {
  const path = routeForCurrentIteration()
  const response = http.get(`${BASE_URL}${path}`, {
    headers: headers(),
    timeout: REQUEST_TIMEOUT,
    tags: { scenario: SCENARIO },
  })
  check(response, {
    'HTTP 200': (result) => result.status === 200,
  })
  const now = Date.now()
  if (now >= data.steadyStartsAt && now < data.steadyEndsAt) {
    steadyRequests.add(1)
    if (response.status === 200) {
      steadySuccessfulRequests.add(1)
      steadySuccessDuration.add(response.timings.duration)
    }
  }
  // 不 sleep：每个虚拟用户收到响应后立即发送下一次请求，测量固定并发下的最大吞吐。
}
