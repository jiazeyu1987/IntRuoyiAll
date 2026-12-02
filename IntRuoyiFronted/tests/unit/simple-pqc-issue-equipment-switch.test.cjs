const test = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vue = require('vue')
const { compileTemplate, parse } = require('vue/compiler-sfc')
const ts = require('typescript')

test('both issue switches deliver the native checked value synchronously before row removal', () => {
  const filename = path.resolve(__dirname, '../../src/views/form-center/simple-pqc-parser/index.vue')
  const template = parse(fs.readFileSync(filename, 'utf8')).descriptor.template.content
  const inputs = template.match(/<input\b[^]*?\/>/g).filter(input => input.includes('toggleIssueEquipment'))
  assert.equal(inputs.length, 2)
  for (const source of inputs) {
    const result = compileTemplate({ source, filename, id: 'issue', compilerOptions: { expressionPlugins: ['typescript'] } })
    assert.deepEqual(result.errors, [])
    const js = ts.transpile(result.code, { module: ts.ModuleKind.CommonJS })
    const mod = {}
    Function('require', 'exports', js)(require, mod)
    const issue = {}
    let calls = 0
    const ctx = { issue, busy: false, published: false, needsEquipment: () => true,
      issueEquipment: x => x, toggleIssueEquipment: (row, required) => {
        assert.equal(row, issue)
        assert.equal(required, false)
        calls++
      } }
    const vnode = mod.render(ctx, [])
    assert.equal(vnode.type, 'input')
    assert.equal(vnode.props.checked, true)
    vnode.props.onChange({ target: { checked: false } })
    assert.equal(calls, 1)
    ctx.published = true
    assert.equal(mod.render(ctx, []).props.disabled, true)
  }
})
