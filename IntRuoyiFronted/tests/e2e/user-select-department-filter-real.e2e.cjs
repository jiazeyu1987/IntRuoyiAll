const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { chromium } = require('playwright')

const base = process.env.E2E_BASE_URL || 'http://127.0.0.1:8081'
const output = path.resolve(__dirname, '../../../artifacts/role-department-filter-20261207')
fs.mkdirSync(output, { recursive: true })
const report = { base, startedAt: new Date().toISOString(), cases: [], errors: [] }
const save = () => fs.writeFileSync(path.join(output, 'result.json'), JSON.stringify(report, null, 2))

;(async () => {
  const browser = await chromium.launch({ headless: true })
  const page = await browser.newPage({ viewport: { width: 1440, height: 1000 } })
  page.setDefaultTimeout(15000)
  page.on('pageerror', error => report.errors.push(error.message))
  try {
    await page.goto(`${base}/login`, { waitUntil: 'domcontentloaded' })
    const form = page.locator('form.login-form:visible').first()
    await form.locator('.el-select').first().click()
    await page.getByRole('option', { name: '芋道源码', exact: true }).click()
    await form.getByPlaceholder('请输入用户名', { exact: true }).fill('admin')
    await form.getByPlaceholder('请输入密码', { exact: true }).fill('admin123')
    await form.getByRole('button', { name: '登录', exact: true }).click()
    await page.waitForURL(url => !url.pathname.startsWith('/login'), { timeout: 30000 })
    await page.goto(`${base}/system/role`, { waitUntil: 'domcontentloaded' })
    await page.getByRole('button', { name: '分配', exact: true }).first().click()
    const dialog = page.getByRole('dialog').filter({ hasText: '分配权限角色' })
    await dialog.locator('.el-table__body-wrapper tbody tr').first().waitFor()
    const field = label => dialog.locator('.el-form-item').filter({
      has: page.locator('.el-form-item__label', { hasText: new RegExp(`^${label}$`) })
    })
    const input = label => field(label).locator('input').first()
    const cells = () => dialog.locator('.el-table__body-wrapper tbody tr').evaluateAll(rows =>
      rows.map(row => Array.from(row.querySelectorAll('td'), cell => cell.innerText.trim())))
    const query = async (button = '查询') => {
      const response = page.waitForResponse(r => new URL(r.url()).pathname === '/admin-api/system/user/page')
      await dialog.getByRole('button', { name: button, exact: true }).click()
      const result = await response
      const body = await result.json()
      assert.equal(result.status(), 200)
      assert.equal(body.code, 0)
      await dialog.locator('.el-loading-mask:visible').waitFor({ state: 'hidden' })
      return { data: body.data, query: Object.fromEntries(new URL(result.url()).searchParams) }
    }
    const record = async (name, result) => {
      report.cases.push({ name, passed: true, total: result.data.total, query: result.query })
      await dialog.screenshot({ path: path.join(output, `${report.cases.length.toString().padStart(2, '0')}.png`) })
      save()
      console.log(`PASS ${name}: ${result.data.total}`)
    }
    const selectDepartment = async name => {
      await field('部门').locator('input[role=combobox]').fill(name)
      await page.locator('.el-select-dropdown:visible .el-tree-node__content')
        .filter({ hasText: new RegExp(`^${name}$`) }).locator('.el-checkbox').click()
      await dialog.locator('.el-dialog__header').click()
    }
    await selectDepartment('研发部门')
    let result = await query()
    assert.ok(result.data.total > 0)
    assert.ok((await cells()).every(row => row[6] === '研发部门'))
    assert.equal(result.query['deptIds[0]'], '103')
    await record('单部门筛选', result)
    const departmentTotal = result.data.total
    for (const [label, value] of [['用户名称', 'dccquery'], ['用户昵称', 'DCC Query'], ['手机号码', '13000000001']]) {
      await input(label).fill(value)
    }
    result = await query()
    assert.equal(result.data.total, 1)
    assert.equal((await cells())[0][5], 'dccquery')
    await record('部门与账号昵称手机号组合筛选', result)
    await input('用户名称').fill('no_such_user_role_filter_20261207')
    result = await query()
    assert.equal(result.data.total, 0)
    assert.match(await dialog.innerText(), /当前范围内无可选人员/)
    await record('无匹配结果', result)
    result = await query('重置')
    assert.ok(result.data.total > departmentTotal)
    for (const label of ['用户名称', '用户昵称', '手机号码']) assert.equal(await input(label).inputValue(), '')
    assert.match(await field('部门').innerText(), /请选择部门/)
    assert.equal(result.query['deptIds[0]'], undefined)
    await record('重置清空条件并恢复列表', result)
    await selectDepartment('研发部门')
    await selectDepartment('运维部门')
    result = await query()
    assert.ok(result.data.total > departmentTotal)
    assert.ok((await cells()).every(row => ['研发部门', '运维部门'].includes(row[6])))
    await record('多部门并集筛选', result)
    await field('部门').locator('.el-checkbox').filter({ hasText: '包含子部门' }).click()
    result = await query()
    assert.equal(result.query.includeChildDepts, 'false')
    assert.ok((await cells()).every(row => ['研发部门', '运维部门'].includes(row[6])))
    await record('关闭包含子部门', result)
    assert.deepEqual(report.errors, [])
    await dialog.getByRole('button', { name: '取消', exact: true }).click()
    report.passed = true
  } catch (error) {
    report.passed = false
    report.failure = error.stack
    await page.screenshot({ path: path.join(output, 'failure.png') }).catch(() => {})
    throw error
  } finally {
    report.finishedAt = new Date().toISOString()
    save()
    await browser.close()
  }
})().catch(error => { console.error(error); process.exitCode = 1 })
