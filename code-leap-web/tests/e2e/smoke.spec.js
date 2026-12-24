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
      hints: ['第一条提示：先核对样例输出。', '第二条提示：检查循环边界。'],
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

test('shows freely available hints before any submission', async ({ page }) => {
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
      hints: ['第一条提示：先核对样例输出。', '第二条提示：检查循环边界。'],
    }),
  }))
  await page.route('**/api/problem/1/test-cases', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([{ id: 1, input: '1 2', output: '3' }]),
  }))
  await page.route('**/api/learning/problems/1', (route) => route.fulfill({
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
      hintCount: 2,
      availableHintCount: 2,
      referenceUnlocked: false,
      nextAction: '先完成一次提交，平台会给出可解释的诊断',
      nextReviewAt: null,
      nextProblem: null,
      viewedHintLevels: [],
    }),
  }))
  await page.route('**/api/learning/problems/1/hints/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ level: 1, content: '第一条提示：先核对样例输出。' }),
  }))
  await page.route('**/api/learning/problems/1/hints/2', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ level: 2, content: '第二条提示：检查循环边界。' }),
  }))

  await page.goto('/problems/1')
  await expect(page.getByRole('heading', { name: 'A + B' })).toBeVisible()
  await expect(page.getByRole('heading', { name: '解题提示' })).toBeVisible()

  const secondHint = page.locator('.hint-item').filter({ hasText: '提示 2' })
  await secondHint.getByRole('button', { name: '提示 2' }).click()
  await expect(page.getByText('第二条提示：检查循环边界。')).toBeVisible()
  const firstHint = page.locator('.hint-item').filter({ hasText: '提示 1' })
  await firstHint.getByRole('button', { name: '提示 1' }).click()
  await expect(page.getByText('第一条提示：先核对样例输出。')).toBeVisible()
})

test('code editor keeps operators literal and supports Tab indentation', async ({ page }) => {
  await mockLoggedInUser(page)
  await page.route('**/api/problem/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      id: 1,
      title: '编辑测试',
      difficulty: 1,
      type: 'PROGRAMMING',
      description: '测试编辑器',
      inputDesc: '输入',
      outputDesc: '输出',
      sampleInput: '1 2',
      sampleOutput: '3',
      timeLimitMs: 1000,
      memoryLimitMb: 256,
      tags: [],
      templates: [{ language: 'cpp', code: '' }],
    }),
  }))
  await page.route('**/api/problem/1/test-cases**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))

  await page.goto('/problems/1')
  const content = page.locator('.cm-content')
  await expect(content).toBeVisible()
  await expect.poll(() => content.evaluate((el) => getComputedStyle(el).fontVariantLigatures)).toBe('none')

  await content.click()
  await page.keyboard.press('Control+A')
  await page.keyboard.press('Backspace')
  await page.keyboard.type('a>=b')
  const literal = (await page.locator('.cm-line').first().textContent()).replace(/\u00a0/g, ' ')
  expect(literal).toContain('a>=b')
  expect(literal).not.toContain('≥')

  await page.keyboard.press('Control+A')
  await page.keyboard.press('Backspace')
  await page.keyboard.type('x')
  await page.keyboard.press('Tab')
  await page.keyboard.type('y')
  const indented = (await page.locator('.cm-line').first().textContent()).replace(/\u00a0/g, ' ')
  expect(indented).toContain('x    y')
})

