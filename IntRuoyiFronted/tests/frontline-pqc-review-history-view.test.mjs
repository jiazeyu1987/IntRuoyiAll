import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
import { parse, compileScript } from 'vue/compiler-sfc'
// Isolated component fixture; this is not real business E2E.

const require = createRequire(import.meta.url)
const sourceDir = fileURLToPath(new URL('../src/views/mes/pro/feedback/', import.meta.url))
const source = readFileSync(sourceDir + 'FrontlineFixedTemplatePanel.vue', 'utf8')
const parsed = parse(source).descriptor
const elements = []
function visit(node) {
  if (node.type === 1) elements.push(node)
  for (const child of node.children || []) visit(child)
}
visit(parsed.template.ast)
const approvalColumn = elements.find(node => node.tag === 'el-table-column' &&
  node.props.some(prop => prop.name === 'label' && prop.value?.content === '批准人'))
assert.ok(approvalColumn)

test('approval column shows review status and signatures without a history button after submission', async () => {
  const component = `<template><el-table :data="rows">${approvalColumn.loc.source}</el-table></template>
    <script setup lang="ts">
    import { ElTable, ElTableColumn, ElTag } from 'element-plus'
    import { getPqcRowApproval } from './frontlinePqcReviewDisplay'
    import SignatureTimeLink from '../../../signature-governance/components/SignatureTimeLink.vue'
    import { signatureRecordSignedAt } from '../../../signature-governance/components/signatureRecordEvidence'
    const rows = ['PENDING', 'APPROVED', 'REJECTED', 'REJECTED'].map((status, index) => {
      const eventId = 701 + index
      const taskOption = {
        taskStatus: index === 3 ? 'PENDING' : status === 'APPROVED' ? 'CONFIRMED' : 'SUBMITTED',
        returnedSubmission: index === 3 ? { row: { eventId } } : undefined,
        submittedEventId: eventId, currentReviewStatus: status,
        reviewHistory: status === 'PENDING' ? [] : [{ eventId, reviewStatus: status,
          reviewRemark: ['待复核', '同意', '请更正设备', '请核对检验数量'][index],
          reviewSignatureName: '复核人员', reviewSignedAt: '2026-11-13T08:30:00',
          reviewBusinessOccurredAt: index === 1 ? '2026-11-12T23:59:58' : null }]
      }
      return { taskOption, approval: getPqcRowApproval(taskOption) }
    })
    </script>`
  const compiled = compileScript(parse(component).descriptor, { id: 'review-history-test', inlineTemplate: true })
  const bundle = await createRequire(require.resolve('vite'))('esbuild').build({
    stdin: { contents: `import {createApp} from 'vue';import View from './review-history-test.vue';createApp(View).mount('#app')`, resolveDir: sourceDir, loader: 'js' },
    alias: { '@': fileURLToPath(new URL('../src/', import.meta.url)) },
    bundle: true, write: false, format: 'iife', platform: 'browser',
    define: { 'process.env.NODE_ENV': '"test"', __VUE_OPTIONS_API__: 'true', __VUE_PROD_DEVTOOLS__: 'false', __VUE_PROD_HYDRATION_MISMATCH_DETAILS__: 'false' },
    plugins: [{ name: 'review-test-view', setup(build) {
      build.onLoad({ filter: /SignatureTimeLink\.vue$/ }, ({ path }) => {
        const source = readFileSync(path, 'utf8').replace('<script setup lang="ts">',
          '<script setup lang="ts">\nimport { ElDialog, ElDescriptions, ElDescriptionsItem, ElButton } from "element-plus"')
        return { contents: compileScript(parse(source).descriptor, { id: 'signature-link-test', inlineTemplate: true }).content, loader: 'ts' }
      })
      build.onLoad({ filter: /review-history-test\.vue$/ }, () => ({ contents: compiled.content, loader: 'ts', resolveDir: sourceDir }))
      build.onResolve({ filter: /review-history-test\.vue$/ }, () => ({ path: sourceDir + 'review-history-test.vue' }))
    } }]
  })
  const browser = await require('playwright').chromium.launch({ headless: true })
  try {
    const page = await browser.newPage(), requests = [], errors = []
    page.on('request', request => requests.push(request.url()))
    page.on('pageerror', error => errors.push(error.message))
    await page.setContent('<div id="app"></div>')
    await page.addScriptTag({ content: bundle.outputFiles[0].text })
    await page.locator('[data-pqc-row-review-status]').first().waitFor({ state: 'attached', timeout: 5000 })
    assert.deepEqual(await page.locator('[data-pqc-row-review-status]').allTextContents(), ['待复核', '通过', '驳回', '驳回'])
    const cells = page.locator('td').filter({ has: page.locator('[data-pqc-row-review-status]') })
    const reasons = await cells.evaluateAll(nodes => nodes.map(cell =>
      cell.querySelector('[data-pqc-row-rejection-reason]')?.textContent))
    assert.deepEqual(reasons, [undefined, undefined, '驳回原因：请更正设备', '驳回原因：请核对检验数量'])
    const signatures = await page.locator('[data-pqc-row-review-signature]').allTextContents()
    assert.equal(signatures.length, 3)
    assert.match(signatures[0], /复核人员.*2026-11-12 23:59:58/s)
    assert.doesNotMatch(signatures[0], /2026-11-13 08:30:00/)
    for (const signature of signatures.slice(1)) assert.match(signature, /2026-11-13 08:30:00/)
    await page.locator('[data-pqc-row-review-signature] button').first().click()
    const dialog = page.getByRole('dialog', { name: '电子签名详情' })
    await dialog.waitFor({ state: 'visible', timeout: 5000 })
    assert.match(await dialog.innerText(), /实际完成时间\s*2026-11-12 23:59:58/)
    assert.match(await dialog.innerText(), /签署时间\s*2026-11-13 08:30:00/)
    await dialog.getByRole('button', { name: '关闭', exact: true }).last().click()
    assert.equal(await page.locator('[data-pqc-review-history-open]').count(), 0)
    assert.equal(await page.getByText('复核历史', { exact: true }).count(), 0)
    assert.deepEqual(requests, [])
    assert.deepEqual(errors, [])
  } finally { await browser.close() }
})
