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
  DOMESTIC: 'projectCode classification approvalDate effectiveDate expiryDate entrustedProduction productionMode',
  CE: 'projectCode classification firstApprovalDate effectiveDate expiryDate entrustedProduction notifiedBodyCode',
  FDA: 'projectCode submissionType productCode classification approvalDate listingNumber listingDate customerHeld customerName factoryRegistrationStatus'
}
const common = ['certificateType', 'status', 'productName', 'displayNumber', 'catalogProductCode']
const mixed = ('projectCode submissionType productCode classification firstApprovalDate approvalDate effectiveDate expiryDate ' +
  'entrustedProduction productionMode notifiedBodyCode listingNumber listingDate customerHeld customerName factoryRegistrationStatus').split(' ')

test('each submitted type combination keeps its own columns, table key and final fixed actions', async () => {
  assert.match(index, /:table-key="CURRENT_TABLE_KEY"/)
  assert.match(index, /:data-user-table-key="CURRENT_TABLE_KEY"/)
  assert.match(index, /columns:\s*currentColumns,\s*tableKey:\s*CURRENT_TABLE_KEY[^}]*}\s*=\s*useCurrentListColumns\(appliedExportQuery, canReadDirectory\.value\)/)
  assert.match(index, /:columns="currentColumns"/)
  assert.equal((index.match(/<UnifiedListTemplate\b/g) || []).length, 1)
  assert.doesNotMatch(index, /localStorage|sessionStorage|Date\.now|new\s+Date|router\.replace/)
  assert.match(api, /interface DccRegistrationCertificatePageItemVO \{[^}]*\bremark\?: string/)
  const tableKeys = new Set()
  for (let mask = 1; mask < 8; mask++) {
    const types = Object.keys(business).filter((_, i) => mask & (1 << i))
    const union = new Set(types.flatMap(type => business[type].split(' ')))
    const expected = [...common, ...mixed.filter(key => union.has(key))]
    const extras = ['ownerCompanyName']
    if (types.some(type => type !== 'FDA')) extras.push('reminder')
    if (types.includes('DOMESTIC')) extras.push('firstObtainedDate')
    const { key, columns, config } = await renderCurrentList({ types: [...types].reverse() })
    assert.equal(key, current + types.join('-'))
    tableKeys.add(key)
    assert.deepEqual(config.map(c => c.key), [...expected, ...extras, 'actions'])
    assert.deepEqual(config.filter(c => c.visible).map(c => c.key), [...expected, 'actions'])
    assert.equal(columns[0].width, '44')
    assert.equal(columns[0].fixed, 'left')
    assert.deepEqual(columns.slice(1, -1).map(c => c.prop), expected)
    const action = config.at(-1)
    assert.equal(action.hideable, false)
    assert.equal(action.business, false)
    assert.equal(action.sortable, false)
    assert.equal(action.width, 88)
    assert.equal(columns.at(-1).label, '操作')
    assert.equal(columns.at(-1).fixed, 'right')
    assert.equal(columns.at(-1).width, '88')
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
        [...common, ...business.CE.split(' ').filter(key => key !== 'classification')])
      assert.equal(result.columns.find(c => c.prop === 'projectCode').width, 218)
      assert.equal(result.columns.at(-1).fixed, 'right')
      assert.equal(result.columns.at(-1).width, '88')
      await config.save()
      assert.equal(configs.get(current + 'CE').columns.at(-1).width, 88)
      await config.reset()
      assert.equal(config.columns.value.at(-1).width, 88)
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
        : '<div><span>—</span></div>')
      assert.deepEqual(value, before)
    }
    assert.match(index, /tr\.certificate-expired\s*>\s*td\.el-table__cell\)[^{]*\{[^}]*background:[^}]*color:/)
  } finally { config.unmount() }
})

const panel = (value, roles = [], permissions = [], succeeded = true) =>
  renderCurrentList({ row: value, roles, permissions, cell: 'actions', succeeded })
const labels = view => view.buttons.map(b => b.label)
const change = 'dcc:registration-certificate:change:submit'
const renewal = 'dcc:registration-certificate:renewal:upload'

