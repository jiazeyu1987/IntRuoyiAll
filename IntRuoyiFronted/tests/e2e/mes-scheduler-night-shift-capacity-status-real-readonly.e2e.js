const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { chromium } = require('playwright')

const repoRoot = path.resolve(__dirname, '..', '..')
const workspaceRoot = path.resolve(repoRoot, '..')
const artifactDir = path.join(
  workspaceRoot,
  'doc',
  'tasks',
  '20260813-scheduler-seven-issues-closure',
  'artifacts',
  'night-shift-capacity-status',
  'real-ui-current'
)

const baseUrl = (
  process.env.MES_SCHEDULER_NIGHT_CAPACITY_BASE_URL || 'http://127.0.0.1:8081'
).replace(/\/+$/, '')

const isVisible = async (locator) =>
  (await locator.count()) > 0 && locator.isVisible().catch(() => false)

const parseBody = (response) =>
  response.json().catch(async () => ({ raw: await response.text().catch(() => '') }))

async function loginWithPrefilledLocalForm(page) {
  await page.goto(
    `${baseUrl}/login?redirect=${encodeURIComponent('/mes/pro/scheduler-workbench')}`,
    { waitUntil: 'domcontentloaded', timeout: 60000 }
  )
  const form = page.locator('form.login-form:visible').first()
  await form.waitFor({ state: 'visible', timeout: 60000 }).catch(() => {})
  if (!(await isVisible(form)) && !page.url().includes('/login')) {
    return { tenant: '当前登录租户', username: '当前登录用户' }
  }
  assert.ok(await isVisible(form), `登录表单未出现，当前地址：${page.url()}`)
  assert.equal(
    await page
      .locator(
        '.verify-img-panel:visible, .verify-bar-area:visible, input[placeholder="请输入验证码"]:visible'
      )
      .count(),
    0,
    '登录页验证码已开启，无法执行无人值守只读验证。'
  )

  const tenantInput = form.locator('.el-select input[role="combobox"], input.el-select__input').first()
  const usernameInput = form
    .locator('input[placeholder="请输入用户名"], input.el-input__inner:not([role="combobox"])')
    .first()
  const passwordInput = form.locator('input[placeholder="请输入密码"], input[type="password"]').first()
  const tenant = (await tenantInput.count()) > 0 ? (await tenantInput.inputValue()).trim() : '默认租户'
  const username = (await usernameInput.inputValue()).trim()
  assert.ok(username, '本机登录页必须提供预填用户名。')
  assert.ok((await passwordInput.inputValue()).trim(), '本机登录页必须提供预填密码。')

  const loginResponsePromise = page.waitForResponse(
    (response) =>
      response.url().includes('/admin-api/system/auth/login') &&
      response.request().method() === 'POST',
    { timeout: 60000 }
  )
  await form.getByRole('button', { name: /登录/ }).click()
  const response = await loginResponsePromise
  const body = await parseBody(response)
  assert.equal(response.status(), 200, `登录 HTTP ${response.status()}`)
  assert.equal(body.code, 0, `登录失败：${body.msg || body.code}`)
  await page.waitForFunction(() => !window.location.pathname.includes('/login'), null, {
    timeout: 60000
  })
  return { tenant: tenant || '默认租户', username }
}

