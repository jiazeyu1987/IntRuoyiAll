import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import { mountColumns, renderCurrentList } from './helpers/registration-certificate-current-list.cjs'

const root = process.cwd()
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const exists = (relativePath) => existsSync(join(root, relativePath))

const apiPath = 'src/api/dcc/registrationCertificate/index.ts'
const indexPath = 'src/views/dcc/registration-certificate/index/index.vue'

for (const file of [apiPath, indexPath]) {
  assert.equal(exists(file), true, `${file} must exist`)
}

const api = read(apiPath)
const index = read(indexPath)

const extractTableBlock = (source, tableKeyName) => {
  const keyPosition = source.indexOf(`:data-user-table-key="${tableKeyName}"`)
  assert.notEqual(keyPosition, -1, `${tableKeyName} table must bind the user table key`)
  const tableStart = source.lastIndexOf('<el-table', keyPosition)
  const tableEnd = source.indexOf('</el-table>', keyPosition)
  assert.notEqual(tableStart, -1, `${tableKeyName} table must start with el-table`)
  assert.notEqual(tableEnd, -1, `${tableKeyName} table must end with el-table`)
  return source.slice(tableStart, tableEnd + '</el-table>'.length)
}

assert.match(
  api,
  /export interface DccRegistrationCertificatePageItemVO \{[^}]*\bremark\?:\s*string/,
  'current registration-certificate list item must expose remark'
)
assert.match(
  api,
  /interface DccRegistrationCertificateDetailVO \{[^}]*\bremark\?: string/,
  'the server remark remains available to the detail page'
)
const currentTable = extractTableBlock(index, 'CURRENT_TABLE_KEY')
assert.match(currentTable, /v-for="column in currentColumns\.filter\(item => item\.visible && item\.key !== 'actions'\)"/)
assert.match(currentTable, /:prop="column\.key"\s+:label="column\.label"/)
assert.doesNotMatch(currentTable, /prop="remark"|label="备注"/)
assert.doesNotMatch(
  index,
  /remark[\s\S]{0,120}(mock|placeholder|defaultSuccess)|localStorage|sessionStorage/,
  'remark column must use the server field without fake local state'
)

// The confirmed layouts end in status for a single type, or the last applicable
// business field for mixed types. A historical remark preference cannot add a column.
const legacyKey = 'dcc.registrationCertificate.current.attributeModificationV2'
const modes = [
  // types, visible fields including status, final business field, final business label
  ['DOMESTIC', 8, 'entrustedProduction', '委托生产情况'],
  ['CE', 11, 'notifiedBodyCode', '公告机构代码'],
  ['FDA', 13, 'factoryRegistrationStatus', '工厂登记状态'],
  ['DOMESTIC-CE', 13, 'notifiedBodyCode', '公告机构代码'],
  ['DOMESTIC-FDA', 19, 'factoryRegistrationStatus', '工厂登记状态'],
  ['CE-FDA', 21, 'factoryRegistrationStatus', '工厂登记状态'],
  ['DOMESTIC-CE-FDA', 22, 'factoryRegistrationStatus', '工厂登记状态']
]

function verifyLayout({ config, columns }, types, count, lastField, lastLabel) {
  const single = types.length === 1
  const defaults = config.filter(column => column.visible).map(column => column.key)
  const extras = ['ownerCompanyName']
  if (types.some(type => type !== 'FDA')) extras.push('reminder')
  if (types.includes('DOMESTIC')) extras.push('firstObtainedDate')
  assert.equal(defaults.length, count + 1, types.join('-'))
  assert.equal(new Set(config.map(column => column.key)).size, config.length)
  assert.deepEqual(config.map(column => column.key), [...defaults.slice(0, -1), ...extras, 'actions'])
  assert.equal(config.some(column => column.key === 'remark' || column.label === '备注'), false)
  assert.equal(config.at(-1).key, 'actions', 'operation remains the final configured control')
  assert.equal(defaults.at(-2), single ? 'status' : lastField)
  assert.equal(defaults.at(single ? -3 : -2), lastField)
  assert.equal(defaults.indexOf('status'), single ? count - 1 : 1)
  assert.equal(columns[0].type, 'selection')
  assert.equal(columns[0].fixed, 'left')
  assert.deepEqual(columns.slice(1, -1).map(column => column.prop), defaults.slice(0, -1))
  assert.equal(columns.at(single ? -3 : -2).label, lastLabel)
  assert.equal(columns.at(-2).label, single ? '注册证状态' : lastLabel)
  assert.equal(columns.at(-1).label, '操作')
  assert.equal(columns.at(-1).fixed, 'right')
  assert.equal(columns.some(column => column.prop === 'remark' || column.label === '备注'), false)
}

for (const [mode, count, lastField, lastLabel] of modes) {
  const types = mode.split('-')
  const key = 'dcc.registrationCertificate.current.listV3.' + mode
  const verify = result => verifyLayout(result, types, count, lastField, lastLabel)
  verify(await renderCurrentList({ types }))
  for (const origin of [legacyKey, key]) {
    const saved = { columns: [{ key: 'remark', visible: true, width: 300 }] }
    const preferences = new Map([[origin, structuredClone(saved)]])
    const config = await mountColumns(types, preferences)
    try {
      assert.deepEqual(config.reads, origin === key ? [key] : [key, legacyKey])
      const result = await renderCurrentList({ config, cell: 'remark', row: { remark: '仅供详情展示的备注' } })
      verify(result)
      assert.doesNotMatch(result.html, /仅供详情展示的备注/)
      // Turning on every available custom field must not revive the old remark column.
      for (const column of config.columns.value) column.visible = true
      const custom = await renderCurrentList({ config })
      assert.deepEqual(custom.columns.slice(1, -1).map(c => c.prop), result.config.slice(0, -1).map(c => c.key))
      assert.equal(custom.columns.at(-1).fixed, 'right')
      assert.equal(custom.columns.at(-1).label, '操作')
      await config.save()
      assert.deepEqual(preferences.get(key).columns.map(c => c.key), result.config.map(c => c.key))
      if (origin === legacyKey) assert.deepEqual(preferences.get(origin), saved)
      await config.reset()
      verify(await renderCurrentList({ config }))
    } finally {
      config.unmount()
    }
  }
}
console.log('PASS: seven layouts, fixed actions, server remark, saved preferences and reset')