test('single modify action checks permissions, type, pending requests and selected version', async () => {
  const record = row('CE')
  for (const [roles, permissions] of [[[], [change]], [[], [renewal]], [['dcc_registration_certificate_upload'], []]]) {
    const view = await panel(record, roles, permissions)
    assert.deepEqual(labels(view), ['修改'])
    assert.equal(view.buttons[0].disabled, false)
    view.buttons[0].click()
    assert.equal(view.actions.showActions.value, true)
    assert.equal(view.actions.selectedRow.value.certificateId, record.certificateId)
    assert.equal(view.actions.selectedRow.value.versionId, record.versionId)
    assert.deepEqual(view.routes, [])
  }
  for (const view of [await panel(record),
    await panel(row('FDA'), [], [renewal]),
    await panel(row('DOMESTIC', { factsJson: '{"certificateType":"DOMESTIC","classification":"第一类"}' }), [], [renewal]),
    await panel(row('CE', { status: 'PENDING_EFFECTIVE' }), [], [change, renewal])]) {
    assert.deepEqual(labels(view), [])
  }
  const managerView = await panel(record, [manager], [deletion])
  assert.deepEqual(labels(managerView), ['修改'])
  assert.deepEqual(managerView.actions.actionsFor(record).filter(a => !a.disabled).map(a => a.key), ['void'])
  for (const [blocked, allowed] of [['change', 'renewal'], ['renewal', 'change']]) {
    const pending = { ...record, hasPendingChange: blocked === 'change', hasPendingRenewal: blocked === 'renewal' }
    const view = await panel(pending, [], [change, renewal])
    view.buttons[0].click()
    view.actions.enterAction(blocked)
    assert.deepEqual(view.routes, [])
    view.actions.enterAction(allowed)
    assert.deepEqual(view.routes, [{ path: '/mdm/registration-certificate/handling/' + record.certificateId,
      query: { versionId: record.versionId, catalogProductCode: undefined, action: allowed } }])
  }
  for (const [updates, succeeded] of [[{ hasPendingChange: true, hasPendingRenewal: true }, true], [{}, false]]) {
    const view = await panel({ ...record, ...updates }, [], [change, renewal], succeeded)
    assert.deepEqual(labels(view), ['修改'])
    assert.equal(view.buttons[0].disabled, true)
    view.buttons[0].click()
    assert.equal(view.actions.showActions.value, false)
  }
  assert.deepEqual(labels(await panel(row('FDA'), [], [change])), ['修改'])
  assert.equal((await panel(record, ['tenant_admin'])).actions.canDeleteRegistrationCertificate.value, true)
  assert.equal((await panel(record, [manager], [deletion])).actions.canDeleteRegistrationCertificate.value, false)
  assert.match(index, /v-if="canDeleteRegistrationCertificate"[\s\S]*?@click="handleDeleteCertificate\(\)"/)
})

test('modify reads only the selected catalog row and clears its code on an unbound row', async () => {
  const bound = row('DOMESTIC', { catalogProductCode: '0313140101', projectCode: 'IDI' })
  const { actions, buttons } = await panel(bound, [], [change])
  buttons[0].click()
  assert.equal(actions.selectedRow.value.catalogProductCode, '0313140101')
  actions.openModify({ ...bound, catalogProductCode: '0313140102' })
  assert.equal(actions.selectedRow.value.catalogProductCode, '0313140102')
  actions.openModify(row('FDA', { projectCode: 'IDI', productCode: 'DYB' }))
  assert.equal(actions.selectedRow.value.catalogProductCode, undefined)
  actions.openModify({ ...bound, hasPendingChange: true })
  assert.equal(actions.selectedRow.value.catalogProductCode, undefined)
  actions.openModify(bound)
  actions.enterAction('change')
  const page = source('views/dcc/registration-certificate/handling/HandlingPage.vue')
  assert.match(page, /<ModifyDialog\b[^>]*:catalog-product-code="route.query.catalogProductCode \? String\(route.query.catalogProductCode\) : undefined"/)
  assert.match(index, /catalogProductCode: row.catalogProductCode, action/)
})

test('ordinary row click saves context and routes the selected version without acting on controls', async () => {
  const record = row('DOMESTIC')
  const { actions, persists, routes } = await panel(record)
  const event = target => ({ target: { closest: selector => selector.split(',').includes(target) } })
  for (const target of ['button', 'a', 'input', 'label', '.el-checkbox', '.el-table__cell:first-child']) {
    actions.openRow(record, {}, event(target))
  }
  actions.openRow(record, { label: '操作' }, event('span'))
  assert.deepEqual(routes, [])
  assert.equal(persists.length, 0)
  actions.openRow(record, { label: '产品名称' }, event('span'))
  assert.equal(persists.length, 1)
  assert.deepEqual(routes, [{ path: '/mdm/registration-certificate/detail/' + record.certificateId,
    query: { versionId: record.versionId } }])
})
