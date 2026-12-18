import { expect, test } from '@playwright/test'

const ok = (data) => JSON.stringify({ code: 0, message: 'ok', data })

async function mockLoggedInUser(page) {
  await page.addInitScript(() => localStorage.setItem('token', 'test-access-token'))
  await page.route('**/api/user/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ id: 1, username: 'e2e', nickname: '测试用户', roles: ['USER'] }),
  }))
  await page.route('**/api/learning/problems/*', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      problemId: 1,
      masteryStatus: 'NOT_STARTED',
      totalAttempts: 0,
      completedAttempts: 0,
      failedAttempts: 0,
      accepted: false,
      latestSubmissionId: null,
      latestStatus: null,
      diagnosis: null,
      hintCount: 0,
      availableHintCount: 0,
      referenceUnlocked: false,
      nextAction: '先完成一次提交，平台会给出可解释的诊断',
      nextReviewAt: null,
      nextProblem: null,
      viewedHintLevels: [],
    }),
  }))
}

test('shows submission history without exposing source code', async ({ page }) => {
  await mockLoggedInUser(page)
  await page.route('**/api/judge/history**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      records: [{
        id: 18,
        problemId: 1,
        problemTitle: 'A + B',
        language: 'cpp',
        status: 'AC',
        timeUsedMs: 3,
        memoryUsedKb: 512,
        createTime: '2026-12-15T10:00:00',
      }],
      total: 1,
      current: 1,
      size: 20,
    }),
  }))

  await page.goto('/submissions')
  await expect(page.getByRole('heading', { name: '我的提交' })).toBeVisible()
  await expect(page.getByText('A + B')).toBeVisible()
  await expect(page.getByText('答案正确')).toBeVisible()
})

test('loads the code editor on a programming problem', async ({ page }) => {
  await mockLoggedInUser(page)
  await page.route('**/api/problem/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      id: 1,
      title: 'A + B',
      difficulty: 1,
      type: 'PROGRAMMING',
      description: '输出两数之和',
      inputDesc: '两个整数',
      outputDesc: '一个整数',
      sampleInput: '1 2',
      sampleOutput: '3',
      timeLimitMs: 1000,
      memoryLimitMb: 256,
      tags: [],
      templates: [{ language: 'cpp', code: 'int main() { return 0; }' }],
    }),
  }))
  await page.route('**/api/answer/1/access', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ unlocked: false, submissionCount: 0 }),
  }))
  await page.route('**/api/problem/1/test-cases', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([
      { id: 1, input: '1 2', output: '3' },
      { id: 2, input: '10 20', output: '30' },
    ]),
  }))

  await page.goto('/problems/1')
  await expect(page.getByRole('heading', { name: 'A + B' })).toBeVisible()
  await expect(page.getByText('先把提示用起来', { exact: true })).toBeVisible()
  await expect(page.getByText('共 2 个，点击展开查看输入与期望输出')).toBeVisible()
  await page.getByText('测试点 #2').click()
  await expect(page.locator('.testcase-content')).toContainText('10 20')
  await expect(page.locator('.cm-editor')).toBeVisible()
  await expect(page.locator('.cm-content')).toContainText('int main()')
})

