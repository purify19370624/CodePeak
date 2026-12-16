import { expect, test } from '@playwright/test'

const ok = (data) => JSON.stringify({ code: 0, message: 'ok', data })

async function mockLoggedInUser(page) {
  await page.addInitScript(() => localStorage.setItem('token', 'test-access-token'))
  await page.route('**/api/user/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ id: 1, username: 'e2e', nickname: '测试用户', roles: ['USER'] }),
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
  await expect(page.getByText('提交一次后解锁', { exact: true })).toBeVisible()
  await expect(page.getByText('共 2 个，点击展开查看输入与期望输出')).toBeVisible()
  await page.getByText('测试点 #2').click()
  await expect(page.locator('.testcase-content')).toContainText('10 20')
  await expect(page.locator('.cm-editor')).toBeVisible()
  await expect(page.locator('.cm-content')).toContainText('int main()')
})

test('shows inline judge progress without leaving the problem page', async ({ page }) => {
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
      body: ok({ unlocked: accessRequests > 1, submissionCount: accessRequests > 1 ? 1 : 0 }),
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
  await expect(page.getByRole('button', { name: '查看参考答案' })).toBeVisible()
  await expect(page.getByRole('button', { name: '提交', exact: true })).toBeEnabled()
  await page.getByRole('button', { name: '查看参考答案' }).click()
  await expect(page.locator('.answer-dialog')).toBeVisible()
  await expect(page.locator('.explanation-text')).toContainText('时间复杂度：O(1)')
  await expect(page.locator('.code-view')).toContainText('return a + b;')
  await page.getByRole('tab', { name: 'Python' }).click()
  await expect(page.locator('.code-view')).toContainText('def add')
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
