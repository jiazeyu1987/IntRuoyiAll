const assert = require('node:assert/strict')
const { test } = require('node:test')
const fs = require('node:fs')
const path = require('node:path')
const { parse } = require('vue/compiler-sfc')
const ts = require('typescript')

const config = path.resolve(__dirname, '../../../config/electronic-signature')
const readJson = file => JSON.parse(fs.readFileSync(path.join(config, file), 'utf8'))
const entries = fs.readdirSync(path.join(config, 'actions')).filter(file => file.endsWith('.json'))
  .flatMap(file => readJson('actions/' + file))
const { forwardedSessions } = readJson('standard.json')
const files = new Set(entries.flatMap(row => row.ui.map(ref => ref.split('#')[0])))
const components = new Map()
const binding = (tag, name, directive = 'bind') => tag.props
  .find(prop => prop.name === directive && prop.arg?.content === name)?.exp?.content

// 退回整改由原员工签名，不能读当前登录组长的设置。只接受按本次事件读取的原员工设置。
// 密码与 PIN 交叉、失效设置和过期响应由 team-leader-return-correction-signature.test.mjs 实测。
const correctionEntry = 'views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue#submitCorrection'
function checkCorrectionSigner(prop, view) {
  assert.ok(ts.isPropertyAssignment(prop) && prop.initializer.getText() === 'correctionCredentialType',
    '业务页不能替换原员工签名方式')
  const load = view.definitions.get('loadProductionCorrectionCredentialType').getText()
  assert.match(load, /if \(!requiresOwnProductionReturnCorrection\(event\)\) return undefined/)
  assert.match(load, /const settings = await getProductionReportCorrectionSignatureSettings\(event\.id\)\s+if /)
  assert.match(load, /return settings\.credentialType\s*\}$/)
  const open = view.definitions.get('openCorrection').getText()
  assert.match(open, /const credentialType = await loadProductionCorrectionCredentialType\(current\)\s+if \(!isCurrent\(\)\) return\s+correctionCredentialType\.value = credentialType\s+await openProductionCorrection\(current,/)
}