test('shows inline judge diagnosis and progressive hint without leaving the problem page', async ({ page }) => {
  await mockLoggedInUser(page)
  let accessRequests = 0
  let judgeRequests = 0
  await page.route('**/api/problem/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      id: 1,
      title: 'A + B',
      difficulty: 1,
      type: 'PROGRAMMING',
      description: '输出两数之和',
      inputDesc: '两个整数',
      outputDesc: '一个整数',
      sampleInput: '1 2',
      sampleOutput: '3',
      timeLimitMs: 1000,
      memoryLimitMb: 256,
      tags: [],
      templates: [{ language: 'cpp', code: 'int main() { return 0; }' }],
    }),
  }))
  await page.route('**/api/answer/1/access', (route) => {
    accessRequests += 1
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({ unlocked: false, submissionCount: 1, completedAttempts: 1, failedAttempts: 1, availableHintCount: 1 }),
    })
  })
  await page.route('**/api/problem/1/test-cases', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([{ id: 1, input: '1 2', output: '3' }]),
  }))
  await page.route('**/api/answer/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      problemId: 1,
      content: '解题思路：直接使用加法返回结果。\n时间复杂度：O(1)\n空间复杂度：O(1)',
      solutions: {
        cpp: 'class Solution {\npublic:\n    long long add(long long a, long long b) {\n        return a + b;\n    }\n};',
        java: 'class Solution { public long add(long a, long b) { return a + b; } }',
        python: 'class Solution:\n    def add(self, a: int, b: int) -> int:\n        return a + b',
        rust: 'impl Solution { pub fn add(a: i64, b: i64) -> i64 { a + b } }',
        javascript: 'var add = function(a, b) { return a + b; };',
      },
      updateTime: null,
    }),
  }))
  await page.route('**/api/learning/problems/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      problemId: 1,
      masteryStatus: judgeRequests > 1 ? 'LEARNING' : 'NOT_STARTED',
      totalAttempts: 1,
      completedAttempts: judgeRequests > 1 ? 1 : 0,
      failedAttempts: judgeRequests > 1 ? 1 : 0,
      accepted: false,
      latestSubmissionId: 41,
      latestStatus: judgeRequests > 1 ? 'WA' : 'JUDGING',
      diagnosis: judgeRequests > 1 ? {
        category: 'WRONG_ANSWER',
        title: '答案不一致',
        summary: '第 1 个测试点输出与期望结果不一致。',
        suggestion: '先用最小样例手算结果，再检查循环范围和多余输出。',
        nextAction: 'CHECK_LOGIC',
        failedCaseNo: 1,
        confidence: 'HIGH',
      } : null,
      hintCount: 1,
      availableHintCount: judgeRequests > 1 ? 1 : 0,
      referenceUnlocked: false,
      nextAction: judgeRequests > 1 ? '阅读本次诊断和提示，修改代码后重新提交' : '先完成一次提交，平台会给出可解释的诊断',
      nextReviewAt: null,
      nextProblem: null,
      viewedHintLevels: [],
    }),
  }))
  await page.route('**/api/learning/problems/1/hints/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ level: 1, content: '先核对样例输出是否有多余换行。' }),
  }))
  await page.route('**/api/judge/submit', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok(41),
  }))
  await page.route('**/api/judge/41', (route) => {
    judgeRequests += 1
    const finished = judgeRequests > 1
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({
        id: 41,
        problemId: 1,
        language: 'cpp',
        code: 'int main() { return 0; }',
        status: finished ? 'WA' : 'JUDGING',
        timeUsedMs: finished ? 3 : 0,
        memoryUsedKb: finished ? 512 : 0,
        errorMessage: null,
        createTime: '2026-12-16T10:00:00',
        finishedAt: finished ? '2026-12-16T10:00:01' : null,
        cases: finished
          ? [{ caseNo: 1, status: 'WA', timeUsedMs: 3, memoryUsedKb: 512, message: '输出不一致' }]
          : [],
      }),
    })
  })

  await page.goto('/problems/1')
  await page.getByRole('button', { name: '提交', exact: true }).click()

  await expect(page).toHaveURL(/\/problems\/1$/)
  await expect(page.getByRole('heading', { name: '本次提交结果 #41' })).toBeVisible()
  await expect(page.getByText('判题已完成，可以修改代码后直接再次提交。')).toBeVisible()
  await expect(page.getByText('答案错误').first()).toBeVisible()
  await expect(page.getByText('输出不一致')).toBeVisible()
  await expect(page.getByText('第 1 个测试点输出与期望结果不一致。')).toBeVisible()
  await expect(page.getByRole('button', { name: '查看参考答案' })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '提交', exact: true })).toBeEnabled()
  await page.getByRole('button', { name: '查看提示' }).click()
  await expect(page.getByText('先核对样例输出是否有多余换行。')).toBeVisible()
  await expect(page.getByRole('button', { name: '修改代码并重试' })).toBeVisible()
})

test('refreshes an expired access token and retries the request', async ({ page }) => {
  await page.addInitScript(() => localStorage.setItem('token', 'expired-token'))
  await page.route('**/api/user/refresh', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ token: 'fresh-token', user: { id: 1, username: 'e2e', roles: ['USER'] } }),
  }))
  await page.route('**/api/user/me', (route) => {
    if (route.request().headers().authorization !== 'Bearer fresh-token') {
      return route.fulfill({ status: 401, contentType: 'application/json', body: '{"code":401,"message":"expired"}' })
    }
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({ id: 1, username: 'e2e', roles: ['USER'] }),
    })
  })
  await page.route('**/api/judge/history**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ records: [], total: 0, current: 1, size: 20 }),
  }))

  await page.goto('/submissions')
  await expect(page.getByRole('heading', { name: '我的提交' })).toBeVisible()
  expect(await page.evaluate(() => localStorage.getItem('token'))).toBe('fresh-token')
})

