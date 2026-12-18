const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const ts = require('typescript')

const page = fs.readFileSync(path.resolve(__dirname, '../../src/views/approval-center/index.vue'), 'utf8')
const script = page.split('<script lang="ts" setup>')[1].split('</script>')[0]
const ast = ts.createSourceFile('page.ts', script, ts.ScriptTarget.Latest, true)
const names = new Set(['isRegistrationCertificateTask', 'resolveSourceModuleLabel',
  'resolveSourceTaskTypeLabel', 'resolveVisibleBusinessContextTags', 'resolveBusinessContextTagLabel',
  'resolveDccKeyFields', 'APPROVAL_STATUS_LABELS'])
const statements = ast.statements.filter(node => ts.isVariableStatement(node)
  && node.declarationList.declarations.some(d => names.has(d.name.getText(ast))))
assert.equal(statements.length, names.size)
const compiled = ts.transpileModule(statements.map(node => node.getText(ast)).join('\n'), {
  compilerOptions: { target: ts.ScriptTarget.ES2020 }
}).outputText
const helpers = vm.runInNewContext(`${compiled}\n({${[...names].join(',')}})`, {
  resolveModuleName: () => '文控审批', resolveBusinessTitleLabel: row => row.businessTitle,
  isBusinessContextTagVisible: tag => Boolean(tag.trim()), resolveNodeNameLabel: row => row.currentNodeName,
  resolveBusinessIdentifierValueLabel: () => '172', findDccContextTagValue: () => '--',
  normalizeApprovalDisplayText: text => String(text || '').trim(),
  resolveBusinessContextValueLabel: value => value, EMPTY_APPROVAL_DISPLAY: '--'
})
const row = { moduleCode: 'DCC', sourceTaskType: 'DCC_REGISTRATION_CERTIFICATE_REQUEST',
  businessTitle: '注册证属性修改审批', currentNodeName: '注册部经理审批',
  businessContextTags: ['产品：Catheter', '所属公司名称：Test Medical Ltd', '分类：III', ''] }

test('registration source and summary identify the business and preserve submitted English names', () => {
  assert.equal(helpers.resolveSourceModuleLabel(row), '注册证审批')
  assert.equal(helpers.resolveSourceTaskTypeLabel(row), '注册证属性修改审批')
  const tags = helpers.resolveVisibleBusinessContextTags(row)
  assert.equal(tags.length, 3)
  assert.equal(tags.map(tag => helpers.resolveBusinessContextTagLabel(tag, row)).join(';'),
    '产品：Catheter;所属公司名称：Test Medical Ltd;分类：III')
})

test('registration requests never display an internal request ID as a file number', () => {
  assert.deepEqual(JSON.parse(JSON.stringify(helpers.resolveDccKeyFields(row))),
    [{ label: '当前审批节点', value: '注册部经理审批' }])
  assert.equal(helpers.APPROVAL_STATUS_LABELS.BPM_BOUND, '审批中')
  assert.equal(helpers.resolveSourceModuleLabel({ moduleCode: 'DCC', sourceTaskType: 'DCC_TASK' }), '文控审批')
})
