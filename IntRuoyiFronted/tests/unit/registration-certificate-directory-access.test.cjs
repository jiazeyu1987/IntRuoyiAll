const test = require('node:test')
const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')
const { reactive, computed } = require('vue')

const read = file => readFileSync(join(__dirname, '../../src/views/dcc/registration-certificate', file), 'utf8')
const page = parse(read('index/index.vue')).descriptor
const script = page.scriptSetup.content
const js = text => ts.transpileModule(text, { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const ast = ts.createSourceFile('index.ts', script, ts.ScriptTarget.Latest, true)
const include = ['REGISTRATION_CERTIFICATE_MANAGER_ROLE', 'canReadDirectory', 'requestPage', 'queryParams']
const setup = ast.statements.filter(node =>
  (ts.isVariableStatement(node) && node.declarationList.declarations.some(d => include.includes(d.name.getText(ast)))) ||
  (ts.isIfStatement(node) && node.expression.getText(ast) === 'canReadDirectory.value')
).map(node => node.getText(ast)).join('\n')
const init = new Function('reactive', 'computed', 'userStore', 'checkPermi', 'view',
  'getRegistrationCatalogPage', 'getRegistrationCertificatePage',
  js(setup) + '\nreturn { canReadDirectory, requestPage, queryParams }')
const readPermission = 'dcc:registration-certificate:query-current'
const manager = 'dcc_registration_certificate_approver'
const projectAdmin = 'dcc_project_code_admin'
const arrange = (roles, permissions, query = {}) => init(reactive, computed, { getRoles: roles },
  wanted => permissions.includes('*:*:*') || wanted.some(key => permissions.includes(key)),
  { query }, params => ({ source: 'directory', params }), params => ({ source: 'plain', params }))

test('目录角色和管理员凭现行证件权限查看目录，不要求授予项目查询', async () => {
  for (const role of [manager, projectAdmin, 'tenant_admin', 'super_admin']) {
    const app = arrange(['other', role], [readPermission])
    assert.equal(app.canReadDirectory.value, true)
    assert.equal(app.queryParams.directoryId, 0)
    assert.equal((await app.requestPage(app.queryParams)).source, 'directory')
    assert.equal(arrange([role], ['dcc:project-code:query']).canReadDirectory.value, false)
    const saved = arrange([role], [readPermission], { directoryId: 5, directoryAncestors: [1, 3] })
    assert.equal(saved.queryParams.directoryId, 5)
    assert.deepEqual(saved.queryParams.directoryAncestors, [1, 3])
  }
})

test('其他角色即使有通配权限也只走普通列表，清除旧目录、编码筛选和排序', async () => {
  for (const role of ['doc_control', 'dcc_project_leader',
    'dcc_project_viewer', 'dcc_registration_certificate_upload', 'REGISTRATION_CERTIFICATE_ADMIN']) {
    for (const grants of [['*:*:*'], [readPermission, 'dcc:project-code:query']]) {
      const app = arrange([role], grants, {
        pageSize: 50, directoryId: 8, directoryAncestors: [1, 3],
        combinedFilters: { catalogProductCode: ['0001'], projectCode: ['IDI'] },
        sortField: 'catalogProductCode', sortOrder: 'asc'
      })
      assert.equal(app.canReadDirectory.value, false, role)
      const { source, params } = await app.requestPage(app.queryParams)
      assert.equal(source, 'plain')
      assert.equal(params.pageSize, 50)
      assert.deepEqual(params.combinedFilters, { projectCode: ['IDI'] })
      for (const field of ['directoryId', 'directoryAncestors', 'sortField', 'sortOrder']) {
        assert.equal(Object.hasOwn(params, field), false)
      }
    }
  }
  assert.match(page.template.content, /<ProductDirectory\s+v-if="canReadDirectory"/)
  assert.match(page.template.content, /:tree="canReadDirectory \? tree : undefined"/)
  assert.match(script, /useCurrentListColumns\(appliedExportQuery, canReadDirectory\.value\)/)
})

test('详情和审批只渲染该快照选中的明细，不能通过回显加载整棵目录', () => {
  const component = parse(read('shared/CatalogProductPicker.vue')).descriptor.scriptSetup.content
  assert.doesNotMatch(component, /getRegistrationCatalogPage|catalog-page|buildDirectory/)
  assert.match(read('detail/ArchiveWorkspace.vue'), /:details="detail\.catalogDetails"/)
  assert.equal(read('approval/RequestDetailPanel.vue').match(/:details="detail\.catalogDetails"/g)?.length, 2)
  const rows = new Function('computed', 'props', js(component.slice(component.indexOf('const byId ='))) +
    '\nreturn { selectedRows, unavailableCount }')
  const props = reactive({ modelValue: [7, '9'], details: [
    { id: '7', productCode: '007' }, { id: 8, productCode: '008' }
  ] })
  const view = rows(computed, props)
  assert.equal(view.unavailableCount.value, 1)
  assert.equal(view.selectedRows.value[0].productCode, '007')
  assert.match(view.selectedRows.value[1].name, /已失效或无权查看/)
  props.modelValue = [8]
  assert.deepEqual(view.selectedRows.value.map(row => row.productCode), ['008'])
  props.details = []
  assert.equal(view.selectedRows.value[0].productCode, undefined)
})