test('solution code keeps operators literal across shared code typography', async ({ page }) => {
  await mockLoggedInUser(page)
  await page.route('**/api/problem/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      id: 1,
      title: 'Solution typography test',
      difficulty: 1,
      type: 'PROGRAMMING',
      description: 'Editor test',
      inputDesc: 'Input',
      outputDesc: 'Output',
      sampleInput: '1 2',
      sampleOutput: '3',
      timeLimitMs: 1000,
      memoryLimitMb: 256,
      tags: [],
      templates: [{ language: 'cpp', code: '' }],
    }),
  }))
  await page.route('**/api/problem/1/test-cases**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))
  await page.route('**/api/answer/1/access', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ unlocked: true, submissionCount: 1, failedAttempts: 0 }),
  }))
  await page.route('**/api/answer/1/solutions**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ records: [], total: 0, current: 1, size: 10 }),
  }))
  await page.route('**/api/answer/1', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({
      problemId: 1,
      content: 'Compare values directly.',
      solutions: {
        cpp: 'class Solution {\npublic:\n    bool atLeast(int a, int b) { return a >= b; }\n};',
      },
      updateTime: null,
    }),
  }))

  await page.goto('/problems/1')
  await page.locator('#problem-solution-tab').click()
  const officialSolution = page.locator('.official-solution-row')
  await expect(officialSolution).toBeEnabled()
  await officialSolution.click()

  const codeBlock = page.locator('.article-code pre')
  await expect(codeBlock).toBeVisible()
  await expect.poll(() => codeBlock.evaluate((el) => getComputedStyle(el).fontVariantLigatures)).toBe('none')
  const solutionCode = await codeBlock.textContent()
  expect(solutionCode).toContain('a >= b')
  expect(solutionCode).not.toContain('\u2265')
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
  await page.route('**/api/problem/daily', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok(null),
  }))
  await page.route('**/api/problem/favorite-folders', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))
  await page.route('**/api/activity/heatmap', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok({ days: [] }),
  }))

  await page.goto('/')
  await page.getByPlaceholder('输入用户名').fill('admin')
  await page.getByPlaceholder('输入登录密码').fill('admin-password')
  await page.getByRole('button', { name: '登录', exact: true }).click()

  await expect(page).toHaveURL(/\/admin$/)
  await expect(page.getByRole('heading', { name: '后台概览' })).toBeVisible()
  await expect(page.locator('.admin-metrics')).toContainText('100')
  await expect(page.getByRole('link', { name: '题目管理', exact: true })).toBeVisible()
  await expect(page.getByRole('link', { name: '题库', exact: true })).toHaveCount(0)

  await page.getByRole('link', { name: '用户端', exact: true }).click()
  await expect(page).toHaveURL(/\/$/)
  await expect(page.getByRole('link', { name: '题目', exact: true })).toBeVisible()
  await expect(page.getByRole('link', { name: '管理后台', exact: true })).toBeVisible()
  await page.getByRole('link', { name: '管理后台', exact: true }).click()
  await expect(page).toHaveURL(/\/admin$/)
  await expect(page.getByRole('heading', { name: '后台概览' })).toBeVisible()
})

test('administrator downloads the problem template and uploads a completed workbook', async ({ page }) => {
  const admin = { id: 1, username: 'admin', nickname: '管理员', roles: ['ADMIN'] }
  await page.addInitScript(() => localStorage.setItem('token', 'admin-token'))
  await page.route('**/api/user/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok(admin),
  }))
  await page.route('**/api/problem/tags', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))
  await page.route('**/api/admin/problems**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    if (request.method() === 'GET' && url.pathname === '/api/admin/problems') {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: ok({ records: [], total: 0, current: 1, size: 10 }),
      })
      return
    }
    if (request.method() === 'GET' && url.pathname === '/api/admin/problems/import-template') {
      await route.fulfill({
        status: 200,
        contentType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
        headers: { 'Content-Disposition': "attachment; filename*=UTF-8''problem-import-template.xlsx" },
        body: Buffer.from([0x50, 0x4b, 0x03, 0x04]),
      })
      return
    }
    if (request.method() === 'POST' && url.pathname === '/api/admin/problems/import') {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: ok({ importedCount: 2, problems: [{ id: 101, title: '题目一' }, { id: 102, title: '题目二' }] }),
      })
      return
    }
    await route.fallback()
  })
  await page.route('**/api/admin/problem-import-jobs', async (route) => {
    await route.fulfill({
      status: 202,
      contentType: 'application/json',
      body: ok({ jobId: 'import-job-1', status: 'QUEUED' }),
    })
  })
  await page.route('**/api/admin/problem-jobs**', async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname === '/api/admin/problem-jobs') {
      await route.fulfill({ status: 200, contentType: 'application/json', body: ok([]) })
      return
    }
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({
        jobId: 'import-job-1', type: 'IMPORT', status: 'SUCCEEDED', totalCount: 2,
        successCount: 2, skippedCount: 0, failedCount: 0, progressPercent: 100,
        errorMessage: null, reportAvailable: false, retryable: false,
      }),
    })
  })

  await page.goto('/admin/problems')
  await page.getByRole('button', { name: '批量导入', exact: true }).click()
  const dialog = page.getByRole('dialog', { name: '批量导入题目' })
  await expect(dialog).toBeVisible()

  const downloadPromise = page.waitForEvent('download')
  await dialog.getByRole('button', { name: '下载 Excel 模板', exact: true }).click()
  const download = await downloadPromise
  expect(download.suggestedFilename()).toBe('题目批量导入模板.xlsx')

  await dialog.locator('input[type=file]').setInputFiles({
    name: '批量导入测试.xlsx',
    mimeType: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    buffer: Buffer.from('fake-xlsx'),
  })
  await expect(dialog.getByText('批量导入测试.xlsx')).toBeVisible()
  await dialog.getByRole('button', { name: '开始导入', exact: true }).click()

  await expect(dialog).toBeHidden()
  await expect(page.getByText('批量导入完成：成功 2，跳过 0')).toBeVisible()
  await expect(page.locator('.async-job-row')).toHaveCount(0, { timeout: 6000 })
})

