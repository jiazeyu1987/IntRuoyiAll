const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const frontendRoot = path.resolve(__dirname, '..', '..')
const workspaceRoot = path.resolve(frontendRoot, '..')

const readUtf8 = (...segments) => fs.readFileSync(path.resolve(...segments), 'utf8')

const pageSource = readUtf8(
  frontendRoot,
  'src/views/dcc/registration-certificate/index/index.vue'
)
const apiSource = readUtf8(frontendRoot, 'src/api/dcc/registrationCertificate/index.ts')
const reqVoSource = readUtf8(
  workspaceRoot,
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/controller/admin/query/vo/DccRegistrationCertificatePageReqVO.java'
)
const querySource = readUtf8(
  workspaceRoot,
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/query/DccRegistrationCertificatePageQuery.java'
)
const serviceSource = readUtf8(
  workspaceRoot,
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/service/query/DccRegistrationCertificateQueryServiceImpl.java'
)
const mapperSource = readUtf8(
  workspaceRoot,
  'IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/registrationcertificate/dal/mysql/DccRegistrationCertificateQueryMapper.java'
)

function requireIncludes(source, token, message) {
  assert.ok(source.includes(token), message)
}

const currentTables = pageSource.match(/<UnifiedListTemplate[\s\S]*?<\/UnifiedListTemplate>/g)
assert.equal(currentTables.length, 1)
const [currentTable] = currentTables
for (const binding of [
  'v-model:sort-state="currentSortState"', '@sort-change="handleCurrentSortChange"',
  'sortColumnAttrs, handleSortChange: handleTemplateSortChange',
  ':prop="column.key"', 'v-bind="sortColumnAttrs(column)"',
  ':default-sort="initialTableSort"', '@sort-change="handleTemplateSortChange"'
]) requireIncludes(currentTable, binding, 'current table sort binding ' + binding)
assert.doesNotMatch(currentTable, /prop="visualState"|OLD_TABLE_KEY/)
const columns = readUtf8(frontendRoot, 'src/views/dcc/registration-certificate/index/useCurrentListColumns.ts')
const model = readUtf8(frontendRoot, 'src/views/dcc/registration-certificate/index/listModel.ts')
assert.match(columns, /sortable: key === 'actions' \? false : 'custom'/)
for (const key of ['displayNumber', 'catalogProductCode', 'projectCode', 'productCode', 'reminder']) {
  assert.ok(model.includes(key + ':'), 'missing header for ' + key)
  assert.ok(apiSource.includes("'" + key + "'"), 'missing request sort field ' + key)
  assert.ok(mapperSource.includes('"' + key + '"'), 'missing server expression ' + key)
}
assert.match(pageSource, /const CURRENT_SERVER_SORT_FIELDS[\s\S]*?Object.keys\(labels\)/)
assert.match(pageSource, /query\.sortField = sortField as RegistrationCertificateSortField/)
assert.match(pageSource, /query\.sortOrder = order === 'ascending' \? 'asc' : 'desc'/)
requireIncludes(pageSource, "queryParamKey: 'reminderState'", 'current query must expose reminder state')
requireIncludes(pageSource, 'REGISTRATION_CERTIFICATE_REMINDER_FILTER_OPTIONS', 'reminder filter options')
assert.match(mapperSource, /currentOrderBy\(true\)/)
assert.match(mapperSource, /if \(catalog\) orderFields\.put\("catalogProductCode", "product\.product_code"\)/)
assert.match(mapperSource, /product\.id ASC/)
requireIncludes(apiSource, 'export type RegistrationCertificateSortField', 'frontend API must expose sort field contract')
requireIncludes(apiSource, "| 'reminder'", 'frontend API sort field contract must include reminder')
requireIncludes(
  apiSource,
  'export type DccRegistrationCertificateReminderFilterState',
  'frontend API must expose reminder filter-state contract'
)
requireIncludes(
  apiSource,
  'reminderState?: DccRegistrationCertificateReminderFilterState',
  'frontend page request must include reminderState'
)
requireIncludes(apiSource, 'sortField?: RegistrationCertificateSortField', 'frontend page request must include sortField')
requireIncludes(apiSource, "sortOrder?: 'asc' | 'desc'", 'frontend page request must include sortOrder')

