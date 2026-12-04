// Isolated component and grouping tests with explicit fixtures, not real business E2E.
const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { createRequire } = require('node:module')
const ts = require('typescript')
const dir = path.resolve('src/views/mes/pro/feedback')
function load(name) {
  const code = ts.transpileModule(fs.readFileSync(path.join(dir, `${name}.ts`), 'utf8'), {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2020 }
  }).outputText
  const module = { exports: {} }
  new Function('module', 'exports', 'require', code)(module, module.exports, dep => load(dep.replace('./', '')))
  return module.exports
}
const { getPqcInspectionGroups: groups, getPqcGroupProcesses: scoped } = load('frontlinePqcGroups')
const { getPqcProcessProgress: progress } = load('frontlinePqcProgress')
const task = (group, type, status = 'PENDING') => ({
  inspectionGroupNo: group, inspectionRuleKey: type, inspectionType: type, taskStatus: status, roundNo: 1
})
const fixture = () => [{
  pqcTaskOptions: [task(1, 'FIRST', 'SUBMITTED'), task(1, 'PATROL'), task(2, 'FIRST'), task(2, 'PATROL')],
  inspectionTypeRules: [{ key: 'PATROL', required: true }],
  inspectionItems: [{ applicableInspectionTypes: ['FIRST', 'PATROL'] }]
}]
test('group progress and submitted evidence stay separate, including returns and cancelled historical submissions', () => {
  const processes = fixture()
  assert.deepEqual(groups(processes), [{ groupNo: 1, hasSubmission: true }, { groupNo: 2, hasSubmission: false }])
  assert.equal(progress(scoped(processes, 1), 'FIRST').submittedCount, 1)
  assert.equal(progress(scoped(processes, 2), 'FIRST').submittedCount, 0)
  assert.equal(scoped(processes, 2)[0].pqcTaskOptions.some(row => row.inspectionType === 'FINAL'), false)
  for (const evidence of [{ taskStatus: 'RETURNED' }, { submittedEventId: 13 }, { submittedContentHash: 'saved' }]) {
    const values = fixture()
    Object.assign(values[0].pqcTaskOptions[2], evidence)
    assert.equal(groups(values)[1].hasSubmission, true)
  }
  assert.deepEqual(scoped(processes, undefined)[0].pqcTaskOptions, [])
  assert.throws(() => groups([{ pqcTaskOptions: [{ inspectionGroupNo: undefined }] }]), /分组编号/)
})

test('group tabs add, switch, delete pending tabs and disable deletion after submission', async () => {
  const compiler = createRequire(require.resolve('vue/package.json'))('@vue/compiler-sfc')
  const esbuild = createRequire(require.resolve('vite'))('esbuild')
  const css = []
  const bundle = await esbuild.build({
    stdin: { contents: `import {createApp,h,reactive} from 'vue';import Tabs from './FrontlinePqcGroupTabs.vue';
      const state=reactive({groups:[{groupNo:1,hasSubmission:true},{groupNo:2,hasSubmission:false}],selectedGroupNo:1,disabled:false});
      window.groupState=state;window.groupEvents=[];
      createApp({setup:()=>()=>h(Tabs,{...state,
        onSelect:n=>{state.selectedGroupNo=n;window.groupEvents.push(['select',n])},
        onCreate:()=>{state.groups.push({groupNo:3,hasSubmission:false});window.groupEvents.push(['create'])},
        onDelete:n=>{state.groups=state.groups.filter(g=>g.groupNo!==n);window.groupEvents.push(['delete',n])}
      })}).mount('#app');`, resolveDir: dir, loader: 'ts' },
    bundle: true, write: false, format: 'iife',
    define: { 'process.env.NODE_ENV': '"test"', __VUE_OPTIONS_API__: 'true', __VUE_PROD_DEVTOOLS__: 'false', __VUE_PROD_HYDRATION_MISMATCH_DETAILS__: 'false' },
    plugins: [{ name: 'vue', setup(build) { build.onLoad({ filter: /\.vue$/ }, ({ path: filename }) => {
      const parsed = compiler.parse(fs.readFileSync(filename, 'utf8'), { filename })
      assert.deepEqual(parsed.errors, [])
      const script = compiler.compileScript(parsed.descriptor, { id: 'groups-test', inlineTemplate: true })
      parsed.descriptor.styles.forEach(style => css.push(require('sass').compileString(style.content).css))
      return { contents: script.content, loader: 'ts', resolveDir: dir }
    }) } }]
  })
  const browser = await require('playwright').chromium.launch({ headless: true })
  try {
    const page = await browser.newPage({ viewport: { width: 780, height: 260 } })
    const errors = []; page.on('pageerror', error => errors.push(error.message))
    await page.setContent(`<style>:root{--frontline-line:#cbd6ce;--frontline-ink:#111a15;--frontline-dark:#24322b}*{box-sizing:border-box}body{margin:0}${css.join('\n')}</style><div id="app"></div>`)
    await page.addScriptTag({ content: bundle.outputFiles[0].text })
    assert.equal(await page.getByRole('button', { name: '删除第 1 组', exact: true }).isDisabled(), true)
    await page.getByRole('tab', { name: '第 2 组' }).click()
    assert.equal(await page.getByRole('tab', { name: '第 2 组' }).getAttribute('aria-selected'), 'true')
    await page.getByRole('button', { name: '新增检验组' }).click()
    await page.getByRole('tab', { name: '第 3 组' }).waitFor()
    await page.getByRole('button', { name: '删除第 2 组', exact: true }).click()
    assert.equal(await page.getByRole('tab', { name: '第 2 组' }).count(), 0)
    await page.evaluate(() => { window.groupState.groups[1].hasSubmission = true })
    await page.waitForFunction(() => document.querySelector('[aria-label="删除第 3 组"]').disabled)
    await page.setViewportSize({ width: 390, height: 260 })
    await page.evaluate(() => { window.groupState.groups = Array.from({ length: 30 }, (_, i) => ({ groupNo: i + 1, hasSubmission: i === 0 })) })
    await page.getByRole('tab', { name: '第 30 组' }).waitFor()
    assert.equal(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth), true)
    assert.equal(await page.getByRole('button', { name: '新增检验组' }).isVisible(), true)
    assert.deepEqual(errors, [])
  } finally { await browser.close() }
})
