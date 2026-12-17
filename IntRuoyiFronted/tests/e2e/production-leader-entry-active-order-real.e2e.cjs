// Read-only local smoke test. Use a 测试1 production leader with at least two pages of orders.
const assert = require('node:assert/strict')
const { chromium } = require('playwright')

async function run() {
  const { ACTIVE_ORDER_E2E_USERNAME, ACTIVE_ORDER_E2E_PASSWORD, ACTIVE_ORDER_E2E_PIN } = process.env
  assert.ok(ACTIVE_ORDER_E2E_USERNAME && ACTIVE_ORDER_E2E_PASSWORD && /^\d{6}$/.test(ACTIVE_ORDER_E2E_PIN),
    'Set ACTIVE_ORDER_E2E_USERNAME, ACTIVE_ORDER_E2E_PASSWORD and ACTIVE_ORDER_E2E_PIN')
  const browser = await chromium.launch()
  try {
    const page = await browser.newPage({ viewport: { width: 1680, height: 950 } })
    const tenant = page.locator('#app').getByText('测试1', { exact: true })
    const pool = page.locator('[data-team-leader-active-order-pool-tab]:visible')
    const tab = page.getByRole('tab', { name: '活跃订单池', exact: true })
    const pin = page.locator('.leader-entry .pin-code-input input:visible').first()
    const unlock = async () => {
      await pin.waitFor()
      await tenant.waitFor()
      assert.equal(await pool.count(), 0, 'PIN 验证前不应显示订单池')
      await pin.click()
      await page.keyboard.type(ACTIVE_ORDER_E2E_PIN, { delay: 100 })
      await tab.waitFor()
    }
    const verifyPage = async (number, action) => {
      const [response] = await Promise.all([
        page.waitForResponse(r => {
          const url = new URL(r.url())
          return url.pathname.endsWith('/team-leader/active-order/page') &&
            url.searchParams.get('pageNo') === String(number) && r.request().method() === 'GET'
        }),
        action()
      ])
      assert.equal(response.status(), 200)
      const { code, data } = await response.json()
      assert.equal(code, 0, `活跃订单第 ${number} 页加载失败`)
      assert.equal(await tab.getAttribute('aria-selected'), 'true')
      assert.ok(data.list.length > 0, '需要有活跃订单的测试组长')
      const rows = pool.locator('[data-team-leader-active-order-list] tr.el-table__row:visible')
      await rows.first().waitFor()
      await pool.locator('.el-loading-mask:visible').waitFor({ state: 'hidden' })
      assert.equal(await rows.count(), data.list.length)
      const codes = await rows.locator('[data-team-leader-active-order-work-order-code]').allTextContents()
      assert.ok(codes.length === data.list.length && codes.every((value, i) => value.trim() === data.list[i].workOrderCode),
        '页面订单号与本次分页结果不一致')
      return data
    }

    await page.goto('http://localhost:8081/', { waitUntil: 'domcontentloaded' })
    await tenant.waitFor()
    await page.getByPlaceholder('请输入用户名').fill(ACTIVE_ORDER_E2E_USERNAME)
    await page.locator('input[placeholder="请输入密码"]:visible').fill(ACTIVE_ORDER_E2E_PASSWORD)
    await page.getByRole('button', { name: /登\s*录/ }).click()
    const menu = page.locator('.el-menu:visible').first()
    await menu.waitFor()
    await tenant.waitFor()
    await menu.getByText('生产执行', { exact: true }).click()
    await menu.getByText('生产班长', { exact: true }).click()
    await unlock()
    const first = await verifyPage(1, () => tab.click())
    assert.ok(first.total > first.list.length, '验证翻页需要至少两页活跃订单')
    await verifyPage(2, () => pool.locator('.el-pager li').getByText('2', { exact: true }).click())
    await page.reload({ waitUntil: 'domcontentloaded' })
    // No tab click here: the saved tab must issue its own successful page request after PIN verification.
    await verifyPage(1, unlock)
    console.log('PASS: 生产组长 PIN、活跃订单加载、翻页及刷新后恢复')
  } finally {
    await browser.close()
  }
}

run().catch(error => {
  console.error(error)
  process.exitCode = 1
})