function checkInputBindings(tag, ref, view) {
  const attrs = binding(tag, 'input-attrs')
  if (!attrs) return
  const source = ts.createSourceFile('dialog.ts', 'const attrs = ' + attrs, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
  const init = source.statements[0].declarationList.declarations[0].initializer
  assert.ok(ts.isObjectLiteralExpression(init), '须能逐项核对签名输入属性')
  for (const prop of init.properties) {
    assert.ok(prop.name && (ts.isIdentifier(prop.name) || ts.isStringLiteral(prop.name)), '签名属性名必须可核对')
    const key = prop.name.text.replaceAll('-', '').toLowerCase()
    if (key === 'credentialtype' && ref === correctionEntry) {
      checkCorrectionSigner(prop, view)
      continue
    }
    assert.ok(!['credentialtype', 'credentialonly', 'signature', 'modelvalue'].includes(key),
      '业务页不能替换签名方式、时间会话或凭据绑定 ' + prop.name.text)
  }
}

// Follow local helpers as well as the exact handler bound in the template. This is a
// static check: it cannot establish which branch a user can reach at run time.
function component(file) {
  if (components.has(file)) return components.get(file)
  const source = fs.readFileSync(path.resolve(__dirname, '../../src', file), 'utf8')
  const { descriptor, errors } = parse(source, { filename: file })
  assert.deepEqual(errors, [], file)
  const tags = []
  function walk(node) {
    if (node.tag) tags.push(node)
    node.children?.forEach(walk)
  }
  walk(descriptor.template.ast)
  const script = ts.createSourceFile(file, descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true, ts.ScriptKind.TS)
  const definitions = new Map()
  for (const stmt of script.statements) {
    if (ts.isFunctionDeclaration(stmt) && stmt.body) definitions.set(stmt.name.text, stmt.body)
    if (ts.isVariableStatement(stmt)) {
      for (const decl of stmt.declarationList.declarations) {
        if (decl.initializer && ts.isIdentifier(decl.name)) definitions.set(decl.name.text, decl.initializer)
      }
    }
  }
  function calls(handler) {
    const seen = new Set()
    const invoked = new Set()
    const emits = new Set()
    function visit(node) {
      if (ts.isCallExpression(node)) {
        const name = node.expression.getText(script)
        invoked.add(name)
        if (name === 'emit' && node.arguments.length && ts.isStringLiteral(node.arguments[0])) {
          emits.add(node.arguments[0].text)
        }
        if (definitions.has(name) && !seen.has(name)) {
          seen.add(name)
          visit(definitions.get(name))
        }
      }
      ts.forEachChild(node, visit)
    }
    assert.ok(definitions.has(handler), file + ' 缺少提交方法 ' + handler)
    visit(definitions.get(handler))
    return { invoked, emits }
  }
  const result = { tags, calls, definitions }
  components.set(file, result)
  return result
}

for (const file of files) {
  const view = component(file)
  for (const tag of view.tags.filter(t => t.tag === 'ElectronicSignatureDialog')) {
    const handler = binding(tag, 'confirm-action').match(/^(?:\(\)\s*=>\s*)?(\w+)/)[1]
    const session = binding(tag, 'signature')
    test('entry:' + file + ':' + handler, () => {
      const ref = file + '#' + handler
      assert.ok(entries.some(row => row.ui.includes(ref)), '未登记 ' + ref)
      assert.ok(binding(tag, 'credential', 'model') ||
        (binding(tag, 'credential') && binding(tag, 'update:credential', 'on')), '签名凭据须双向绑定')
      assert.notEqual(binding(tag, 'signing'), 'false', '签名流程被禁用')
      checkInputBindings(tag, ref, view)
      const target = forwardedSessions[file + '#' + session]
      let owner = view
      let fields = session
      let calls = view.calls(handler)
      if (target) {
        const [parent, prop] = target.split('#')
        owner = component(parent)
        fields = prop
        const receivers = owner.tags.filter(item => item.tag === path.basename(file, '.vue')
          && binding(item, 'signature-session') === fields)
        assert.equal(receivers.length, 1, '上层未向当前组件传递签名会话')
        const handlers = [...calls.emits].map(event => binding(receivers[0], event, 'on')).filter(Boolean)
        assert.equal(handlers.length, 1, '签名确认事件没有唯一的上层处理方法')
        calls = owner.calls(handlers[0])
      }
      assert.equal(owner.definitions.get(fields)?.getText(), 'createSignature()', '会话创建位置不符')
      assert.ok(calls.invoked.has(fields + '.capture'), '提交方法未读取本弹框的实际完成时间 ' + fields)
    })
  }
}

test('a business dialog cannot freeze a PIN/password selection or disable its time selector', () => {
  for (const attrs of ["{ credentialType: mode }", "{ 'credential-type': mode }", "{ credentialOnly: true }",
    "{ ...options }", "{ signature: otherSignature }", "{ modelValue: previous }"]) {
    const tag = { props: [{ name: 'bind', arg: { content: 'input-attrs' }, exp: { content: attrs } }] }
    assert.throws(() => checkInputBindings(tag), /业务页不能替换|签名属性名必须可核对/)
  }
})

test('退回整改不能指定固定方式、登录人方式或替换原员工签名设置来源', () => {
  const view = component(correctionEntry.split('#')[0])
  const tag = value => ({ props: [{ name: 'bind', arg: { content: 'input-attrs' },
    exp: { content: '{ credentialType: ' + value + ' }' } }] })
  for (const value of ["'PIN'", "'PASSWORD'", 'loginUserMode', "correctionCredentialType || 'PIN'"]) {
    assert.throws(() => checkInputBindings(tag(value), correctionEntry, view), /不能替换原员工签名方式/)
  }
  const definitions = new Map(view.definitions)
  definitions.set('loadProductionCorrectionCredentialType', { getText: () => 'async () => getSignatureSettings()' })
  assert.throws(() => checkInputBindings(tag('correctionCredentialType'), correctionEntry, { definitions }), assert.AssertionError)
  assert.throws(() => checkInputBindings(tag('correctionCredentialType'), 'other#submitCorrection', view), /业务页不能替换/)
})
