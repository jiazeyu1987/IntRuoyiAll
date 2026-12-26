const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')
const { webcrypto } = require('node:crypto')
const loadUuid = require('../helpers/load-secure-uuid.cjs')
const root = path.resolve(__dirname, '../../src')
const read = name => fs.readFileSync(path.join(root, name), 'utf8')
const transpile = source => ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
const certificateRoot = 'views/dcc/registration-certificate/'

function setupModify(crypto = { getRandomValues: bytes => webcrypto.getRandomValues(bytes) }) {
  const callbacks = []
  const sent = []
  const uuid = loadUuid(crypto)
  const submission = { exports: {}, require: () => uuid }
  vm.runInNewContext(transpile(read(certificateRoot + 'shared/submissionKey.ts')), submission)
  const facts = {}
  new Function('exports', transpile(read(certificateRoot + 'shared/facts.ts')))(facts)
  const state = {
    ...facts, ...require('../../src/views/dcc/registration-certificate/shared/systemProjects.ts'),
    checkPermi: ids => ids.includes('dcc:registration-certificate:change:submit'), checkRole: roles => roles.includes('tenant_admin'),
    trackDraft: () => {}, FormData, request: { post: async ({ url, data, headers }) => {
      sent.push([url, JSON.parse(data.get('input')), headers['Idempotency-Key']])
      return {}
    } },
    exports: {}, crypto, Error, createSubmissionKey: submission.exports.createSubmissionKey,
    ref: value => ({ value }), computed: fn => ({ get value() { return typeof fn === 'function' ? fn() : fn.get() }, set value(v) { fn.set(v) } }),
    watch: (source, callback) => { if (typeof source === 'function' && source() === true) callbacks.push(callback) },
    defineProps: () => ({ modelValue: true, certificateId: 71 }), defineEmits: () => () => {},
    parseFacts: JSON.parse, useMessage: () => ({ success() {} }),
    getRegistrationCertificateDetail: async () => ({ certificateId: 71, status: 'CURRENT', versionId: 13, snapshotId: 22, rowVersion: 8, productName: '测试注册证', ownerCompanyId: 8, ownerCompanyName: '公司', factsJson: JSON.stringify({ certificateType: 'DOMESTIC', classification: '第二类', certificateNo: 'CN-71', firstObtainedDate: '2024-01-01', approvalDate: '2024-01-01', effectiveDate: '2024-01-01', expiryDate: '2028-12-31', ownProduct: false, projectCode: 'CN02R', projectCodeIds: [13] }) }),
    getAttributeCompanies: async () => [], getAttributeProjects: async () => [{id:13,projectCode:'PR13'}],
    getApprovedMaterials: async () => [],
    submitCertificateAttributes: async (...args) => sent.push(args)
  }
  let script = read(certificateRoot + 'modify/ModifyDialog.vue').match(/<script setup lang="ts">([\s\S]*?)<\/script>/)[1].replace(/^import\s+[\s\S]*?\s+from\s+['"][^'"]+['"]\s*$/gm, '')
  script += '\nObject.assign(globalThis, { loading, detail, snapshotChanges, reason, error, saving, submit })'
  vm.createContext(state)
  vm.runInContext(transpile(script), state)
  assert.equal(callbacks.length, 1, 'expected one modelValue listener for opening the dialog')
  return { state, sent, open: callbacks[0] }
}

test('修改弹窗在无 randomUUID 的 HTTP 环境打开、关闭重开并提交', async () => {
  const { state, sent, open } = setupModify()
  await open(true)
  assert.equal(state.loading.value, false)
  assert.equal(state.detail.value.certificateId, 71)
  await open(false)
  await open(true)
  assert.equal(state.loading.value, false)
  assert.equal(state.detail.value.certificateId, 71)
  state.snapshotChanges.value.productName = '修订产品名称'
  state.reason.value = '修正项目属性'
  await state.submit()
  assert.equal(sent.length, 1)
  assert.match(sent[0][2], /^DCC-REG-CERT-MODIFY-[0-9a-f-]{36}$/)
})

test('安全随机数不可用时明确报错且不提交，不影响读取业务字段', async () => {
  const { state, sent, open } = setupModify({})
  await open(true)
  assert.equal(state.loading.value, false)
  assert.equal(state.detail.value.certificateId, 71)
  state.snapshotChanges.value.productName = '修订产品名称'
  state.reason.value = '修正属性'
  await state.submit()
  assert.match(state.error.value, /不支持安全随机数/)
  assert.equal(state.saving.value, false)
  assert.equal(sent.length, 0)
})

test('详情读取失败会显示错误并结束加载', async () => {
  const { state, open } = setupModify()
  state.getRegistrationCertificateDetail = async () => { throw new Error('无读取权限') }
  await open(true)
  assert.equal(state.loading.value, false)
  assert.equal(state.detail.value, undefined)
  assert.equal(state.error.value, '无读取权限')
})

