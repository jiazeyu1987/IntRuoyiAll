const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse, compileTemplate } = require('vue/compiler-sfc')
const read = (p) => fs.readFileSync('src/views/' + p, 'utf8')
function extract(source, name, next) {
  return source.slice(
    source.indexOf('function ' + name),
    source.indexOf(next, source.indexOf('function ' + name))
  )
}
function run(code, context) {
  vm.runInNewContext(
    ts.transpileModule(code, {
      compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
    }).outputText,
    context
  )
}
for (const parser of ['simple-common-parser', 'simple-pqc-parser']) {
  test(parser + ' preserves specific reasons and rejects whitespace', () => {
    const source = read('form-center/' + parser + '/index.vue')
    const errors = [],
      successes = []
    const ctx = {
      draft: { value: { finalInspectionNotApplicableReason: '产品规范规定只进行首巡检' } },
      message: { error: (x) => errors.push(x), success: (x) => successes.push(x) }
    }
    run(extract(source, 'confirmNoFinal()', 'async function editIssue'), ctx)
    ctx.confirmNoFinal()
    assert.equal(ctx.draft.value.finalInspectionNotApplicableReason, '产品规范规定只进行首巡检')
    assert.equal(successes.length, 1)
    ctx.draft.value.finalInspectionNotApplicableReason = '  '
    ctx.confirmNoFinal()
    assert.equal(errors.length, 1)
    assert.equal(successes.length, 1)
    assert.equal(ctx.draft.value.finalInspectionNotApplicableReason, '  ')
  })
}
test('equipment decisions honor explicit flags and sensory tool names', () => {
  const ctx = { exports: {} }
  run(read('form-center/parser/simplePqc.ts'), ctx)
  for (const [equipmentRequired, inspectionTool, expected] of [
    [false, '卡尺', false],
    [true, '目视', true],
    [undefined, '目视', false],
    [undefined, '卡尺', true]
  ]) {
    assert.equal(
      ctx.exports.needsEquipment({ equipmentRequired, inspectionTool, equipmentOptions: [] }),
      expected
    )
  }
  const source = read('mes/pro/processpool/RegulationItemsEditor.vue')
  assert.match(source, /v-if="needsEquipment\(row.item\)"/)
  assert.match(source, /needsEquipment\(row.item\) && !row.item.equipmentOptions.length/)
  const item = { equipmentRequired: false, inspectionTool: '卡尺', equipmentOptions: [] }
  const handler = { props: { disabled: false }, needsEquipment: ctx.exports.needsEquipment }
  run(extract(source, 'selectEquipment(', 'function removeItem'), handler)
  handler.selectEquipment(item, [3])
  assert.equal(item.equipmentOptions.length, 0)
})
test('selected version IDs render with draft distinction and copy failures are visible', async () => {
  const source = read('mes/pro/processpool/CommonRegulationPage.vue')
  const template = parse(source).descriptor.template.content
  assert.deepEqual(
    compileTemplate({ source: template, filename: 'CommonRegulationPage.vue', id: 'review' })
      .errors,
    []
  )
  assert.match(template, /loaded.lifecycleStatus === 'DRAFT' \? '草稿版本 ID' : '所选正式版本 ID'/)
  assert.match(template, /{{\s*loaded.publishedVersionId\s*}}/)
  for (const lifecycleStatus of ['PUBLISHED', 'RETIRED', 'DRAFT']) {
    const copied = [],
      errors = [],
      successes = []
    const ctx = {
      loaded: { value: { lifecycleStatus, publishedVersionId: 523 } },
      navigator: { clipboard: { writeText: async (x) => copied.push(x) } },
      ElMessage: { success: (x) => successes.push(x), error: (x) => errors.push(x) },
      errorMessage: (x) => x.message
    }
    run('async ' + extract(source, 'copyVersionId()', 'async function copyCode'), ctx)
    await ctx.copyVersionId()
    assert.deepEqual(copied, ['523'])
    ctx.navigator.clipboard.writeText = async () => {
      throw new Error('clipboard denied')
    }
    await ctx.copyVersionId()
    assert.match(errors[0], /clipboard denied/)
    ctx.navigator.clipboard = undefined
    await ctx.copyVersionId()
    assert.match(errors[1], /不支持剪贴板/)
    assert.equal(successes.length, 1)
  }
})