async function main() {
  fs.mkdirSync(artifactDir, { recursive: true })
  const browser = await chromium.launch({ headless: true, args: ['--disable-dev-shm-usage'] })
  const context = await browser.newContext({ viewport: { width: 1440, height: 1000 }, locale: 'zh-CN' })
  const page = await context.newPage()
  page.setDefaultTimeout(60000)
  page.setDefaultNavigationTimeout(60000)
  const writes = []
  const pageErrors = []
  const runtimeStatusRequests = []
  let captureWrites = false
  let capturePageErrors = false
  page.on('request', (request) => {
    if (captureWrites && /\/scheduler-workbench\/(night-shift-capacity|auto-schedule-job)\/status/.test(request.url())) {
      runtimeStatusRequests.push(request.url())
    }
    if (
      captureWrites &&
      request.url().includes('/admin-api/') &&
      !['GET', 'HEAD', 'OPTIONS'].includes(request.method())
    ) {
      writes.push({ method: request.method(), url: request.url() })
    }
  })
  page.on('pageerror', (error) => {
    if (capturePageErrors) {
      pageErrors.push(error.message)
    }
  })

  try {
    const identity = await loginWithPrefilledLocalForm(page)
    await page.waitForLoadState('networkidle', { timeout: 30000 }).catch(() => undefined)
    captureWrites = true
    capturePageErrors = true
    const summaryPromise = page.waitForResponse(
      (response) =>
        response.url().includes('/admin-api/mes/pro/scheduler-workbench/summary') &&
        response.request().method() === 'GET',
      { timeout: 60000 }
    )
    await page.goto(`${baseUrl}/mes/pro/scheduler-workbench?nightCapacity=${Date.now()}`, {
      waitUntil: 'domcontentloaded',
      timeout: 60000
    })
    const summaryResponse = await summaryPromise
    const summaryBody = await parseBody(summaryResponse)
    assert.equal(summaryBody.code, 0, `工作台加载失败：${summaryBody.msg || summaryBody.code}`)

    await page.getByRole('button', { name: /排产设置/ }).first().click()
    const dialog = page.locator('.scheduler-workbench__settings-dialog').first()
    await dialog.waitFor({ state: 'visible', timeout: 60000 })
    await page.waitForFunction(
      () => document.querySelectorAll('.scheduler-workbench__settings-dialog .el-loading-mask').length === 0,
      null,
      { timeout: 60000 }
    )
    await page.getByRole('tab', { name: '排产策略', exact: true }).click()
    await dialog.getByText('自动重排时间', { exact: true }).waitFor({ state: 'visible' })
    await page.getByRole('button', { name: '保存', exact: true }).waitFor({ state: 'visible' })
    assert.equal(await dialog.locator('.scheduler-workbench__runtime-card, .scheduler-workbench__policy-runtime-status').count(), 0, '设置弹框不得再显示运行状态。')
    assert.equal(await dialog.getByRole('button', { name: /导入全部数据包|导出全部数据包/ }).count(), 0, '设置弹框不得再显示数据包入口。')
    assert.equal(await dialog.locator('.el-alert').count(), 0, '设置弹框不得再显示说明横幅。')
    assert.deepEqual(runtimeStatusRequests, [], '移除状态区域后不应请求运行状态。')

    await page.screenshot({
      path: path.join(artifactDir, 'night-shift-capacity-status.png'),
      fullPage: true
    })
    assert.deepEqual(writes, [], `只读验证产生写请求：${JSON.stringify(writes)}`)
    assert.deepEqual(pageErrors, [], `页面脚本错误：${JSON.stringify(pageErrors)}`)
    fs.writeFileSync(
      path.join(artifactDir, 'result.json'),
      JSON.stringify(
        {
          result: 'PASS',
          baseUrl,
          backendHealthUrl: 'http://127.0.0.1:48081/actuator/health',
          identity,
          runtimeStatusRequests,
          writes,
          pageErrors,
          screenshot: 'night-shift-capacity-status.png'
        },
        null,
        2
      ),
      'utf8'
    )
    console.log(
      'PASS: scheduler settings removed status and package controls, writes=0'
    )
  } catch (error) {
    await page
      .screenshot({ path: path.join(artifactDir, 'failure.png'), fullPage: true })
      .catch(() => {})
    fs.writeFileSync(path.join(artifactDir, 'error.txt'), `${error.stack || error.message}\n`, 'utf8')
    console.error(error.stack || error.message)
    process.exitCode = 1
  } finally {
    await browser.close()
  }
}

main()