test('renders immediately from cached user while background validation is pending', async ({ page }) => {
  let releaseUserValidation
  const userValidation = new Promise((resolve) => { releaseUserValidation = resolve })
  await page.addInitScript(() => {
    localStorage.setItem('token', 'cached-token')
    localStorage.setItem('codeleap_user', JSON.stringify({ id: 1, username: 'e2e', roles: ['USER'] }))
  })
  await page.route('**/api/user/me', async (route) => {
    await userValidation
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({ id: 1, username: 'e2e', roles: ['USER'] }),
    })
  })
  await page.route('**/api/judge/history**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ records: [], total: 0, current: 1, size: 20 }),
  }))

  await page.goto('/submissions', { waitUntil: 'domcontentloaded' })
  await expect(page.getByRole('heading', { name: '我的提交' })).toBeVisible()
  releaseUserValidation()
})

test('keeps the viewport position when changing pages', async ({ page }) => {
  await mockLoggedInUser(page)
  await page.setViewportSize({ width: 1280, height: 720 })

  await page.route('**/api/problem/tags', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))
  await page.route('**/api/problem/list**', (route) => {
    const pageNum = Number(new URL(route.request().url()).searchParams.get('pageNum') || 1)
    const records = Array.from({ length: 10 }, (_, index) => ({
      id: (pageNum - 1) * 10 + index + 1,
      title: `第 ${pageNum} 页题目 ${index + 1}`,
      difficulty: 1,
      type: 'PROGRAMMING',
      tags: [],
    }))
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({ records, total: 45, current: pageNum, size: 10 }),
    })
  })

  await page.goto('/')
  const problemPager = page.locator('.catalog-footer .el-pager li.number').filter({ hasText: '2' })
  await problemPager.scrollIntoViewIfNeeded()
  const problemScrollTop = await page.evaluate(() => window.scrollY)
  const problemPageLoaded = page.waitForResponse((response) => {
    const url = new URL(response.url())
    return url.pathname === '/api/problem/list' && url.searchParams.get('pageNum') === '2'
  })
  await problemPager.click()
  await problemPageLoaded
  await expect(page.getByRole('link', { name: '第 2 页题目 1', exact: true })).toBeVisible()
  await expect(page.locator('.problem-table .el-loading-mask')).toBeHidden()
  expect(Math.abs(await page.evaluate(() => window.scrollY) - problemScrollTop)).toBeLessThanOrEqual(1)

  await page.route('**/api/judge/history**', (route) => {
    const pageNum = Number(new URL(route.request().url()).searchParams.get('pageNum') || 1)
    const records = Array.from({ length: 20 }, (_, index) => ({
      id: (pageNum - 1) * 20 + index + 1,
      problemId: index + 1,
      problemTitle: `第 ${pageNum} 页提交 ${index + 1}`,
      language: 'cpp',
      status: 'AC',
      timeUsedMs: 3,
      memoryUsedKb: 512,
      createTime: '2026-12-16T10:00:00',
    }))
    return route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({ records, total: 45, current: pageNum, size: 20 }),
    })
  })

  await page.goto('/submissions')
  const historyPager = page.locator('.pager .el-pager li.number').filter({ hasText: '2' })
  await historyPager.scrollIntoViewIfNeeded()
  const historyScrollTop = await page.evaluate(() => window.scrollY)
  const historyPageLoaded = page.waitForResponse((response) => {
    const url = new URL(response.url())
    return url.pathname === '/api/judge/history' && url.searchParams.get('pageNum') === '2'
  })
  await historyPager.click()
  await historyPageLoaded
  await expect(page.getByRole('link', { name: '第 2 页提交 1', exact: true })).toBeVisible()
  await expect(page.locator('.history-table .el-loading-mask')).toBeHidden()
  expect(Math.abs(await page.evaluate(() => window.scrollY) - historyScrollTop)).toBeLessThanOrEqual(1)
})

