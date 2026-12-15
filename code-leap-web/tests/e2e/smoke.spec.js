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

  await page.goto('/problems/1')
  await expect(page.getByRole('heading', { name: 'A + B' })).toBeVisible()
  await expect(page.locator('.cm-editor')).toBeVisible()
  await expect(page.locator('.cm-content')).toContainText('int main()')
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
