import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { renderCurrentList, mountColumns, verifyProjectCodes } from './helpers/registration-certificate-current-list.cjs'

const source = name => readFileSync(new URL('../src/' + name, import.meta.url), 'utf8')
const index = source('views/dcc/registration-certificate/index/index.vue')
const api = source('api/dcc/registrationCertificate/index.ts')
const legacy = 'dcc.registrationCertificate.current.attributeModificationV2'
const current = 'dcc.registrationCertificate.current.listV3.'
const manager = 'dcc_registration_certificate_approver'
const deletion = 'dcc:registration-certificate:delete'
const row = (type, overrides = {}) => ({
  certificateId: '9223372036854775801', versionId: '9223372036854775802',
  status: 'CURRENT', factsJson: JSON.stringify({ certificateType: type }),
  expired: false, visualState: 'NONE', reminderColor: 'NORMAL',
  hasPendingChange: false, hasPendingRenewal: false, ...overrides
})

// The confirmed main-list layouts are independent of the implementation's column registry.
const business = {
  DOMESTIC: 'productName projectCode certificateNo classification effectiveDate expiryDate entrustedProduction',
  CE: 'productNameEn productName projectCode ceCertificateNo classification firstApprovalDate effectiveDate expiryDate entrustedProduction notifiedBodyCode',
  FDA: 'productNameEn productName submissionType kpNumber productCode classification approvalDate listingNumber listingDate customerHeld customerName factoryRegistrationStatus'
}
const mixed = ('certificateType status productNameEn productName projectCode submissionType certificateNo ' +
  'ceCertificateNo kpNumber productCode classification firstApprovalDate approvalDate effectiveDate expiryDate ' +
  'entrustedProduction notifiedBodyCode listingNumber listingDate customerHeld customerName factoryRegistrationStatus').split(' ')

test('each submitted type combination keeps its own columns, table key and final fixed actions', async () => {
  assert.match(index, /:table-key="CURRENT_TABLE_KEY"/)
  assert.match(index, /:data-user-table-key="CURRENT_TABLE_KEY"/)
  assert.match(index, /columns:\s*currentColumns,\s*tableKey:\s*CURRENT_TABLE_KEY[^}]*}\s*=\s*useCurrentListColumns\(appliedExportQuery\)/)
  assert.match(index, /:columns="currentColumns"/)
  assert.equal((index.match(/<UnifiedListTemplate\b/g) || []).length, 2)
  assert.doesNotMatch(index, /localStorage|sessionStorage|Date\.now|new\s+Date|router\.replace/)
  assert.match(api, /interface DccRegistrationCertificatePageItemVO \{[^}]*\bremark\?: string/)
  const tableKeys = new Set()
  for (let mask = 1; mask < 8; mask++) {
    const types = Object.keys(business).filter((_, i) => mask & (1 << i))
    const union = new Set(types.flatMap(type => business[type].split(' ')))
    const expected = types.length === 1
      ? [...union, 'status'] : mixed.filter(key => ['certificateType', 'status'].includes(key) || union.has(key))
    const extras = ['ownerCompanyName']
    if (types.some(type => type !== 'FDA')) extras.push('reminder')
    if (types.includes('DOMESTIC')) extras.push('firstObtainedDate')
    const { key, columns, config } = await renderCurrentList({ types: [...types].reverse() })
    assert.equal(key, current + types.join('-'))
    tableKeys.add(key)
    assert.deepEqual(config.map(c => c.key), [...expected, ...extras, 'actions'])
    assert.deepEqual(config.filter(c => c.visible).map(c => c.key), [...expected, 'actions'])
    assert.equal(columns[0].type, 'selection')
    assert.equal(columns[0].fixed, 'left')
    assert.deepEqual(columns.slice(1, -1).map(c => c.prop), expected)
    const action = config.at(-1)
    assert.equal(action.hideable, false)
    assert.equal(action.business, false)
    assert.equal(action.sortable, false)
    assert.equal(action.width, 270)
    assert.equal(columns.at(-1).label, '操作')
    assert.equal(columns.at(-1).fixed, 'right')
    assert.equal(columns.at(-1).width, '270')
  }
  assert.equal(tableKeys.size, 7)
  assert.equal((await renderCurrentList()).key, current + 'DOMESTIC-CE-FDA')
})

test('compact saved widths cannot crowd actions or restore retired columns', async () => {
  for (const [origin, width] of [[legacy, 145], [current + 'CE', 140], [current + 'CE', 322]]) {
    const saved = { columns: [
      { key: 'actions', visible: false, width },
      { key: 'classification', visible: false, width: 197 },
      { key: 'projectCode', visible: true, width: 218 },
      ...['remark', 'hasProjectCode', 'hasRegistrationFile'].map(key => ({ key, visible: true }))
    ] }
    const configs = new Map([[origin, structuredClone(saved)]])
    const config = await mountColumns(['CE'], configs)
    try {
      const result = await renderCurrentList({ config })
      assert.deepEqual(config.reads, origin === legacy ? [current + 'CE', legacy] : [current + 'CE'])
      assert.deepEqual(result.columns.slice(1, -1).map(c => c.prop),
        [...business.CE.split(' ').filter(key => key !== 'classification'), 'status'])
      assert.equal(result.columns.find(c => c.prop === 'projectCode').width, 218)
      assert.equal(result.columns.at(-1).fixed, 'right')
      assert.equal(result.columns.at(-1).width, width === 322 ? '322' : '270')
      await config.save()
      assert.equal(configs.get(current + 'CE').columns.at(-1).width, width === 322 ? 322 : 270)
      await config.reset()
      assert.equal(config.columns.value.at(-1).width, 270)
      assert.equal(config.columns.value.find(c => c.key === 'classification').visible, true)
      if (origin === legacy) assert.deepEqual(configs.get(legacy), saved)
    } finally { config.unmount() }
  }
})

