const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { parse, compileTemplate } = require('vue/compiler-sfc')

const filename = path.resolve(__dirname, '../../src/views/dcc/controlled-file/detail/index.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
const script = ts.createSourceFile('detail.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declaration = name => script.statements.find(node =>
  node.declarationList?.declarations.some(item => item.name.text === name)).getText(script)
function find(node, predicate) {
  if (predicate(node)) return node
  for (const child of node.children || []) {
    const result = find(child, predicate)
    if (result) return result
  }
}
const directive = (node, name) => node.props.find(prop => prop.type === 7 && prop.name === name)
const layout = find(descriptor.template.ast, node => node.type === 1 &&
  directive(node, 'if')?.exp?.content === 'useControlledDetailLayout')
const menu = find(layout, node => node.type === 1 && node.tag === 'el-dropdown-menu')
const entry = find(menu, node => node.type === 1 && node.tag === 'el-dropdown-item' &&
  directive(node, 'on')?.exp?.content === 'openObsoleteDialog')

test('controlled detail exposes obsolete in its More menu only when management and the existing action guard allow it', () => {
  assert.ok(entry, 'the project operation panel must have an obsolete entry in controlled detail')
  assert.equal(entry.children.find(node => node.type === 2)?.content, '作废申请')
  assert.equal(directive(entry, 'on').arg.content, 'click')
  const expression = directive(entry, 'if').exp.content
  for (const [management, allowed, locked, expected] of [
    [true, true, false, true], [false, true, false, false],
    [true, false, false, false], [true, true, true, false]
  ]) {
    const context = {
      computed: read => ({ get value() { return read() } }),
      showDetailManagementActions: management,
      fileChangesLocked: { value: locked }, dccObsoleteActionProjection: { value: { allowed } }
    }
    vm.runInNewContext(`${declaration('canSubmitObsoleteAction')}; result = (${expression.replace(/\bcanSubmitObsoleteAction\b/g, 'canSubmitObsoleteAction.value')})`, context)
    assert.equal(context.result, expected, JSON.stringify({ management, allowed, locked }))
  }
})

test('obsolete click rechecks the action guard before opening the existing application dialog', async () => {
  for (const allowed of [false, true]) {
    const warnings = []
    const context = {
      canSubmitObsoleteAction: { value: allowed }, obsoleteDialog: { visible: false },
      obsoleteActionLockDescription: { value: '当前文件已有作废申请' },
      message: { warning: message => warnings.push(message) }
    }
    vm.runInNewContext(`${declaration('openObsoleteDialog')}; open = openObsoleteDialog`, context)
    await context.open()
    assert.equal(context.obsoleteDialog.visible, allowed)
    assert.deepEqual(warnings, allowed ? [] : ['当前文件已有作废申请'])
  }
})

test('the menu opens the existing obsolete form and the complete detail template compiles', () => {
  const form = find(descriptor.template.ast, node => node.type === 1 && node.tag === 'DetailObsoleteApplication' &&
    directive(node, 'if')?.exp?.content === 'fileDetail')
  assert.equal(directive(form, 'model').exp.content, 'obsoleteDialog.visible')
  assert.equal(form.props.find(prop => prop.name === 'bind' && prop.arg?.content === 'allowed').exp.content,
    'canSubmitObsoleteAction')
  assert.deepEqual(compileTemplate({ source: descriptor.template.content, filename, id: 'obsolete-detail-entry' }).errors, [])
})
