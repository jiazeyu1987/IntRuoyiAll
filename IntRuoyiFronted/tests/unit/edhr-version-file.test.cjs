const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

function component(file) {
  const filename = path.resolve(__dirname, '../../src/views', file)
  const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
  compileScript(descriptor, { id: filename })
  assert.deepEqual(
    compileTemplate({ source: descriptor.template.content, filename, id: filename }).errors,
    []
  )
  return descriptor
}
const editor = component('mes/pro/route/components/VersionFileEditor.vue')
const browser = component('dcc/controlled-file/browser/EdhrProjectFiles.vue')
function setup(descriptor, props, keys, options = {}) {
  const events = []
  const state = vue.reactive(props)
  const env = {
    ...vue,
    exports: {},
    defineProps: () => state,
    defineEmits:
      () =>
      (...args) =>
        events.push(args),
    onBeforeUnmount: () => {},
    onMounted: () => {},
    require: (name) =>
      ({
        '@/utils/auth': { authContextRevision: vue.ref(0) },
        '@/utils/permission': { checkPermi: () => !!options.allowed },
        '@/config/axios': { default: { get: options.get } },
        '@/api/mes/versionFile': { uploadVersionFile: options.upload },
        'element-plus': { ElMessage: { error: (message) => events.push(['error', message]) } }
      })[name] || {}
  }
  const src = descriptor.scriptSetup.content + '\nObject.assign(exports,{' + keys + '})'
  vm.runInNewContext(
    ts.transpileModule(src, {
      compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
    }).outputText,
    env
  )
  return { ...env.exports, events, state }
}

test('single upload without extension filter keeps exact identity, no upload in controlled browser', async () => {
  assert.equal(editor.template.content.match(/<el-upload\b/g).length, 1)
  assert.doesNotMatch(editor.template.content, /\baccept=/)
  assert.doesNotMatch(browser.template.content, /<el-upload|更换|移除/)
  const next = { fileId: '2117828464390516842', name: '同名.ods' }
  const h = setup(editor, { kind: 'inspection', editable: true, versionId: 1 }, 'upload', {
    upload: async (kind) => {
      assert.equal(kind, 'inspection')
      return next
    }
  })
  await h.upload({ file: {} })
  assert.deepEqual(h.events, [
    ['uploading', true],
    ['update:modelValue', next],
    ['uploading', false]
  ])
})

test('switching version cancels pending upload and failed upload cannot clear an old file', async () => {
  let finish
  const h = setup(editor, { kind: 'record', editable: true, versionId: 1 }, 'upload,uploading', {
    upload: () =>
      new Promise((resolve) => {
        finish = resolve
      })
  })
  const pending = h.upload({ file: {} })
  h.state.versionId = 2
  await vue.nextTick()
  finish({ fileId: '9', name: '表格.csv' })
  await assert.rejects(pending, /版本已切换/)
  assert.deepEqual(h.events, [
    ['uploading', true],
    ['uploading', false]
  ])
  assert.equal(h.uploading.value, false)
  const fail = setup(editor, { editable: true }, 'upload', {
    upload: async () => {
      throw new Error('上传失败')
    }
  })
  await assert.rejects(fail.upload({ file: {} }), /上传失败/)
  assert.equal(
    fail.events.some(([name]) => name === 'update:modelValue'),
    false
  )
})

test('common file download requires a saved version and permission', () => {
  const props = { kind: 'common', savedId: '81', modelValue: { fileId: '81' }, versionId: 2 }
  assert.equal(setup(editor, props, 'canDownloadCommon').canDownloadCommon.value, false)
  const h = setup(editor, props, 'canDownloadCommon', { allowed: true })
  assert.equal(h.canDownloadCommon.value, true)
  h.state.modelValue = { fileId: '82' }
  assert.equal(h.canDownloadCommon.value, false)
})

test('history uses its own snapshot, late current response cannot replace it', async () => {
  let finish
  const h = setup(
    browser,
    { projectId: '12', sop: false },
    'load,history,rows,params,canDownload',
    {
      get: ({ url, params }) => {
        assert.equal(url, '/mes/version-file/list')
        assert.equal(params.projectId, '12')
        return params.history
          ? [
              {
                versionId: '1',
                versionNo: 'V1',
                file: { fileId: '37', name: '历史.csv' },
                kind: 'record'
              }
            ]
          : new Promise((resolve) => {
              finish = resolve
            })
      }
    }
  )
  const loading = h.load()
  h.history.value = true
  await h.load()
  finish([])
  await loading
  assert.equal(h.rows.value[0].name, '历史.csv')
  assert.equal(h.params(h.rows.value[0]).fileId, '37')
  assert.equal(h.canDownload.value, false)
})

test('SOP subfolder requests original version and operation, not a replicated project file', async () => {
  const h = setup(browser, { projectId: '12', sop: true }, 'load,rows,params', {
    get: ({ url }) => {
      assert.equal(url, '/mes/pro/route-process-flow/sop-library')
      return [{ versionId: '42', versionNo: 'V3', routeProcessId: '77', fileName: 'SOP.pdf' }]
    }
  })
  await h.load()
  assert.deepEqual(
    { ...h.params(h.rows.value[0]) },
    { projectId: '12', versionId: '42', nodeId: '77' }
  )
})