requireIncludes(reqVoSource, 'private String reminderState;', 'backend request VO must accept reminderState')
requireIncludes(reqVoSource, '.reminderState(reminderState)', 'backend request VO must map reminderState into query')
requireIncludes(reqVoSource, 'private String sortField;', 'backend request VO must accept sortField')
requireIncludes(reqVoSource, 'private String sortOrder;', 'backend request VO must accept sortOrder')
requireIncludes(reqVoSource, '.sortField(sortField)', 'backend request VO must map sortField into query')
requireIncludes(reqVoSource, '.sortOrder(sortOrder)', 'backend request VO must map sortOrder into query')
requireIncludes(querySource, 'private String reminderState;', 'backend page query must carry reminderState')
requireIncludes(querySource, 'private String sortField;', 'backend page query must carry sortField')
requireIncludes(querySource, 'private String sortOrder;', 'backend page query must carry sortOrder')

requireIncludes(serviceSource, 'CURRENT_SORT_FIELDS', 'service must define current list sort whitelist')
requireIncludes(serviceSource, 'OLD_INDEX_SORT_FIELDS', 'service must define old index sort whitelist')
requireIncludes(serviceSource, 'validateSort(normalized, CURRENT_SORT_FIELDS)', 'current page must validate requested sort')
requireIncludes(serviceSource, 'validateSort(normalized, OLD_INDEX_SORT_FIELDS)', 'old index must validate requested sort')
requireIncludes(serviceSource, 'validateCurrentReminderState(normalized)', 'current page must validate reminderState')
requireIncludes(
  serviceSource,
  'validateOldIndexReminderState(normalized)',
  'old index must reject unsupported reminderState instead of ignoring it'
)
requireIncludes(
  serviceSource,
  'REGISTRATION_CERTIFICATE_REMINDER_STATE_INVALID',
  'invalid reminderState must fail fast'
)
requireIncludes(serviceSource, 'REGISTRATION_CERTIFICATE_SORT_INVALID', 'invalid sort must fail fast')

requireIncludes(mapperSource, 'currentOrderBy()', 'current page must use dynamic whitelisted order by')
requireIncludes(mapperSource, 'oldIndexOrderBy()', 'old index must use dynamic whitelisted order by')
requireIncludes(mapperSource, 'SORT_FIELD_CERTIFICATE_NO', 'mapper sort fields must be fixed constants')
requireIncludes(mapperSource, 'SORT_FIELD_REMINDER', 'mapper sort fields must include fixed reminder constant')
requireIncludes(mapperSource, 'REMINDER_STATE_EXPRESSION', 'mapper must use a fixed reminder-state expression')
assert.ok(
  !/NO_EMPTY_RANK\s*=\s*"0"/.test(mapperSource),
  'reminder sort must not emit ORDER BY 0 because MySQL treats it as an invalid select-list ordinal'
)
requireIncludes(
  mapperSource,
  'NO_EMPTY_RANK = "CASE WHEN 1 = 1 THEN 0 ELSE 0 END"',
  'reminder sort must use a SQL expression constant instead of a bare numeric ORDER BY literal'
)
requireIncludes(
  mapperSource,
  'query.reminderState == \'NORMAL\'',
  'mapper must support visible normal-state filtering as a formal grouped predicate'
)
assert.ok(!mapperSource.includes('${sortField}'), 'mapper must not splice sortField into SQL')
assert.ok(!mapperSource.includes('${sortOrder}'), 'mapper must not splice sortOrder into SQL')
assert.ok(!mapperSource.includes('${reminderState}'), 'mapper must not splice reminderState into SQL')
