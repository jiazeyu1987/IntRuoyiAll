const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')
const { parse } = require('vue/compiler-sfc')

const source = parse(fs.readFileSync('src/views/dcc/controlled-file/browser/ProjectBrowserPanel.vue', 'utf8'))
  .descriptor.scriptSetup.content
const ast = ts.createSourceFile('ProjectBrowserPanel.ts', source, ts.ScriptTarget.Latest, true)
const declaration = name => {
  const statement = ast.statements.find(item => ts.isVariableStatement(item)
    && item.declarationList.declarations.some(entry => ts.isIdentifier(entry.name) && entry.name.text === name))
  assert.ok(statement, `missing ${name}`)
  return statement.getText(ast)
}

test('project and library preview navigates in the current app and preserves exact context and return path', async () => {
  const pushes = []
  const context = {
    exports: {},
    route: { fullPath: '/dcc/controlled-file/browser?projectId=910&folderId=920' },
    router: { push: async path => { pushes.push(path) } },
    window: { open: () => { throw new Error('preview must not open another tab') } },
    startPreviewNavigation: id => assert.equal(id, '9007199254740993'),
    buildControlledFileViewerPath: (...args) => args
  }
  vm.runInNewContext(ts.transpileModule(`${declaration('preview')}\nexports.preview = preview`, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText, context)
  await context.exports.preview({ controlledFileId: '9007199254740993', canPreview: true }, 'exact-history-context')
  assert.deepEqual(Array.from(pushes[0]), ['9007199254740993', 'project-browser', context.route.fullPath, 'exact-history-context'])
  await assert.rejects(context.exports.preview({ controlledFileId: '9007199254740993', canPreview: false }), /没有该文件正文查看权限/)
  assert.equal(pushes.length, 1)
  context.router.push = async () => { throw new Error('navigation failed') }
  await assert.rejects(context.exports.preview({ controlledFileId: '9007199254740993', canPreview: true }), /navigation failed/)
})

test('historical row preview passes its exact VERSION_HISTORY identity to the viewer path', async () => {
  let previewArgs
  const context = {
    exports: {},
    state: { error: '' },
    serializeDccBodyReadContext: (id, body) => JSON.stringify({ id, ...body }),
    preview: async (...args) => { previewArgs = args }
  }
  const code = ts.transpileModule(`${declaration('previewRow')}\nexports.previewRow = previewRow`, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  }).outputText
  vm.runInNewContext(code, context)
  const row = { controlledFileId: '9007199254740993', versionNo: 'A/1', status: 'OBSOLETE', canPreview: true }

  await context.exports.previewRow(row)

  assert.equal(previewArgs[0], row)
  assert.deepEqual(JSON.parse(previewArgs[1]), {
    id: row.controlledFileId,
    intent: 'VERSION_HISTORY',
    controlledFileId: row.controlledFileId,
    expectedVersionNo: row.versionNo
  })
})