test('opens administrators in a separate management workspace', async ({ page }) => {
  const admin = { id: 1, username: 'admin', nickname: '管理员', roles: ['ADMIN'] }
  await page.route('**/api/user/login', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ token: 'admin-token', user: admin }),
  }))
  await page.route('**/api/user/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok(admin),
  }))
  await page.route('**/api/admin/problems**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ records: [], total: 100, current: 1, size: 1 }),
  }))
  await page.route('**/api/admin/users**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ records: [], total: 7, current: 1, size: 1 }),
  }))
  await page.route('**/api/problem/tags', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([{ id: 1, name: '数组' }, { id: 2, name: '数学' }, { id: 3, name: '字符串' }]),
  }))
  await page.route('**/api/problem/list**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ records: [], total: 0, current: 1, size: 10 }),
  }))

  await page.goto('/')
  await page.getByPlaceholder('输入用户名').fill('admin')
  await page.getByPlaceholder('输入登录密码').fill('admin-password')
  await page.getByRole('button', { name: '登录', exact: true }).click()

  await expect(page).toHaveURL(/\/admin$/)
  await expect(page.getByRole('heading', { name: '管理后台' })).toBeVisible()
  await expect(page.locator('.admin-metrics')).toContainText('100')
  await expect(page.getByRole('link', { name: '题目管理', exact: true })).toBeVisible()
  await expect(page.getByRole('link', { name: '题库', exact: true })).toHaveCount(0)

  await page.getByRole('link', { name: '用户端', exact: true }).click()
  await expect(page).toHaveURL(/\/$/)
  await expect(page.getByRole('link', { name: '题库', exact: true })).toBeVisible()
  await expect(page.getByRole('link', { name: '管理后台', exact: true })).toBeVisible()
})

test('supports email verification for registration, code login and password reset', async ({ page }) => {
  const codePurposes = []
  await page.route('**/api/user/email/code', async (route) => {
    codePurposes.push(route.request().postDataJSON().purpose)
    await route.fulfill({ status: 200, contentType: 'application/json', body: ok(null) })
  })
  await page.route('**/api/user/register', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ id: 9, username: 'mailuser', nickname: 'mailuser', email: 'mailuser@example.com', roles: ['USER'] }),
  }))
  await page.route('**/api/user/login', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ token: 'mail-token', user: { id: 9, username: 'mailuser', nickname: 'mailuser', email: 'mailuser@example.com', roles: ['USER'] } }),
  }))
  await page.route('**/api/user/password/reset', (route) => route.fulfill({ status: 200, contentType: 'application/json', body: ok(null) }))
  await page.route('**/api/user/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ id: 9, username: 'mailuser', nickname: 'mailuser', email: 'mailuser@example.com', roles: ['USER'] }),
  }))
  await page.route('**/api/problem/tags', (route) => route.fulfill({ status: 200, contentType: 'application/json', body: ok([]) }))
  await page.route('**/api/problem/list**', (route) => route.fulfill({ status: 200, contentType: 'application/json', body: ok({ records: [], total: 0, current: 1, size: 10 }) }))

  await page.goto('/register')
  await page.getByPlaceholder('3-50 个字符').fill('mailuser')
  await page.getByPlaceholder('用于登录和找回密码').fill('mailuser@example.com')
  await page.getByRole('button', { name: '获取验证码' }).click()
  await page.getByPlaceholder('6 位验证码').fill('123456')
  await page.getByPlaceholder('至少 6 位').fill('mail1234')
  await page.getByPlaceholder('再次输入密码').fill('mail1234')
  const registerRequest = page.waitForRequest('**/api/user/register')
  await page.getByRole('button', { name: '注册', exact: true }).click()
  expect((await registerRequest).postDataJSON()).toMatchObject({ email: 'mailuser@example.com', code: '123456' })
  await expect(page).toHaveURL(/\/login$/)

  await page.getByRole('tab', { name: '验证码登录' }).click()
  await page.getByPlaceholder('输入注册邮箱').fill('mailuser@example.com')
  await page.getByRole('button', { name: '获取验证码' }).click()
  await page.getByPlaceholder('6 位验证码').fill('654321')
  const loginRequest = page.waitForRequest('**/api/user/login')
  await page.getByRole('button', { name: '登录', exact: true }).click()
  expect((await loginRequest).postDataJSON()).toMatchObject({ email: 'mailuser@example.com', code: '654321' })
  await expect(page).toHaveURL(/\/$/)

  await page.goto('/forgot-password')
  await page.getByPlaceholder('输入注册邮箱').fill('mailuser@example.com')
  await page.getByRole('button', { name: '获取验证码' }).click()
  await page.getByPlaceholder('6 位验证码').fill('112233')
  await page.getByPlaceholder('至少 6 位').fill('newpass123')
  await page.getByPlaceholder('再次输入新密码').fill('newpass123')
  const resetRequest = page.waitForRequest('**/api/user/password/reset')
  await page.getByRole('button', { name: '重置密码', exact: true }).click()
  expect((await resetRequest).postDataJSON()).toMatchObject({ email: 'mailuser@example.com', code: '112233', newPassword: 'newpass123' })
  await expect(page).toHaveURL(/\/login$/)
  expect(codePurposes).toEqual(['REGISTER', 'LOGIN', 'RESET_PASSWORD'])
})