test('administrator selects problems and publishes them in one batch', async ({ page }) => {
  const admin = { id: 1, username: 'admin', nickname: '管理员', roles: ['ADMIN'] }
  const problemRows = [
    { id: 612, problemNo: 0, title: '待发布题', difficulty: 1, type: 'PROGRAMMING', tags: [], versionId: null, createTime: '2026-12-20T10:00:00' },
    { id: 613, problemNo: 102, title: '已发布题', difficulty: 2, type: 'PROGRAMMING', tags: [], versionId: 501, createTime: '2026-12-20T10:01:00' },
  ]
  await page.addInitScript(() => localStorage.setItem('token', 'admin-token'))
  await page.route('**/api/user/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok(admin),
  }))
  await page.route('**/api/problem/tags', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))
  let publishBody = null
  await page.route('**/api/admin/problems**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    if (request.method() === 'GET' && url.pathname === '/api/admin/problems') {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: ok({ records: problemRows, total: 2, current: 1, size: 10 }),
      })
      return
    }
    if (request.method() === 'POST' && url.pathname === '/api/admin/problems/batch-publish') {
      publishBody = request.postDataJSON()
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: ok({
          publishedCount: 1,
          skippedCount: 1,
          failedCount: 0,
          results: [
            { problemId: 612, title: '待发布题', success: true, published: true, versionId: 600, problemNo: 103, message: '验题通过并已发布' },
            { problemId: 613, title: '已发布题', success: true, published: false, versionId: 501, problemNo: 102, message: '已发布，无需重复操作' },
          ],
        }),
      })
      return
    }
    await route.fallback()
  })
  await page.route('**/api/admin/problem-publish-jobs', async (route) => {
    publishBody = route.request().postDataJSON()
    await route.fulfill({
      status: 202,
      contentType: 'application/json',
      body: ok({ jobId: 'publish-job-1', status: 'QUEUED' }),
    })
  })
  await page.route('**/api/admin/problem-jobs**', async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname === '/api/admin/problem-jobs') {
      await route.fulfill({ status: 200, contentType: 'application/json', body: ok([]) })
      return
    }
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({
        jobId: 'publish-job-1', type: 'PUBLISH', status: 'SUCCEEDED', totalCount: 2,
        successCount: 1, skippedCount: 1, failedCount: 0, progressPercent: 100,
        errorMessage: null, reportAvailable: false, retryable: false,
      }),
    })
  })

  await page.goto('/admin/problems')
  await expect(page.getByRole('columnheader', { name: '题号', exact: true })).toBeVisible()
  const checkboxes = page.locator('.el-table__body .el-checkbox')
  await checkboxes.nth(0).click()
  await checkboxes.nth(1).click()
  const batchButton = page.getByRole('button', { name: /批量发布/ })
  await expect(batchButton).toContainText('2')
  await batchButton.click()
  await page.getByRole('button', { name: '创建发布任务', exact: true }).click()

  await expect.poll(() => publishBody?.problemIds).toEqual([612, 613])
  await expect(page.getByText('批量发布完成：成功 1，跳过 1')).toBeVisible()
  await expect(page.locator('.async-job-row')).toHaveCount(0, { timeout: 6000 })
})

