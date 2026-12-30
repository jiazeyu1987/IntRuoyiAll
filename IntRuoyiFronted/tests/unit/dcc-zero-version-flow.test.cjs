const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const vm = require('node:vm')
const ts = require('typescript')

const loadFunction = (file, name, state) => {
  const source = fs.readFileSync(`src/views/dcc/controlled-file/${file}`, 'utf8').match(/<script\b[^>]*\bsetup[^>]*>([\s\S]*?)<\/script>/)[1]
  const ast = ts.createSourceFile(file + '.ts', source, ts.ScriptTarget.Latest, true)
  const declaration = ast.statements.find(node => ts.isVariableStatement(node)
    && node.declarationList.declarations.some(item => item.name.getText(ast) === name))
  assert.ok(declaration, name)
  vm.runInNewContext(ts.transpileModule(declaration.getText(ast) + `\nglobalThis.run = ${name}`, {
    compilerOptions: { target: ts.ScriptTarget.ES2022 }
  }).outputText, state)
  return state.run
}

test('controlled upload submits zero versions and rejects invalid versions before sending', async () => {
  for (const version of ['A/0', 'AA/0', 'b/0', 'AB/9', 'I/0', 'AO/0', 'A/10', 'A/00', 'A/1/1']) {
    const requests = []
    const state = {
      submitting: { value: false }, error: { value: '' },
      optionsReady: { value: true }, projects: { value: [{ id: '1' }] },
      options: { value: { folders: [{ id: '2' }], fileTypes: [{ categoryId: '3', fileTypeTaxonomyId: '4' }] } },
      projectId: { value: '1' }, folderId: { value: '2' }, categoryId: { value: '3' },
      versionNo: { value: version }, fileNumber: { value: 'ZERO-TEST' },
      file: { value: new File(['body'], 'body.docx') }, attachmentFiles: { value: [] },
      idempotencyKey: { value: 'unit-test' }, result: {}, FormData,
      importControlledFile: async data => { requests.push(data); return { id: '5' } }
    }
    state.normalizeManualValue = loadFunction('controlled-upload/index.vue', 'normalizeManualValue', state)
    state.normalizeManualFields = loadFunction('controlled-upload/index.vue', 'normalizeManualFields', state)
    state.offline = { value: false }
    state.confirming = { value: false }
    state.credential = { value: '' }
    state.send = loadFunction('controlled-upload/index.vue', 'send', state)
    await loadFunction('controlled-upload/index.vue', 'submit', state)()
    const valid = ['A/0', 'AA/0', 'b/0', 'AB/9'].includes(version)
    assert.equal(requests.length, valid ? 1 : 0, version)
    if (valid) {
      assert.equal(requests[0].get('versionNo'), version.toUpperCase())
      assert.equal(state.error.value, '')
    } else assert.match(state.error.value, /版本格式无效/)
  }
})

test('revision application accepts zero target versions for both actual intents', () => {
  const state = { revisionOptions: { value: {} } }
  const read = loadFunction('detail/DetailApplicationPanel.vue', 'readRevisionTargetVersion', state)
  for (const intent of ['PARTIAL', 'REPLACEMENT']) {
    const key = intent === 'PARTIAL' ? 'partialTarget' : 'replacementTarget'
    for (const versionNo of ['B/0', 'AA/0', 'AJ/0']) {
      state.revisionOptions.value[key] = { versionNo, unavailableReason: null }
      assert.equal(read(intent), versionNo)
    }
    for (const versionNo of ['I/0', 'AO/0', 'A/10', 'A/00']) {
      state.revisionOptions.value[key] = { versionNo, unavailableReason: null }
      assert.throws(() => read(intent), /目标受控版本当前不可分配/)
    }
    state.revisionOptions.value[key] = { versionNo: 'AA/0', unavailableReason: 'TARGET_ALREADY_ALLOCATED' }
    assert.throws(() => read(intent), /目标受控版本当前不可分配/)
  }
})
