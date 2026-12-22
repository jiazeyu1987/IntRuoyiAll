import assert from 'node:assert/strict'
import test from 'node:test'
import { readFileSync } from 'node:fs'
import ts from 'typescript'

const loadTs = (path, imports = {}) => {
  const source = readFileSync(new URL(path, import.meta.url), 'utf8')
  const js = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 } }).outputText
  const module = { exports: {} }
  new Function('require', 'module', 'exports', js)(name => {
    if (!(name in imports)) throw new Error(`Unexpected runtime import: ${name}`)
    return imports[name]
  }, module, module.exports)
  return module.exports
}
const tree = loadTs('../src/views/dcc/controlled-file/basic-data/components/project-folder-tree.ts')
const { buildQmsFolderOptions } = loadTs('../src/views/dcc/controlled-file/controlled-upload/qms-folder-options.ts', {
  '../basic-data/components/project-folder-tree': tree
})
const row = (id, parentId, name, sortOrder, active = true) => ({ id, parentId, name, sortOrder, active, projectCodeId: '1' })

test('QMS upload uses the browsing tree order and retains all levels including ordinary 作废 folders', () => {
  const folders = [row('5', '3', '更深目录', 0), row('4', '0', '1 PD 扫描件', 20), row('3', '2', '作废', 0),
    row('2', '1', '0 QM', 10), row('1', '0', 'QMS文件夹', 0), row('6', '4', '作废', 0)]
  const options = buildQmsFolderOptions('1', folders, new Set(folders.map(row => row.id)))
  assert.deepEqual(options.map(node => node.value), ['1', '4'])
  assert.equal(options[0].children[0].children[0].path, 'QMS文件夹 / 0 QM / 作废')
  assert.equal(options[0].children[0].children[0].children[0].value, '5')
  assert.equal(options[0].children[0].children[0].disabled, false)
  assert.equal(options[1].children[0].name, '作废')
  assert.equal(folders.length, 6)
})

test('inactive and non-importable folders remain visible while existing upload eligibility is preserved', () => {
  const folders = [row('1', '0', 'QMS文件夹', 0), row('2', '1', '作废', 0, false), row('3', '1', '仅浏览', 1)]
  const options = buildQmsFolderOptions('1', folders, new Set(['1']))
  assert.equal(options[0].disabled, false)
  assert.equal(options[0].children.length, 2)
  assert.ok(options[0].children.every(node => node.disabled))
})

test('invalid hierarchy is reported by the existing tree builder', () => {
  assert.throws(() => buildQmsFolderOptions('1', [row('2', '99', '孤立', 0)], new Set()), /上级缺失/)
  assert.throws(() => buildQmsFolderOptions('1', [row('1', '2', '甲', 0), row('2', '1', '乙', 0)], new Set()), /循环/)
})
