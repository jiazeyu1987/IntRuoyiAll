const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileTemplate, compileScript } = require('vue/compiler-sfc')
const transpile = source => ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
function load(file) {
  const out = {}
  new Function('exports', 'require', transpile(fs.readFileSync(file, 'utf8')))(out, id => load(id.startsWith('@/') ? 'src/' + id.slice(2) + '.ts' : path.join(path.dirname(file), id + '.ts')))
  return out
}
const { formatListCertificateType } = load('src/views/dcc/registration-certificate/shared/listDisplay.ts')
const source = fs.readFileSync('src/views/dcc/registration-certificate/index/index.vue', 'utf8')
const { formatRegistrationCertificateDate } = load('src/views/dcc/registration-certificate/shared/state.ts')
const { parseFacts, isFiling } = load('src/views/dcc/registration-certificate/shared/facts.ts')

test('项目代码区分明确选择无、历史空值和真实项目', () => {
  const { cellValue } = load('src/views/dcc/registration-certificate/index/listModel.ts')
  for (const certificateType of ['DOMESTIC', 'CE', 'FDA']) {
    const display = (values, projectCode) => cellValue({
      factsJson: JSON.stringify({ certificateType, ...values }), projectCode
    }, 'projectCode')
    assert.equal(display({ projectCodeIds: [] }), '')
    assert.equal(display({ noProjectCode: true, projectCodeIds: [] }), '无')
    assert.equal(display({ noProjectCode: true, projectCodeIds: [1] }), '')
    assert.equal(display({ projectCodeIds: [1, 2] }, 'P1、P2'), 'P1、P2')
  }
})

test('the current list leaves old index access to the existing backend and routes by the selected version', () => {
  assert.doesNotMatch(source, /registration-certificate-old-index|label="老证"/)
  assert.match(source, /openDetail\(row\.certificateId, row\.versionId\)/)
  assert.match(source, /versionId: String\(versionId\)/)
})
const legacyOrder = ['certificateType', 'certificateNo', 'productName', 'ownerCompanyName', 'status', 'expiryDate', 'reminder', 'classification', 'projectCode', 'hasProjectCode', 'versionNo', 'approvalDate', 'effectiveDate', 'hasRegistrationFile', 'remark', 'actions']
const order = [
  'certificateType', 'certificateStatus', 'productName', 'displayNumber', 'catalogProductCode', 'projectCode',
  'submissionType', 'productCode', 'classification', 'firstApprovalDate',
  'approvalDate', 'effectiveDate', 'expiryDate', 'entrustedProduction', 'productionMode', 'notifiedBodyCode',
  'listingNumber', 'listingDate', 'customerHeld', 'customerName', 'factoryRegistrationStatus', 'actions'
]
const legacyKey = 'dcc.registrationCertificate.current.attributeModificationV2'
const allTypesKey = 'dcc.registrationCertificate.current.listV3.DOMESTIC-CE-FDA'

async function mountColumns(configs, reads) {
  const columns = {}
  const api = {
    getUserTableColumnConfig: async key => {
      reads.push(key)
      return structuredClone(configs.get(key))
    },
    saveUserTableColumnConfig: async body => configs.set(body.tableKey, structuredClone(body))
  }
  const dir = 'src/views/dcc/registration-certificate/index/'
  new Function('exports', 'require', transpile(fs.readFileSync(dir + 'useCurrentListColumns.ts', 'utf8')))(columns, id => {
    if (id === 'vue') return vue
    if (id === '@/api/system/userTableColumnConfig') return api
    if (id === './listModel') return load(dir + 'listModel.ts')
    throw new Error('Unexpected dependency: ' + id)
  })
  let state
  const renderer = vue.createRenderer({ createElement: () => ({}), insert() {}, remove() {}, parentNode: () => null, nextSibling: () => null })
  const app = renderer.createApp({ setup() {
    state = columns.useCurrentListColumns(vue.ref({ combinedFilters: {} }))
    return () => vue.h('div')
  } })
  app.mount({})
  await new Promise(resolve => setImmediate(resolve))
  return { state, unmount: () => app.unmount() }
}

// Render the actual v-for and fixed action column, without invoking row slots on an empty page.
async function renderedColumns(currentColumns) {
  const markup = source.match(/<el-table\s[\s\S]*?(<el-table-column\b[\s\S]*?)<\/el-table>/)
  assert.ok(markup, 'current table must exist')
  const { ElTag, ElPopover, ElButton, ElCheckbox, ElDropdown, ElDropdownItem, ElDropdownMenu } = require('element-plus')
  const headers = []
  const app = vue.createSSRApp({
    components: { ElTag, ElPopover, ElButton, ElCheckbox, ElDropdown, ElDropdownItem, ElDropdownMenu, Icon: () => null },
    setup: () => ({
      currentColumns,
      sortColumnAttrs: column => ({ sortable: column.sortable }),
      isCurrentColumnVisible: key => currentColumns.some(column => column.key === key && column.visible),
      getCurrentColumnWidthString: key => String(currentColumns.find(column => column.key === key).width)
    }),
    render: vue.compile('<div>' + markup[1] + '</div>')
  })
  app.component('el-table-column', props => {
    headers.push({ ...props })
    return vue.h('th', props.label)
  })
  await require('vue/server-renderer').renderToString(app)
  assert.equal(headers[0].fixed, 'left')
  assert.match(source, /selectedVersionIds\.has\(String\(row.versionId\)\)/)
  assert.equal(headers.at(-1).fixed, 'right')
  assert.equal(headers.at(-1).label, '操作')
  return headers.slice(1).map(column => column.fixed === 'right' ? { ...column, prop: 'actions' } : column)
}

