const assert = require('node:assert/strict')
const fs = require('node:fs/promises')
const path = require('node:path')
const { chromium, expect } = require('playwright/test')

const baseURL = process.env.DCC_E2E_URL || 'http://127.0.0.1:8061'
const output = path.resolve(process.env.DCC_E2E_OUTPUT || 'output/dcc-upload-scope-reset')
const project = 'E2E-WORD1030-DCC-UPLOAD / E2E-WORD1030-DCC-UPLOAD'
const runId = `SCOPE-${Date.now()}`
const checks = []
const material = suffix => ({ name: `${runId}-${suffix}.txt`, mimeType: 'text/plain', buffer: Buffer.from(`${runId} ${suffix}`) })

async function run() {
  await fs.mkdir(output, { recursive: true })
  const browser = await chromium.launch({ headless: true })
  const context = await browser.newContext({ viewport: { width: 1600, height: 1100 } })
  await context.tracing.start({ screenshots: true, snapshots: true })
  const page = await context.newPage()
  page.setDefaultTimeout(15000)
  try {
    await page.goto(baseURL)
    await page.getByRole('combobox').first().fill('芋道源码')
    await page.getByRole('option', { name: '芋道源码', exact: true }).click()
    await page.getByPlaceholder('请输入用户名', { exact: true }).fill('admin')
    await page.getByPlaceholder('请输入密码', { exact: true }).first().fill('admin123')
    await page.getByRole('button', { name: '登录', exact: true }).click()
    await page.getByText('瑛泰管理员', { exact: true }).waitFor()
    await page.getByText('文控中心', { exact: true }).click()
    await page.getByRole('menuitem', { name: '受控文件上传', exact: true }).click()
    const form = page.locator('.controlled-upload-form')
    await form.getByRole('combobox').first().click()
    await page.getByRole('option', { name: project, exact: true }).click()
    const seed = async () => {
      await form.locator('input[type=file]').nth(0).setInputFiles(material('main'))
      await form.locator('input[type=file]').nth(1).setInputFiles(material('attachment'))
      await expect(page.locator('.text-page')).toContainText(`${runId} main`)
      await expect(form.locator('.attachment-list')).toContainText(`${runId}-attachment.txt`)
      await form.locator('.el-form-item').filter({ hasText: '文件编号' }).getByRole('textbox').fill(runId)
      await form.getByPlaceholder('如 A/1').fill('A/2')
    }
    for (const scope of ['QMS 文件', '通用文件', '项目']) {
      await seed()
      await form.locator('.el-radio-button').filter({ hasText: scope }).click()
      await expect(page.getByText('选择受控主文件后查看正文', { exact: true })).toBeVisible()
      await expect(form.locator('.file-name')).toHaveCount(0)
      await expect(form.getByPlaceholder('如 A/1')).toHaveValue('')
      await expect(form.locator('.el-form-item').filter({ hasText: '文件编号' }).getByRole('textbox')).toHaveValue('')
      await page.screenshot({ path: path.join(output, `controlled-${scope}.png`), fullPage: true })
      checks.push(`受控文件上传切换至${scope}清空主文件、附件、预览及登记信息`)
      console.log('PASS', checks.at(-1))
    }
    await form.getByRole('combobox').first().click()
    await page.getByRole('option', { name: project, exact: true }).click()
    await seed()
    await form.getByRole('combobox').first().click()
    await page.getByRole('option', { name: 'E2E-WORD1030-DCC-RESTART 项目 / E2E-WORD1030-DCC-RESTART', exact: true }).click()
    await expect(page.getByText('选择受控主文件后查看正文', { exact: true })).toBeVisible()
    await expect(form.locator('.file-name')).toHaveCount(0)
    checks.push('受控文件上传切换目标项目清空主文件、附件及预览')
    console.log('PASS', checks.at(-1))
    await page.getByRole('menuitem', { name: '文件上传', exact: true }).click()
    await page.waitForURL('**/dcc/controlled-file/upload')
    const field = label => page.locator('.el-form-item').filter({ has: page.locator('.el-form-item__label').filter({ hasText: new RegExp(`^${label}$`) }) })
    const selectProject = async code => {
      await field('DCC项目').getByRole('combobox').click()
      await page.getByRole('option', { name: code, exact: true }).click()
    }
    await selectProject('E2E-WORD1030-DCC-UPLOAD')
    const seedUpload = async () => {
      await field('文件类型').getByRole('combobox').click()
      await page.getByRole('option', { name: '通用文件 / 其他类型 / 其他', exact: true }).click()
      const dialog = page.getByRole('dialog', { name: '确认切换文件类型' })
      if (await dialog.isVisible()) await dialog.getByRole('button', { name: '确定', exact: true }).click()
      await expect(page.getByTestId('dcc-upload-category-leaf-display')).toContainText('其他')
      await page.locator('.el-upload input[type=file]').last().setInputFiles(material('main'))
      await expect(page.getByText(`${runId} main`, { exact: true })).toBeVisible({ timeout: 30000 })
      await page.getByTestId('dcc-upload-attachment-files').locator('input[type=file]').setInputFiles(material('attachment'))
      await expect(page.getByRole('button', { name: '选择附件', exact: true })).toBeEnabled({ timeout: 30000 })
      await expect(page.locator('.el-upload-list__item')).toContainText(`${runId}-attachment.txt`)
    }
    const assertUploadCleared = async () => {
      await expect(page.locator('.upload-main-file-summary')).toHaveCount(0)
      await expect(page.locator('.el-upload-list__item')).toHaveCount(0)
      await expect(page.getByText('选择主文件后在此预览', { exact: true })).toBeVisible()
      await expect(page.getByText(`${runId} main`, { exact: true })).toHaveCount(0)
    }
    for (const scope of ['QMS 文件', '通用文件', '项目']) {
      await seedUpload()
      const target = page.locator('.el-radio-button').filter({ hasText: scope })
      await target.click()
      const confirm = page.getByRole('dialog', { name: '确认切换项目' })
      await confirm.getByRole('button', { name: '取消', exact: true }).click()
      await expect(page.locator('.upload-main-file-summary')).toContainText(`${runId}-main.txt`)
      await expect(page.locator('.el-upload-list__item')).toContainText(`${runId}-attachment.txt`)
      await expect(page.getByText(`${runId} main`, { exact: true })).toBeVisible()
      await expect(target).not.toHaveClass(/is-active/)
      checks.push(`文件上传取消切换至${scope}保留主文件、附件及预览`)
      console.log('PASS', checks.at(-1))
      await page.screenshot({ path: path.join(output, `upload-cancel-${scope}.png`), fullPage: true })
      await target.click()
      await confirm.getByRole('button', { name: '确定', exact: true }).click()
      await assertUploadCleared()
      await expect(target).toHaveClass(/is-active/)
      checks.push(`文件上传确认切换至${scope}清空主文件、附件及预览`)
      console.log('PASS', checks.at(-1))
      await page.screenshot({ path: path.join(output, `upload-confirm-${scope}.png`), fullPage: true })
    }
    await selectProject('E2E-WORD1030-DCC-UPLOAD')
    await seedUpload()
    await selectProject('E2E-WORD1030-DCC-RESTART')
    await page.getByRole('dialog', { name: '确认切换项目' }).getByRole('button', { name: '确定', exact: true }).click()
    await assertUploadCleared()
    checks.push('文件上传确认更换目标项目清空主文件、附件及预览')
    console.log('PASS', checks.at(-1))
    await page.getByRole('menuitem', { name: '受控文件上传', exact: true }).click()
    await page.waitForURL('**/dcc/controlled-upload')
    assert.equal(checks.length, 11)
    await fs.writeFile(path.join(output, 'result.json'), JSON.stringify({ runId, baseURL, checks }, null, 2))
  } catch (error) {
    await page.screenshot({ path: path.join(output, 'failure.png'), fullPage: true })
    console.error(await page.locator('body').innerText())
    throw error
  } finally {
    await context.tracing.stop({ path: path.join(output, 'trace.zip') })
    await browser.close()
  }
}
run().catch(error => { console.error(error); process.exitCode = 1 })