test('共用流程节点按实际申请类型展示，访问流程保持原标签', () => {
  const context = { exports: {}, require: () => ({ resolveDccTimelineActivityName: (_, name) => name }) }
  vm.runInNewContext(transpile(read('views/bpm/processInstance/detail/display-name.ts')), context)
  const resolve = context.exports.resolveProcessNodeDisplayName
  const expected = { UPLOAD_CERTIFICATE: '注册证上传审批', CHANGE_CERTIFICATE: '注册证变更审批', RENEWAL_CERTIFICATE: '注册证延续审批', MODIFY_CERTIFICATE_ATTRIBUTES: '注册证属性修改审批', DOWNLOAD_FILE: '注册证下载审批', VIEW_OLD_CERTIFICATE: '旧注册证查看审批' }
  for (const [operation, label] of Object.entries(expected)) assert.equal(resolve('REG_CERT_ACCESS_APPROVAL', 'Registration certificate access approval', operation), label)
  assert.equal(resolve('REG_CERT_ACCESS_APPROVAL', '', undefined), '注册证访问审批')
  assert.equal(resolve('OTHER_NODE', '其他节点', 'UPLOAD_CERTIFICATE'), '其他节点')
})

function readMaterialLabels(file) {
  if (file === 'approval/RequestDetailPanel.vue' || file === 'modify/ModifyMaterials.vue') {
    // 已批准的文件沿用原证类别，不能随尚未提交的新 FDA 类型改名。
    assert.match(read(certificateRoot + file), file === 'modify/ModifyMaterials.vue'
      ? /certificateMaterialLabel\(original, row\.fileKind\)/
      : /certificateMaterialLabel\(facts, row\.fileKind\)/)
    const facts = {}
    new Function('exports', transpile(read(certificateRoot + 'shared/facts.ts')))(facts)
    return { labels: new Proxy({}, {get: (_, kind) => facts.certificateMaterialLabel(undefined, kind)}) }
  }
  const declaration = read(certificateRoot + file).match(/const fileLabels[^=]*=\s*\{[^}]*\}/)[0]
  const state = {}
  vm.runInNewContext(transpile(declaration + ';globalThis.labels=fileLabels'), state)
  return state
}

test('CE合同与报价在审批及变更材料列表均使用中文名称', () => {
  for (const file of ['approval/RequestDetailPanel.vue', 'change/ChangeDialog.vue', 'modify/ModifyMaterials.vue']) {
    const state = readMaterialLabels(file)
    assert.equal(state.labels.CE_RENEWAL_CONTRACT, 'CE延续合同')
    assert.equal(state.labels.CE_RENEWAL_QUOTATION, 'CE延续报价')
  }
})

test('国内产品名称沿用产品中文名称标签', () => {
  const context = { exports: {} }
  vm.runInNewContext(transpile(read(certificateRoot + 'shared/facts.ts')), context)
  assert.equal(context.exports.factLabels.productName, '产品中文名称')
})


test('流程变量按上传业务与访问业务各自契约读取，缺operation不冒充上传', () => {
  const source = read('views/bpm/processInstance/detail/index.vue')
  const declaration = source.slice(source.indexOf('const registrationRequestOperation = computed'), source.indexOf('const registrationRequestId = computed'))
  const state = { processDefinition: { value: { key: 'dcc-registration-certificate-access' } }, processInstance: { value: { formVariables: {} } }, computed: getter => ({ get value() { return getter() } }) }
  vm.runInNewContext(transpile(declaration + ';globalThis.operation=registrationRequestOperation'), state)
  for (const operation of ['UPLOAD_CERTIFICATE', 'CHANGE_CERTIFICATE', 'RENEWAL_CERTIFICATE', 'MODIFY_CERTIFICATE_ATTRIBUTES']) {
    state.processInstance.value.formVariables = { requestType: 'UPLOAD_CERTIFICATE', requestOperation: operation }
    assert.equal(state.operation.value, operation)
  }
  for (const requestType of ['VIEW_OLD_CERTIFICATE', 'DOWNLOAD_FILE']) {
    state.processInstance.value.formVariables = { requestType }
    assert.equal(state.operation.value, requestType)
  }
  state.processInstance.value.formVariables = { requestType: 'UPLOAD_CERTIFICATE' }
  assert.equal(state.operation.value, undefined)
  state.processInstance.value.formVariables.requestOperation = 'UPLOAD_CERTIFICATE'
  state.processDefinition.value.key = 'unrelated-workflow'
  assert.equal(state.operation.value, undefined)
})

test('新建、变更和延续回填的材料类别在申请与变更表单均有对应名称', () => {
  const expected = {
    CE_PRODUCT_LIST_PROOF: 'CE证书附件 · 产品清单证明信',
    DOMESTIC_MODEL_SPECIFICATION: '型号规格表',
    DOMESTIC_TECHNICAL_REQUIREMENTS: '技术要求',
    DOMESTIC_INSTRUCTIONS: '说明书',
    DOMESTIC_OTHER_FILE: '其他',
    CHANGE_MODEL_SPECIFICATION: '型号规格变更对比表',
    CHANGE_TECHNICAL_REQUIREMENTS: '技术要求变更对比表',
    CHANGE_OTHER_FILE: '其他',
    FDA_SE_LETTER: 'Substantially Equivalent (SE) Letter',
    FDA_INDICATIONS_FOR_USE: 'Indications for Use'
  }
  for (const file of ['approval/RequestDetailPanel.vue', 'change/ChangeDialog.vue', 'modify/ModifyMaterials.vue']) {
    const state = readMaterialLabels(file)
    for (const [kind, label] of Object.entries(expected)) {
      assert.equal(state.labels[kind], label, file + ' ' + kind)
    }
  }
})
