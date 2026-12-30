import http from 'k6/http'
import exec from 'k6/execution'
import { Counter, Trend } from 'k6/metrics'
import { SharedArray } from 'k6/data'
import { sleep } from 'k6'

const BASE_URL = (__ENV.API_BASE_URL || '').replace(/\/+$/, '')
const TOKENS_FILE = __ENV.TOKENS_FILE || ''
const CODE_FILE = __ENV.SUBMIT_CODE_FILE || ''
const PROBLEM_ID = Number(__ENV.PROBLEM_ID)
const LANGUAGE = (__ENV.LANGUAGE || '').toLowerCase()
const VUS = positiveInteger(__ENV.VUS, 1000)
const WAIT_FOR_COMPLETION = __ENV.WAIT_FOR_COMPLETION === 'true'
const MAX_WAIT_MS = durationMs(__ENV.MAX_WAIT || '10m')
const ARRIVAL_WINDOW_MS = durationMs(__ENV.ARRIVAL_WINDOW || '10s')
const ALLOW_NON_LOCAL = __ENV.ALLOW_NON_LOCAL === 'true'

const accepted = new Counter('submit_accepted_total')
const queueFull = new Counter('submit_queue_full_total')
const rejected = new Counter('submit_rejected_total')
const serverErrors = new Counter('submit_server_error_total')
const acceptedDuration = new Trend('submit_accepted_duration', true)
const completed = new Counter('judge_completed_total')
const completionTimeouts = new Counter('judge_completion_timeouts_total')
const endToEndDuration = new Trend('judge_end_to_end_duration', true)

if (!BASE_URL || !TOKENS_FILE || !CODE_FILE) {
  throw new Error('必须设置 API_BASE_URL、TOKENS_FILE 和 SUBMIT_CODE_FILE')
}
const targetHostname = hostnameOf(BASE_URL)
if (!ALLOW_NON_LOCAL && !['127.0.0.1', 'localhost', '::1'].includes(targetHostname)) {
  throw new Error('真实提交脚本默认只允许本机隔离环境；压测远程隔离环境时须显式设置 ALLOW_NON_LOCAL=true')
}
if (!Number.isSafeInteger(PROBLEM_ID) || PROBLEM_ID <= 0) throw new Error('PROBLEM_ID 必须是正整数')
if (!['cpp', 'java', 'python', 'rust', 'javascript'].includes(LANGUAGE)) {
  throw new Error('LANGUAGE 必须是 cpp、java、python、rust、javascript 之一')
}

const tokens = new SharedArray('submit user tokens', () => {
  const parsed = JSON.parse(open(TOKENS_FILE))
  if (!Array.isArray(parsed) || parsed.some((token) => typeof token !== 'string' || !token.trim())) {
    throw new Error('TOKENS_FILE 必须是仅包含非空令牌字符串的 JSON 数组')
  }
  return parsed
})
if (tokens.length < VUS) {
  throw new Error(`需要至少 ${VUS} 个不同用户令牌，当前只有 ${tokens.length} 个；不要用同一用户重复充当不同用户`)
}

const code = open(CODE_FILE)
if (!code.trim()) throw new Error('SUBMIT_CODE_FILE 不能为空')
if (code.length > 65536) throw new Error('SUBMIT_CODE_FILE 超过接口允许的 65536 个字符')

export const options = {
  scenarios: {
    users_submit_once: {
      // 每个 VU 对应一个不同用户，只提交一次。它模拟 1000 人各提交一次的突发流量。
      executor: 'per-vu-iterations',
      vus: VUS,
      iterations: 1,
      maxDuration: `${Math.ceil(((WAIT_FOR_COMPLETION ? MAX_WAIT_MS : 0) + ARRIVAL_WINDOW_MS + 30_000) / 1000)}s`,
      gracefulStop: '30s',
    },
  },
  discardResponseBodies: false,
  summaryTrendStats: ['avg', 'min', 'med', 'p(90)', 'p(95)', 'p(99)', 'max'],
  userAgent: 'CodeLeap-judge-loadtest/1.0',
}