test('administrator keeps batch selection across problem pages', async ({ page }) => {
  const admin = { id: 1, username: 'admin', nickname: 'Admin', roles: ['ADMIN'] }
  const firstPage = [{ id: 701, problemNo: 1, title: 'First page problem', difficulty: 1, type: 'PROGRAMMING', tags: [], versionId: 1, createTime: '2026-12-20T10:00:00' }]
  const secondPage = [{ id: 702, problemNo: 11, title: 'Second page problem', difficulty: 1, type: 'PROGRAMMING', tags: [], versionId: 11, createTime: '2026-12-20T10:01:00' }]
  await page.addInitScript(() => localStorage.setItem('token', 'admin-token'))
  await page.route('**/api/user/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok(admin),
  }))
  await page.route('**/api/problem/tags', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))
  let publishBody = null
  await page.route('**/api/admin/problems**', async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname === '/api/admin/problems') {
      const pageNum = Number(url.searchParams.get('pageNum') || 1)
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: ok({ records: pageNum === 2 ? secondPage : firstPage, total: 11, current: pageNum, size: 10 }),
      })
      return
    }
    await route.fallback()
  })
  await page.route('**/api/admin/problem-publish-jobs', async (route) => {
    publishBody = route.request().postDataJSON()
    await route.fulfill({
      status: 202,
      contentType: 'application/json',
      body: ok({ jobId: 'cross-page-job', status: 'QUEUED' }),
    })
  })
  await page.route('**/api/admin/problem-jobs**', async (route) => {
    const url = new URL(route.request().url())
    if (url.pathname === '/api/admin/problem-jobs') {
      await route.fulfill({ status: 200, contentType: 'application/json', body: ok([]) })
      return
    }
    await route.fulfill({
      status: 200,
      contentType: 'application/json',
      body: ok({
        jobId: 'cross-page-job', type: 'PUBLISH', status: 'SUCCEEDED', totalCount: 2,
        successCount: 2, skippedCount: 0, failedCount: 0, progressPercent: 100,
        errorMessage: null, reportAvailable: false, retryable: false,
      }),
    })
  })

  await page.goto('/admin/problems')
  await expect(page.getByText('First page problem', { exact: true })).toBeVisible()
  await page.locator('.el-table__body .el-checkbox').first().click()
  await page.locator('.el-pager li.number').filter({ hasText: '2' }).click()
  await expect(page.getByText('Second page problem', { exact: true })).toBeVisible()
  await page.locator('.el-table__body .el-checkbox').first().click()

  const batchButton = page.getByRole('button', { name: /批量发布/ })
  await expect(batchButton).toContainText('2')
  await batchButton.click()
  await page.getByRole('button', { name: '创建发布任务', exact: true }).click()
  await expect.poll(() => publishBody?.problemIds).toEqual([701, 702])
})

test('administrator selects problems and deletes them in one batch', async ({ page }) => {
  const admin = { id: 1, username: 'admin', nickname: '管理员', roles: ['ADMIN'] }
  const problemRows = [
    { id: 612, problemNo: -1, title: '待删除题一', difficulty: 1, type: 'PROGRAMMING', tags: [], versionId: null, createTime: '2026-12-20T10:00:00' },
    { id: 613, problemNo: 102, title: '待删除题二', difficulty: 2, type: 'PROGRAMMING', tags: [], versionId: 501, createTime: '2026-12-20T10:01:00' },
  ]
  await page.addInitScript(() => localStorage.setItem('token', 'admin-token'))
  await page.route('**/api/user/me', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok(admin),
  }))
  await page.route('**/api/problem/tags', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))
  await page.route('**/api/admin/problem-jobs**', (route) => route.fulfill({
    status: 200,
    contentType: 'application/json',
    body: ok([]),
  }))
  let deleteBody = null
  await page.route('**/api/admin/problems**', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    if (request.method() === 'GET' && url.pathname === '/api/admin/problems') {
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: ok({ records: problemRows, total: 2, current: 1, size: 10 }),
      })
      return
    }
    if (request.method() === 'POST' && url.pathname === '/api/admin/problems/batch-delete') {
      deleteBody = request.postDataJSON()
      await route.fulfill({
        status: 200,
        contentType: 'application/json',
        body: ok({
          deletedCount: 2,
          failedCount: 0,
          results: [
            { problemId: 612, title: '待删除题一', success: true, message: '已删除' },
            { problemId: 613, title: '待删除题二', success: true, message: '已删除' },
          ],
        }),
      })
      return
    }
    await route.fallback()
  })

  await page.goto('/admin/problems')
  await expect(page.getByRole('columnheader', { name: '题号', exact: true })).toBeVisible()
  const checkboxes = page.locator('.el-table__body .el-checkbox')
  await checkboxes.nth(0).click()
  await checkboxes.nth(1).click()
  const deleteButton = page.getByRole('button', { name: /批量删除/ })
  await expect(deleteButton).toContainText('2')
  await deleteButton.click()
  await page.getByRole('button', { name: '确认删除', exact: true }).click()

  await expect.poll(() => deleteBody?.problemIds).toEqual([612, 613])
  await expect(page.getByText('已删除 2 道题目')).toBeVisible()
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
