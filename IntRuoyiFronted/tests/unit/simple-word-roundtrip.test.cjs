const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { test } = require('node:test')
const ts = require('typescript')
const PizZip = require('pizzip')
const root = path.resolve(__dirname, '../..')
const modules = {}
function load(name, browserGlobals = {}, cache = modules) {
  if (cache[name]) return cache[name]
  const source = fs.readFileSync(path.join(root, `src/views/form-center/parser/${name}.ts`), 'utf8')
  const code = ts.transpileModule(source, {
    compilerOptions: {
      module: ts.ModuleKind.CommonJS,
      target: ts.ScriptTarget.ES2020,
      esModuleInterop: true
    }
  }).outputText
  const context = {
    exports: {},
    ...browserGlobals,
    TextEncoder,
    TextDecoder,
    atob,
    btoa,
    require: (id) => id === '@/utils/exactJavaLong' ? (() => {
      const output = ts.transpileModule(fs.readFileSync(path.join(root, 'src/utils/exactJavaLong.ts'), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
      const module = { exports: {} }; vm.runInNewContext(output, module); return module.exports
    })() : id === '@/utils/uuid' ? require('../helpers/load-secure-uuid.cjs')({
      getRandomValues: bytes => require('node:crypto').webcrypto.getRandomValues(bytes)
    }) : (id === './simpleRecognition' ? load('simpleRecognition', browserGlobals, cache) : require(id))
  }
  vm.runInNewContext(code, context)
  return (cache[name] = context.exports)
}
const { exportSimpleWord, readSimpleWord } = load('simpleWord')
const template = fs.readFileSync(path.join(root, 'src/assets/templates/simple-parser-export.docx'))
const plain = (value) => JSON.parse(JSON.stringify(value))
function content(schemaVersion = 3) {
  const processes = [
    {
      id: 'p1',
      sourceName: '原工序',
      processId: 12,
      processCode: 'P012',
      craftSelections: { 0: 28 },
      value: {
        name: '粗洗 <测试> & 特殊字符 😀',
        criticalProcess: true,
        inputs: [{ name: '物料一', code: null, sourceCodeLabel: '源编码' }],
        outputs: [{ name: '零件', code: '00001' }],
        equipmentGroups: [
          {
            selectionMode: 'MULTIPLE',
            equipmentOptions: [{ name: '设备原名称', code: 'B01' }],
            parameters: [
              {
                name: '温度',
                referenceValue: '0～1℃',
                actualValue: '',
                ui: { control: 'number', defaultValue: 0, min: 0, max: 1, step: 0.1, unit: '℃' }
              },
              {
                name: '方式',
                ui: { control: 'select', options: ['甲', '乙'], defaultValue: '乙' }
              },
              { name: '说明', ui: { control: 'text', defaultValue: '第一行\n第二行' } }
            ]
          }
        ],
        extraProcessMetadata: { retained: true }
      }
    },
    {
      id: 'p2',
      sourceName: '',
      value: { name: '', criticalProcess: false, inputs: [], outputs: [], equipmentGroups: [] }
    }
  ]
  return {
    filename: '原文.docx',
    routeName: '自定义工艺流程',
    workshopId: 17,
    processes,
    recognition: {
      schemaVersion,
      product: { name: '产品一', code: '0001' },
      extra: { retained: true },
      processes: processes.map((p) => p.value)
    }
  }
}
test('DOCX roundtrip preserves every editor field, bindings, order, extra metadata and zero values', async () => {
  for (const version of [2, 3]) {
    const original = content(version)
    const before = JSON.stringify(original)
    const blob = await exportSimpleWord(template, original)
    assert.equal(
      blob.type,
      'application/vnd.openxmlformats-officedocument.wordprocessingml.document'
    )
    const bytes = await blob.arrayBuffer()
    assert.deepEqual(plain(await readSimpleWord(bytes)), original)
    assert.equal(JSON.stringify(original), before)
    const zip = new PizZip(bytes)
    const xml = zip.file('word/document.xml').asText()
    assert.match(xml, /粗洗 &lt;测试&gt; &amp; 特殊字符 😀/)
    assert.match(xml, /默认值：0/)
    assert.match(xml, /第二行/)
    assert.doesNotMatch(xml, /\{#lines\}|\{text\}/)
    assert.match(
      zip.file('[Content_Types].xml').asText(),
      /simple-parser.xml" ContentType="application\/xml"/
    )
    if (process.env.SIMPLE_WORD_VERIFY_FILE)
      fs.writeFileSync(process.env.SIMPLE_WORD_VERIFY_FILE, Buffer.from(bytes))
  }
})
test('disabled equipment group retains source parameters and its opt-out through Word export', async () => {
  const original = content()
  original.processes[0].value.equipmentGroups[0].equipmentRequired = false
  const bytes = await (await exportSimpleWord(template, original)).arrayBuffer()
  assert.deepEqual(plain(await readSimpleWord(bytes)), original)
  assert.match(new PizZip(bytes).file('word/document.xml').asText(), /本组已关闭/)
})

test('ordinary Word stays on the existing recognition path; invalid ZIP fails', async () => {
  assert.equal(await readSimpleWord(template), undefined)
  await assert.rejects(() => readSimpleWord(new Uint8Array([1, 2, 3]).buffer))
})

test('legacy exports without workshop remain explicit missing data; invalid workshop IDs fail', async () => {
  const legacy = content()
  delete legacy.workshopId
  const restored = await readSimpleWord(await (await exportSimpleWord(template, legacy)).arrayBuffer())
  assert.equal(restored.workshopId, undefined)
  for (const workshopId of [0, -1, 1.5, Number.MAX_SAFE_INTEGER + 1]) {
    await assert.rejects(() => exportSimpleWord(template, { ...content(), workshopId }), /车间ID/)
  }
})
test('modified visible Word and corrupted snapshots fail instead of silently re-recognizing', async () => {
  const bytes = await (await exportSimpleWord(template, content())).arrayBuffer()
  const zip = new PizZip(bytes)
  zip.file(
    'word/document.xml',
    zip.file('word/document.xml').asText().replace('自定义工艺流程', '已改动')
  )
  await assert.rejects(() => readSimpleWord(zip.generate({ type: 'arraybuffer' })), /正文已修改/)
  zip.file('customXml/simple-parser.xml', '<snapshot>broken</snapshot>')
  await assert.rejects(() => readSimpleWord(zip.generate({ type: 'arraybuffer' })), /数据损坏/)
})
test('inconsistent editor state and invalid bindings cannot produce a misleading export', async () => {
  const invalid = content()
  invalid.processes[0].craftSelections = { 5: 28 }
  await assert.rejects(() => exportSimpleWord(template, invalid), /工艺绑定无效/)
  const mismatch = content()
  mismatch.recognition.processes = []
  await assert.rejects(() => exportSimpleWord(template, mismatch), /不一致/)
})
test('decimal Long bindings survive Word roundtrip and draft JSON', async () => {
  for (const id of ['12', '2121453182031057041', '9223372036854775807']) {
    const original = content()
    original.processes[0].processId = id
    original.processes[0].craftSelections[0] = id
    const bytes = await (await exportSimpleWord(template, plain(original))).arrayBuffer()
    assert.deepEqual(plain(await readSimpleWord(bytes)), original)
  }
})
test('invalid or imprecise IDs fail explicitly', async () => {
  for (const id of [0, -1, 1.5, Number.MAX_SAFE_INTEGER + 1, '', '0', '-1', '01', '1.5', '1e3', ' 12', '9223372036854775808', true]) {
    for (const field of ['process', 'craft']) {
      const original = content()
      if (field === 'process') original.processes[0].processId = id
      else original.processes[0].craftSelections[0] = id
      await assert.rejects(() => exportSimpleWord(template, original), /数据无效|绑定无效/)
    }
  }
})

for (const [environment, globals] of [['without crypto', {}], ['without subtle', { crypto: {} }]]) {
  test(`HTTP Word export/import ${environment} preserves standard UTF-8 SHA-256 and detects edits`, async () => {
    const word = load('simpleWord', globals, {})
    const original = content()
    original.routeName = '中文 😀\n第二行\r\n末行'
    const bytes = await (await word.exportSimpleWord(template, original)).arrayBuffer()
    assert.deepEqual(plain(await word.readSimpleWord(bytes)), original)
    const zip = new PizZip(bytes)
    const document = zip.file('word/document.xml').asText()
    const part = zip.file('customXml/simple-parser.xml').asText()
    const encoded = part.match(/>([A-Za-z0-9+/=]+)<\/snapshot>$/)[1]
    const snapshot = JSON.parse(Buffer.from(encoded, 'base64').toString('utf8'))
    const standardHash = require('node:crypto').createHash('sha256').update(document, 'utf8').digest('hex')
    assert.equal(snapshot.documentHash, standardHash)
    assert.match(snapshot.documentHash, /^[0-9a-f]{64}$/)

    // Build the version-1 snapshot with the former Web Crypto algorithm, independently
    // of the implementation under test, so old exports remain readable.
    snapshot.documentHash = Buffer.from(await require('node:crypto').webcrypto.subtle.digest(
      'SHA-256', new TextEncoder().encode(document)
    )).toString('hex')
    zip.file('customXml/simple-parser.xml', part.replace(encoded, Buffer.from(JSON.stringify(snapshot), 'utf8').toString('base64')))
    assert.deepEqual(plain(await word.readSimpleWord(zip.generate({ type: 'arraybuffer' }))), original)
    zip.file('word/document.xml', document.replace('中文', '正文已改'))
    await assert.rejects(() => word.readSimpleWord(zip.generate({ type: 'arraybuffer' })), /正文已修改/)
  })
}
