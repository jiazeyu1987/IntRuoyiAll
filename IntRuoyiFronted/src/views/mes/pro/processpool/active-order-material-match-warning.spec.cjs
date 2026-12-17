const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { normalizeClass } = require('vue')
const { parse } = require('vue/compiler-sfc')

const source = fs.readFileSync(path.join(__dirname, 'components/ActiveOrderSubmissionDetailPanel.vue'), 'utf8')
const { descriptor } = parse(source)
const script = descriptor.scriptSetup.content
const helper = script.slice(script.indexOf('const inputMaterialCodeProps ='),
  script.indexOf('const productionMaterialListActualUsageByCode ='))
const inputMaterialCodeProps = new Function(ts.transpileModule(helper + '\nreturn inputMaterialCodeProps', {
  compilerOptions: { target: ts.ScriptTarget.ES2020 }
}).outputText)()

test('only the specific unmatched row gets a red code and a hover explanation', () => {
  const materialCode = 'A002.02.001.110010'
  const sourceMatchWarning = `冻结工艺输入物料 ${materialCode} 未匹配正式领料记录，请核对用料。`
  const unmatched = inputMaterialCodeProps({ materialCode, sourceMatchWarning })
  assert.equal(unmatched.code, materialCode)
  assert.equal(normalizeClass(unmatched.class), 'input-material-code--unmatched')
  assert.equal(unmatched.title, sourceMatchWarning)

  const matched = inputMaterialCodeProps({ materialCode })
  assert.equal(matched.code, materialCode)
  assert.equal(normalizeClass(matched.class), '')
  assert.equal(matched.title, undefined)
  assert.equal(normalizeClass(inputMaterialCodeProps(undefined).class), '')
})

test('summary and both process tables mark material codes in place, without a warning block', () => {
  const template = descriptor.template.content
  assert.doesNotMatch(template, /inputMaterialMatchWarnings|active-order-material-match-warnings/)
  assert.equal(template.match(/<MaterialCodeLink v-bind="inputMaterialCodeProps\(row\)"/g)?.length, 2)
  for (const side of ['left', 'right']) {
    assert.ok(template.includes(`<MaterialCodeLink v-bind="inputMaterialCodeProps(pair.${side})"`))
  }
  assert.match(source, /a\.input-material-code--unmatched,\s*span\.input-material-code--unmatched\s*\{\s*color: var\(--el-color-danger\)/)
})