function positiveInteger(value, fallback) {
  const parsed = Number.parseInt(value || '', 10)
  return Number.isFinite(parsed) && parsed > 0 ? parsed : fallback
}

function hostnameOf(url) {
  const authority = url.replace(/^[a-z][a-z\d+.-]*:\/\//i, '').split('/')[0]
  if (authority.startsWith('[')) return authority.slice(1, authority.indexOf(']'))
  return authority.split(':')[0].toLowerCase()
}

function durationMs(value) {
  const match = /^(\d+(?:\.\d+)?)(ms|s|m|h)$/.exec(String(value).trim())
  if (!match) throw new Error(`无法解析时间参数：${value}`)
  const multipliers = { ms: 1, s: 1000, m: 60_000, h: 3_600_000 }
  return Number.parseFloat(match[1]) * multipliers[match[2]]
}

function authorization(token) {
  return { Authorization: `Bearer ${token}`, 'Content-Type': 'application/json' }
}

export function setup() {
  // 只做只读身份检查，不额外创建一次提交，避免预检污染计数。
  const response = http.get(`${BASE_URL}/api/user/me`, {
    headers: { Authorization: `Bearer ${tokens[0]}` },
    timeout: '10s',
    tags: { phase: 'preflight' },
  })
  if (response.status !== 200) {
    exec.test.abort(`令牌预检失败：GET /api/user/me 返回 HTTP ${response.status}`)
  }
}

export default function () {
  const token = tokens[__VU - 1]
  const arrivalOffsetMs = VUS <= 1 ? 0 : ((__VU - 1) / (VUS - 1)) * ARRIVAL_WINDOW_MS
  if (arrivalOffsetMs > 0) sleep(arrivalOffsetMs / 1000)
  const submittedAt = Date.now()
  const response = http.post(`${BASE_URL}/api/judge/submit`, JSON.stringify({
    problemId: PROBLEM_ID,
    language: LANGUAGE,
    code,
  }), {
    headers: authorization(token),
    timeout: '15s',
    tags: { phase: 'submit' },
  })

  const body = safeJson(response)
  if (response.status !== 200 || body?.code !== 0 || !Number.isSafeInteger(body?.data)) {
    if (response.status === 429 && String(body?.message || '').includes('队列已满')) queueFull.add(1)
    else if (response.status === 0 || response.status >= 500) serverErrors.add(1)
    else rejected.add(1)
    return
  }

  accepted.add(1)
  acceptedDuration.add(response.timings.duration)
  if (!WAIT_FOR_COMPLETION) return

  const submissionId = body.data
  const deadline = submittedAt + MAX_WAIT_MS
  while (Date.now() < deadline) {
    // 长轮询最长 25 秒；服务端超时返回 data=null，继续等待直到终态或脚本截止时间。
    const remainingSeconds = Math.max(1, Math.ceil((deadline - Date.now()) / 1000))
    const waitSeconds = Math.min(25, remainingSeconds)
    const result = http.get(`${BASE_URL}/api/judge/${submissionId}/wait?timeoutSeconds=${waitSeconds}`, {
      headers: { Authorization: `Bearer ${token}` },
      timeout: '30s',
      tags: { phase: 'wait' },
    })
    if (result.status === 401 || result.status === 403) {
      rejected.add(1)
      return
    }
    const payload = result.status === 200 ? safeJson(result) : null
    const judge = payload?.code === 0 ? payload.data : null
    if (judge && TERMINAL_STATUSES.has(judge.status)) {
      completed.add(1)
      endToEndDuration.add(Date.now() - submittedAt)
      return
    }
    if (!judge) sleep(0.2)
  }
  completionTimeouts.add(1)
}

const TERMINAL_STATUSES = new Set(['AC', 'WA', 'TLE', 'MLE', 'OLE', 'RE', 'CE', 'SE'])

function safeJson(response) {
  try {
    return response.json()
  } catch {
    return null
  }
}
