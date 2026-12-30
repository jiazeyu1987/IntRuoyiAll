const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const ts = require('typescript')
const { computed } = require('vue')
const { parse } = require('vue/compiler-sfc')

const signaturePagePath = path.resolve(process.cwd(), 'src/views/mes/pro/edhr/SignaturePage.vue')
const source = fs.readFileSync(signaturePagePath, 'utf8')
const { descriptor, errors } = parse(source, { filename: signaturePagePath })
assert.deepEqual(errors, [], 'The actual signature page must parse successfully.')
const script = descriptor.scriptSetup.content
const ast = ts.createSourceFile('SignaturePage.ts', script, ts.ScriptTarget.Latest, true)
const declarationNames = [
  'SIGNATURE_ACTION_LABELS', 'SIGNATURE_MODE_LABELS', 'SIGNATURE_TIME_MODE_LABELS',
  'signatureDefaultColumns', 'signatureQuickFilterDefinitions', 'formatSignatureAction',
  'formatSignatureMode', 'formatSignatureTimeMode', 'formatSnapshotValue',
  'listColumnFilterDefinitions0'
]
const declarations = declarationNames.map(name => {
  const statement = ast.statements.find(statement => ts.isVariableStatement(statement) &&
    statement.declarationList.declarations.some(declaration => declaration.name.getText(ast) === name))
  assert.ok(statement, `The actual page must define ${name}.`)
  return statement.getText(ast)
})
const context = vm.createContext({ computed })
vm.runInContext(ts.transpileModule(declarations.join('\n') +
  `\nglobalThis.page = { ${declarationNames.join(', ')} }`, {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText, context)
const page = context.page
const plain = value => JSON.parse(JSON.stringify(value))

function descendants(node) {
  return [node, ...(node.children || []).flatMap(descendants)]
}
function attribute(node, name) {
  return node.props?.find(prop => prop.type === 6 && prop.name === name)?.value?.content
}
function directive(node, name, argument) {
  return node.props?.find(prop => prop.type === 7 && prop.name === name &&
    (argument === undefined || prop.arg?.content === argument))?.exp?.content
}
function interpolations(node) {
  return descendants(node).filter(child => child.type === 5)
    .map(child => child.content.content.replace(/\s+/g, ' ').trim())
}
const nodes = descendants(descriptor.template.ast)
const columns = nodes.filter(node => node.tag === 'el-table-column')
const column = prop => {
  const found = columns.find(node => attribute(node, 'prop') === prop)
  assert.ok(found, `The signature list must contain the ${prop} column.`)
  return found
}
const evidence = columns.find(node => attribute(node, 'type') === 'expand')
assert.ok(evidence, 'Signature audit evidence must remain expandable.')
function evidenceExpression(label) {
  const item = descendants(evidence).find(node => node.tag === 'div' &&
    attribute(node, 'class')?.split(' ').includes('edhr-signature-evidence__item') &&
    descendants(node).some(child => child.type === 2 && child.content.trim() === label))
  assert.ok(item, `Expanded audit evidence must contain ${label}.`)
  const expressions = interpolations(item)
  assert.equal(expressions.length, 1, `${label} must have one displayed value.`)
  return expressions[0]
}

test('unified action filters and action results use the same Chinese business labels', () => {
  const expected = {
    FIELD_CHANGE: '字段变更', FORM_REVIEW: '表单复核', SUBMIT: '提交审批',
    RECORD_CHANGE_REQUEST: '变更申请', REVIEW_APPROVE: '审核签名', APPROVE: '最终批准', REJECT: '审批驳回', ARCHIVE_SEAL: '归档封存'
  }
  assert.deepEqual(plain(page.SIGNATURE_ACTION_LABELS), expected)
  const unified = nodes.find(node => node.tag === 'UnifiedListTemplate')
  assert.equal(directive(unified, 'bind', 'filter-definitions'), 'signatureQuickFilterDefinitions')
  assert.equal(directive(unified, 'bind', 'column-filter-definitions'), 'listColumnFilterDefinitions0')
  const filter = page.signatureQuickFilterDefinitions.find(filter => filter.key === 'actionType')
  assert.equal(filter.type, 'select')
  assert.equal(filter.queryParamKey, 'actionType')
  assert.deepEqual(plain(filter.options), Object.entries(expected).map(([value, label]) => ({ value, label })))
  const actionColumn = column('actionType')
  assert.equal(attribute(actionColumn, 'label'), '动作结果')
  assert.equal(page.signatureDefaultColumns.find(column => column.key === 'actionType').label, '动作结果')
  assert.deepEqual(interpolations(actionColumn), ['formatSignatureAction(row.actionType)'])
  const columnFilter = page.listColumnFilterDefinitions0.value.find(filter => filter.key === 'actionType')
  for (const [value, label] of Object.entries(expected)) {
    assert.equal(page.formatSignatureAction(value), label)
    assert.equal(columnFilter.getValue({ actionType: value }), label)
  }
  assert.throws(() => page.formatSignatureAction('UNKNOWN'), /未知签名动作/)
})

test('audit evidence preserves formal signing time, actual completion time and historical time evidence', () => {
  assert.ok(evidence.loc.source.includes('签名审计证据'))
  assert.equal(evidenceExpression('正式签名时间'), "formatSignatureSignedAt(row.signedAt) || '--'")
  assert.equal(evidenceExpression('实际完成时间'), "formatSignatureSignedAt(row.businessOccurredAt ?? row.signedAt) || '--'")
  assert.equal(evidenceExpression('历史显示时间证据'), "formatSignatureSignedAt(row.signatureDisplayAt) || '--'")
  assert.equal(evidenceExpression('时间审计哈希'), "row.selectedTimeAuditHash || '--'")
  assert.equal(attribute(column('signedAt'), 'label'), '签名时间')
  assert.deepEqual(interpolations(column('signedAt')), ["formatSignatureSignedAt( row.signedAt ) || '--'"])
  assert.ok(!columns.some(node => attribute(node, 'prop') === 'selectedTimeAuditHash'),
    'The audit hash must remain in expanded evidence instead of a primary table column.')
  assert.ok(!columns.some(node => ['时间审计Hash', '时间审计哈希'].includes(attribute(node, 'label'))))
  assert.ok(!page.signatureDefaultColumns.some(column => column.key === 'selectedTimeAuditHash'))
  assert.equal(page.formatSignatureTimeMode('SERVER_TIME'), '服务端时间')
  assert.equal(page.formatSignatureTimeMode('USER_SELECTED'), '历史手动时间（已停用）')
})

const snapshotFields = [
  { field: 'actorUsernameSnapshot', prop: 'actorUsernameSnapshot', label: '账号快照', value: 'signed-account', current: 'actorUsername' },
  { field: 'actorDeptNameSnapshot', prop: 'actorDeptPost', label: '部门快照', value: '签署时部门', current: 'actorDeptName' },
  { field: 'actorPostNamesSnapshot', prop: 'actorDeptPost', label: '岗位快照', value: '签署时岗位', current: 'actorPostNames' },
  { field: 'actorRoleNamesSnapshot', prop: 'actorRoleNamesSnapshot', label: '角色快照', value: '签署时角色', current: 'actorRoleNames' }
]

test('list and expanded personnel fields use only their signing snapshots', () => {
  for (const { field, prop, label, value, current } of snapshotFields) {
    const expression = `formatSnapshotValue(row.${field})`
    assert.ok(interpolations(column(prop)).includes(expression), `${field} must appear in its list column.`)
    assert.equal(evidenceExpression(label), expression)
    const fieldExpressions = interpolations(column(prop)).filter(item => item.includes(`row.${field}`))
    assert.deepEqual(fieldExpressions, [expression], `${field} must not use current personnel data when missing.`)
    context.row = { [field]: value, [current]: '当前人员资料' }
    assert.equal(vm.runInContext(expression, context), value)
    for (const missing of [undefined, null, '', '   ']) {
      context.row = { [field]: missing, [current]: '当前人员资料' }
      assert.equal(vm.runInContext(expression, context), '未记录', `${field} must expose missing historical data.`)
    }
  }
  assert.deepEqual(interpolations(column('actorDeptPost')), [
    'formatSnapshotValue(row.actorDeptNameSnapshot)', 'formatSnapshotValue(row.actorPostNamesSnapshot)'
  ])
})

test('the actual snapshot formatter distinguishes missing values from recorded values', () => {
  assert.equal(page.formatSnapshotValue(), '未记录')
  for (const missing of [undefined, null, '', ' ', '\t\r\n']) {
    assert.equal(page.formatSnapshotValue(missing), '未记录')
  }
  for (const [value, expected] of [['账号A', '账号A'], ['  生产部  ', '生产部'], ['岗位A, 岗位B', '岗位A, 岗位B'], [0, '0'], [42, '42']]) {
    assert.equal(page.formatSnapshotValue(value), expected)
  }
})

test('signature confirmation and loading, error and empty states remain explicit', () => {
  assert.deepEqual(plain(page.SIGNATURE_MODE_LABELS), { PASSWORD: '密码签名', PIN: 'PIN 码签名' })
  assert.equal(page.formatSignatureMode('PASSWORD'), '密码签名')
  assert.equal(page.formatSignatureMode('PIN'), 'PIN 码签名')
  assert.deepEqual(interpolations(column('signatureConfirm')), [
    'formatSignatureMode(row.signatureMode)', "row.passwordVerified ? '通过' : '失败'"
  ])
  const table = nodes.find(node => node.tag === 'el-table')
  assert.equal(attribute(table, 'empty-text'), '暂无签名记录')
  assert.equal(directive(table, 'loading'), 'loading')
  const alert = nodes.find(node => node.tag === 'el-alert')
  assert.equal(directive(alert, 'if'), 'loadError')
  assert.equal(directive(alert, 'bind', 'title'), 'loadError')
  assert.equal(attribute(alert, 'type'), 'error')
})