test('list uses only saved type and existing labels, including missing historical facts', () => {
  for (const [value, label] of [['DOMESTIC', '国内'], ['FDA', 'FDA'], ['CE', 'CE']]) {
    assert.equal(formatListCertificateType(JSON.stringify({ certificateType: value, classification: 'unrelated', certificateNo: 'CE-FDA' })), label)
  }
  for (const facts of [undefined, null, '', '{}', 'null', '{"certificateType":null}', '{"classification":"FDA","certificateNo":"CE"}']) assert.equal(formatListCertificateType(facts), '—')
  assert.throws(() => formatListCertificateType('{bad json'))
})
test('headers and settings share required order, preserve table key, and compile', async () => {
  const reads = []
  const view = await mountColumns(new Map(), reads)
  try {
    const definitions = view.state.columns.value
    const headers = await renderedColumns(definitions)
    assert.deepEqual(headers.map(column => column.prop), order)
    assert.deepEqual(definitions.filter(column => column.visible).map(column => column.key), order)
    assert.deepEqual(headers.map(column => column.label), definitions.filter(column => column.visible).map(column => column.label))
    assert.deepEqual(definitions.filter(column => !column.visible).map(column => column.key),
      ['ownerCompanyName', 'reminder', 'firstObtainedDate'])
    assert.equal(view.state.tableKey.value, allTypesKey)
    assert.deepEqual(reads, [allTypesKey, legacyKey])
    assert.match(source, /<UnifiedListTemplate\s[^>]*:table-key="CURRENT_TABLE_KEY"[^>]*:columns="currentColumns"/)
    assert.match(source, /:data-user-table-key="CURRENT_TABLE_KEY"/)
    assert.match(source, /tableKey: CURRENT_TABLE_KEY[\s\S]*?= useCurrentListColumns\(appliedExportQuery, canReadDirectory.value\)/)
  } finally { view.unmount() }
  const descriptor = parse(source).descriptor
  const script = compileScript(descriptor, { id: 'certificate-list' })
  assert.deepEqual(compileTemplate({ id: 'certificate-list', source: descriptor.template.content, compilerOptions: { bindingMetadata: script.bindings } }).errors, [])
})
test('old visibility and widths survive; new type defaults visible and persists changes', async () => {
  const saved = legacyOrder.filter(key => key !== 'certificateType').map(key => ({
    key, visible: key !== 'classification', width: key === 'certificateNo' ? 235 : 145
  }))
  const configs = new Map([[legacyKey, { columns: structuredClone(saved) }]])
  const reads = []
  let view = await mountColumns(configs, reads)
  const column = key => view.state.columns.value.find(item => item.key === key)
  try {
    assert.equal(column('certificateType').visible, true)
    assert.equal(column('classification').visible, false)
    assert.equal(column('displayNumber').width, 235)
    const headers = await renderedColumns(view.state.columns.value)
    assert.equal(headers.find(item => item.prop === 'displayNumber').width, 235)
    assert.deepEqual(headers.map(item => item.prop),
      [...order.filter(key => !['classification', 'actions'].includes(key)), 'ownerCompanyName', 'reminder', 'actions'])
    column('certificateType').visible = false
    column('certificateType').width = 155
    await view.state.save()
    assert.equal(configs.get(allTypesKey).columns.find(c => c.key === 'certificateType').visible, false)
    view.unmount()
    view = await mountColumns(configs, reads)
    assert.deepEqual(reads, [allTypesKey, legacyKey, allTypesKey])
    assert.equal(column('certificateType').visible, false)
    assert.equal(column('certificateType').width, 155)
    column('certificateType').visible = true
    await view.state.save()
    assert.equal(configs.get(allTypesKey).columns.find(c => c.key === 'certificateType').visible, true)
    assert.deepEqual(configs.get(legacyKey).columns, saved)
  } finally { view.unmount() }

  // A different user may have already hidden the type in V2, before any V3 preferences exist.
  const hiddenType = { key: 'certificateType', visible: false, width: 155 }
  const oldColumns = [...saved, hiddenType]
  const oldOnly = new Map([[legacyKey, { columns: structuredClone(oldColumns) }]])
  const oldReads = []
  view = await mountColumns(oldOnly, oldReads)
  try {
    assert.deepEqual(oldReads, [allTypesKey, legacyKey])
    assert.equal(column('certificateType').visible, false)
    assert.equal(column('certificateType').width, 155)
    const headers = await renderedColumns(view.state.columns.value)
    assert.equal(headers.some(item => item.prop === 'certificateType'), false)
    column('certificateType').visible = true
    await view.state.save()
    assert.deepEqual(oldOnly.get(allTypesKey).columns.find(c => c.key === 'certificateType'),
      { ...hiddenType, visible: true })
    assert.deepEqual(oldOnly.get(legacyKey).columns, oldColumns)
  } finally { view.unmount() }
})