test('project codes render from the returned business value only in applicable modes', verifyProjectCodes)

test('current status, reminder and row colour respect the server business day and preserve lifecycle state', async () => {
  const config = await mountColumns(['DOMESTIC', 'CE', 'FDA'], new Map())
  try {
    config.columns.value.find(c => c.key === 'reminder').visible = true
    const cases = [
      [row('CE', { expiryDate: '2000-01-01' }), '当前版本', 'success', '正常', 'success', ''],
      [row('CE', { expiryDate: '2999-01-01', visualState: 'EXPIRED', expired: true, reminderColor: 'BRIGHT' }),
        '已过期', 'danger', '已过期', 'danger', 'certificate-expired'],
      [row('CE', { status: 'PENDING_EFFECTIVE', visualState: 'CE_T_12', reminderColor: 'LIGHT' }),
        '待生效', 'warning', 'CE 到期前 12 个月', 'warning', 'certificate-reminder-light'],
      [row('DOMESTIC', { expiryDate: '2000-01-01', visualState: 'T_1', reminderColor: 'BRIGHT' }),
        '当前版本', 'success', '到期前 1 个月', 'danger', 'certificate-reminder-bright'],
      [row('FDA', { expiryDate: '2000-01-01' }), '当前版本', 'success', '', '', '']
    ]
    for (const [value, status, color, reminder, reminderColor, css] of cases) {
      const before = structuredClone(value)
      const badge = await renderCurrentList({ config, row: value, cell: 'status' })
      const notice = await renderCurrentList({ config, row: value, cell: 'reminder' })
      assert.equal(badge.html, '<div><span class="' + color + '">' + status + '</span></div>')
      assert.equal(badge.rowClass, css)
      assert.equal(notice.html, reminder
        ? '<div><span class="' + reminderColor + '">' + reminder + '</span></div>'
        : '<div><span></span></div>')
      assert.deepEqual(value, before)
    }
    assert.match(index, /tr\.certificate-expired\s*>\s*td\.el-table__cell\)[^{]*\{[^}]*background:[^}]*color:/)
  } finally { config.unmount() }
})

const panel = (value, roles = [], permissions = []) => renderCurrentList({ row: value, cell: 'actions', roles, permissions })
const labels = view => view.buttons.map(button => button.label)
test('row actions keep permissions, pending restrictions, version navigation and the original dialogs', async () => {
  const record = row('DOMESTIC')
  const adminManager = [manager, 'tenant_admin']
  const all = await panel(record, adminManager)
  assert.deepEqual(labels(all), ['修改', '详情', '延续', '变更', '删除'])
  assert.ok(all.buttons.every(button => !button.disabled))
  all.buttons.forEach(button => button.click())
  assert.equal(all.actions.selectedModifyId.value, record.certificateId)
  assert.equal(all.actions.showModifyDialog.value, true)
  assert.deepEqual(all.routes, [{
    path: '/mdm/registration-certificate/detail/' + record.certificateId, query: { versionId: record.versionId }
  }])
  assert.deepEqual(all.actions.selectedRenewalCertificate.value, record)
  assert.equal(all.actions.showRenewalDialog.value, true)
  assert.deepEqual(all.actions.selectedChangeCertificate.value, record)
  assert.equal(all.actions.showChangeDialog.value, true)
  assert.deepEqual(all.deletes, [record])
  for (const role of ['tenant_admin', 'super_admin']) {
    const admin = await panel(record, [role])
    const remove = admin.buttons.find(button => button.label === '删除')
    assert.equal(remove.disabled, false)
    remove.click()
    assert.deepEqual(admin.deletes, [record])
  }
  assert.deepEqual(labels(await panel(record, [manager], [deletion])), ['修改', '详情', '延续', '变更'])
  assert.deepEqual(labels(await panel(record, ['doc_control'], [deletion])), ['详情'])
  assert.deepEqual(labels(await panel(record, [], [deletion])), ['详情'])
  assert.deepEqual(labels(await panel(record, [], ['dcc:registration-certificate:renewal:upload'])), ['详情', '延续'])
  assert.deepEqual(labels(await panel(record, [], ['dcc:registration-certificate:change:submit'])), ['修改', '详情', '变更'])
  assert.deepEqual(labels(await panel(row('FDA'), [manager])), ['修改', '详情', '变更'])
  assert.deepEqual(labels(await panel(row('CE', { status: 'PENDING_EFFECTIVE' }), [manager])), ['详情'])
  const changing = await panel(row('CE', { hasPendingChange: true }), adminManager)
  assert.deepEqual(labels(changing), ['修改', '详情', '延续', '删除'])
  assert.deepEqual(changing.buttons.filter(b => b.disabled).map(b => b.label), ['修改', '删除'])
  const renewing = await panel(row('CE', { hasPendingRenewal: true }), adminManager)
  assert.deepEqual(renewing.buttons.filter(b => b.disabled).map(b => b.label), ['修改', '删除'])
  renewing.buttons.find(b => b.label === '延续').click()
  assert.equal(renewing.actions.showRenewalDialog.value, false)
  assert.equal(renewing.warnings.length, 1)
  assert.match(renewing.warnings[0], /请勿重复提交/)
  assert.match(index, /\.registration-certificate-row-actions--compact\s*\{[^}]*grid-auto-flow:\s*column;[^}]*grid-auto-columns:\s*minmax\(0,\s*1fr\)/)
})
