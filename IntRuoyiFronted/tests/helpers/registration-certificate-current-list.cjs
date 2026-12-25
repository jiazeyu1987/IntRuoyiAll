// Run the main tab's real Vue column template, setup declarations and column preferences offline.
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')
const load = require('./load-source-module.cjs')

const base = 'src/views/dcc/registration-certificate/'
const facts = load(base + 'shared/facts.ts')
const state = load(base + 'shared/state.ts')
const model = load(base + 'index/listModel.ts', { '../shared/facts': facts, '../shared/state': state })
const page = fs.readFileSync(path.resolve(__dirname, '../..', base, 'index/index.vue'), 'utf8')
const table = page.match(/<el-table\s[\s\S]*?:data-user-table-key="CURRENT_TABLE_KEY"[\s\S]*?(<el-table-column\b[\s\S]*?)<\/el-table>/)
assert.ok(table, 'the current table must bind its own configuration key')
const render = vue.compile('<div>' + table[1] + '</div>')
const rowClass = new Function('return ' + table[0].match(/:row-class-name="([^"]+)"/)[1])()

// Execute the real permission checks and handlers, substituting only external services.
const names = [
  'REGISTRATION_CERTIFICATE_MANAGER_ROLE', 'canDeleteRegistrationCertificate', 'deletingCertificate',
  'isCurrentColumnVisible', 'getCurrentColumnWidthString', 'openDetail', 'openRow',
  'openModify', 'enterAction', 'actionsFor', 'selectedRow', 'showActions'
]
const ast = ts.createSourceFile('index.ts', parse(page).descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const declarations = ast.statements.filter(node => ts.isVariableStatement(node) &&
  node.declarationList.declarations.some(item => names.includes(item.name.getText(ast))))
const js = ts.transpileModule(declarations.map(item => item.getText(ast)).join('\n'), {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText
const setup = new Function('currentColumns', 'userStore', 'checkPermi', 'checkRole', 'router',
  'ElMessage', 'ref', 'computed', 'parseFacts', 'isFiling', 'layout', 'currentQuerySucceeded', 'handlingOptions', js + '\nreturn {' + names.join(',') + '}')

const columnsFor = api => load(base + 'index/useCurrentListColumns.ts', {
  vue, './listModel': model, '@/api/system/userTableColumnConfig': api
}).useCurrentListColumns
const defaults = columnsFor({ getUserTableColumnConfig: () => assert.fail('unexpected preferences read') })
const applied = types => vue.ref({ combinedFilters: types.length ? { certificateType: types } : {} })

// Mounted tests also cover loading, restoring and saving actual per-mode preferences.
async function mountColumns(types, configs) {
  const reads = []
  const useColumns = columnsFor({
    getUserTableColumnConfig: async key => {
      reads.push(key)
      return structuredClone(configs.get(key))
    },
    saveUserTableColumnConfig: async value => configs.set(value.tableKey, structuredClone(value))
  })
  const renderer = vue.createRenderer({
    createElement: () => ({}), insert: (child, host) => { host.child = child },
    remove() {}, parentNode: () => null, nextSibling: () => null
  })
  let columns
  const app = renderer.createApp({
    setup() {
      columns = useColumns(applied(types))
      return () => vue.h('div')
    }
  })
  app.mount({})
  await new Promise(resolve => setImmediate(resolve))
  return { ...columns, reads, unmount: () => app.unmount() }
}

async function renderCurrentList({ types = [], row, cell, roles = [], permissions = [], config, succeeded = true } = {}) {
  const columns = [], buttons = [], routes = [], warnings = [], persists = []
  let current, actions
  const app = vue.createSSRApp({
    setup() {
      current = config || defaults(applied(types))
      actions = setup(current.columns, { getRoles: roles },
        required => required.some(code => permissions.includes(code)),
        required => required.some(role => roles.includes(role)),
        { push: target => routes.push(target) }, { warning: text => warnings.push(text) },
        vue.ref, vue.computed, facts.parseFacts, facts.isFiling, { persist: () => persists.push(true) }, vue.ref(succeeded),
        load(base + 'handling/options.ts', {
          '../shared/facts': facts, '../shared/state': state,
          '@/utils/permission': {
            checkPermi: required => required.some(code => permissions.includes(code)),
            checkRole: required => required.some(role => roles.includes(role))
          }
        }).handlingOptions)
      return {
        ...actions, ...state, parseFacts: facts.parseFacts, isFiling: facts.isFiling, cellValue: model.cellValue, productNames: model.productNames,
        currentColumns: current.columns, sortColumnAttrs: item => ({ sortable: item.sortable }),
        currentQuerySucceeded: succeeded, selectingAll: false, selectedVersionIds: new Set()
      }
    },
    render
  })
  app.component('Icon', () => vue.h('i'))
  app.component('el-checkbox', require('element-plus').ElCheckbox)
  app.component('el-table-column', (props, { slots }) => {
    columns.push({ ...props })
    const key = props.fixed === 'right' ? 'actions' : props.prop
    return row && cell === key ? slots.default({ row }) : null
  })
  app.component('el-button', (props, { slots }) => {
    const label = slots.default().map(node => node.children).join('').trim()
    buttons.push({ label, disabled: Boolean(props.disabled), click: () => props.onClick({ stopPropagation() {} }) })
    return vue.h('button', label)
  })
  app.component('el-tag', (props, { slots }) => vue.h('span', { class: props.type }, slots.default()))
  app.component('el-popover', (props, { slots }) => slots.reference())
  const html = (await renderToString(app)).replace(/<!--.*?-->/g, '')
  return {
    html, columns, buttons, routes, warnings, persists, actions,
    rowClass: row && rowClass({ row }), config: current.columns.value, key: current.tableKey.value
  }
}

async function verifyProjectCodes() {
  for (const certificateType of ['DOMESTIC', 'CE', 'FDA']) {
    const row = {
      projectCode: 'PR-17、PR-42', projectCodeId: 901, hasProjectCode: true,
      factsJson: JSON.stringify({ certificateType, projectCode: 'stale text' })
    }
    const grouped = await renderCurrentList({ row, cell: 'projectCode' })
    const single = await renderCurrentList({ row, cell: 'projectCode', types: [certificateType] })
    const columns = single.columns.filter(column => column.prop === 'projectCode')
    assert.equal(columns.length, 1)
    assert.equal(columns[0].label, '项目代码')
    assert.equal(columns[0].sortable, 'custom')
    assert.equal(single.html, '<div><span>PR-17、PR-42</span></div>', 'query results must expose actual project code')
    assert.equal(grouped.html, single.html)
    const missing = await renderCurrentList({ row: { ...row, projectCode: null }, cell: 'projectCode' })
    assert.equal(missing.html, '<div><span>—</span></div>', 'neither an ID nor a presence marker is a code')
  }
}

module.exports = { renderCurrentList, mountColumns, verifyProjectCodes }
