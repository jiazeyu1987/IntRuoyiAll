import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'
import * as vue from 'vue'
import { renderToString } from 'vue/server-renderer'
import loadSource from './helpers/load-source-module.cjs'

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

const extractArrayBlock = (source, declarationName) => {
  const start = source.indexOf(`const ${declarationName}:`)
  assert.notEqual(start, -1, `${declarationName} must exist`)
  const assignment = source.indexOf('=', start)
  assert.notEqual(assignment, -1, `${declarationName} must use an assigned array literal`)
  const open = source.indexOf('[', assignment)
  assert.notEqual(open, -1, `${declarationName} must use an array literal`)
  let depth = 0
  for (let position = open; position < source.length; position += 1) {
    const char = source[position]
    if (char === '[') depth += 1
    if (char === ']') {
      depth -= 1
      if (depth === 0) return source.slice(start, position + 1)
    }
  }
  assert.fail(`${declarationName} array literal must be closed`)
}

const extractTableBlock = (source, tableKeyName) => {
  const keyPosition = source.indexOf(`:data-user-table-key="${tableKeyName}"`)
  assert.notEqual(keyPosition, -1, `${tableKeyName} table must bind the user table key`)
  const tableStart = source.lastIndexOf('<el-table', keyPosition)
  const tableEnd = source.indexOf('</el-table>', keyPosition)
  assert.notEqual(tableStart, -1, `${tableKeyName} table must start with el-table`)
  assert.notEqual(tableEnd, -1, `${tableKeyName} table must end with el-table`)
  return source.slice(tableStart, tableEnd + '</el-table>'.length)
}

const view = 'src/views/dcc/registration-certificate'
const filters = read(view + '/index/ListFilters.vue')
const model = loadSource(view + '/index/listModel.ts', {
  '../shared/facts': loadSource(view + '/shared/facts.ts'),
  '../shared/state': loadSource(view + '/shared/state.ts')
})
const { useCurrentListColumns } = loadSource(view + '/index/useCurrentListColumns.ts', {
  vue,
  './listModel': model,
  '@/api/system/userTableColumnConfig': {
    getUserTableColumnConfig: () => assert.fail('rendering default columns must not contact a server')
  }
})
const oldDefinitions = extractArrayBlock(index, 'oldColumnDefinitions')
const currentTable = extractTableBlock(index, 'CURRENT_TABLE_KEY')
const oldTable = extractTableBlock(index, 'OLD_TABLE_KEY')

assert.match(
  api,
  /export interface DccRegistrationCertificatePageItemVO \{[\s\S]{0,900}classification:\s*string/,
  'current registration-certificate list item must expose the formal classification field'
)
assert.match(
  api,
  /export interface DccRegistrationCertificateOldIndexItemVO \{[\s\S]{0,700}classification:\s*string/,
  'old registration-certificate list item must expose the formal classification field'
)

assert.match(
  oldDefinitions,
  /key:\s*'classification'[\s\S]{0,80}label:\s*'分类'/,
  'old registration-certificate column definitions must include classification'
)

// Compile the real v-for and row slot. Default columns do not load user preferences during SSR.
assert.match(index, /columns:\s*currentColumns,[^}]*}\s*=\s*useCurrentListColumns\(appliedExportQuery\)/)
const dynamicColumn = currentTable.match(/<el-table-column\s+v-for="[^"]*currentColumns[^"]*"[\s\S]*?<\/el-table-column>/)
assert.ok(dynamicColumn, 'current table must render its dynamic columns')
const render = vue.compile('<div>' + dynamicColumn[0] + '</div>')
const allTypes = ['DOMESTIC', 'CE', 'FDA']
const unexpectedCell = () => assert.fail('classification cannot use a status tag or certificate number popover')
for (let mask = 1; mask < 8; mask++) {
  const types = allTypes.filter((_, i) => mask & (1 << i))
  const expectedLabel = types.length === 1 && types[0] === 'FDA' ? '产品分类' : '分类'
  const headers = []
  const app = vue.createSSRApp({
    components: { ElPopover: unexpectedCell, ElTag: unexpectedCell },
    setup() {
      const applied = vue.ref({ combinedFilters: types.length === 3 ? {} : { certificateType: types } })
      const { columns } = useCurrentListColumns(applied)
      const definitions = columns.value.filter(column => column.key === 'classification')
      assert.equal(definitions.length, 1,
        'current registration-certificate column definitions must include classification exactly once')
      assert.equal(definitions[0].label, expectedLabel)
      assert.equal(definitions[0].visible, true)
      return {
        currentColumns: columns,
        cellValue: model.cellValue,
        sortColumnAttrs: column => ({ sortable: column.sortable })
      }
    },
    render
  })
  app.component('el-table-column', (props, { slots }) => {
    if (props.prop !== 'classification') return null
    headers.push(props.label)
    return types.flatMap(certificateType => {
      const classification = certificateType === 'DOMESTIC' ? 'Ⅱ类' : 'Class I'
      const factsJson = JSON.stringify({ certificateType, classification: 'null' })
      return [classification, null].map(value => {
        const [cell] = slots.default({ row: { classification: value, factsJson } })
        assert.equal(cell.children, value === 'Ⅱ类' ? '第二类' : value ?? '—', 'classification must use the formal server field')
        return cell
      })
    })
  })
  await renderToString(app)
  assert.deepEqual(headers, [expectedLabel], 'current registration-certificate table must render the classification column')
}
assert.match(
  oldTable,
  /isOldColumnVisible\('classification'\)[\s\S]{0,180}label="分类"[\s\S]{0,120}prop="classification"/,
  'old registration-certificate table must render the classification column'
)

assert.match(
  index,
  /type: 'select',\s+queryParamKey: 'classification',\s+options: classificationFilterOptions\(/,
  'classification quick filter must keep querying the formal classification field with classification wording'
)
assert.match(index, /<ListFilters\s[^>]*v-model:query="queryParams"[^>]*@search="submitCurrentFilters"/)
assert.equal(model.filterFields.filter(key => key === 'classification').length, 1)
assert.match(filters, /v-for="key in visibleFields"[^>]*:label="fieldLabel\(key,\s*types,\s*scope\)"/)
assert.match(filters, /v-else-if="key === 'classification'"\s+@change="clearInapplicable"\s+v-model="filters\[key\]"\s+multiple/)
assert.match(filters, /classificationOptions\(type\)/)
assert.match(filters, /<el-option-group v-for="type in types"[^>]*:label="typeNames\[type\]"/)
assert.doesNotMatch(filters, /getRegistrationCertificateFilterClassifications/)
assert.ok(filters.includes(':label="value"'))
assert.ok(filters.includes(':value="`${type}|${value}`"'),
  'identical CE and FDA classifications must submit different type/value pairs')
assert.match(filters, /query\.value\.combinedFilters/)
assert.match(filters, /delete filters\.value\.classification/)
assert.doesNotMatch(
  currentTable + oldTable + read(view + '/index/listModel.ts'),
  /classification[\s\S]{0,160}(displayText|mock|placeholder|defaultSuccess|localStorage|sessionStorage)/,
  'classification column must use the server field directly without fake local state'
)

console.log('registration certificate list classification column contract: PASS')
