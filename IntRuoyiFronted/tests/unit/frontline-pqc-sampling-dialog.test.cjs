const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const ts = require('typescript')
const vue = require('vue')
const { parse, compileScript } = require('vue/compiler-sfc')

const filename = 'src/views/mes/pro/feedback/FrontlinePqcSamplingDialog.vue'
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'), { filename })
const script = compileScript(descriptor, { id: 'sampling' })

function load(source, resolve) {
  const exports = {}
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022 }
  })
  new Function('exports', 'require', outputText)(exports, resolve)
  return exports
}

const sampling = load(fs.readFileSync('src/utils/qcSampling.ts', 'utf8'))
function dialog(getSamplingTable) {
  const imports = {
    vue: { ...vue, onDeactivated() {} },
    '@/utils/qcSampling': sampling,
    '@/api/mes/qc/sampling': { getSamplingTable }
  }
  const component = load(script.content, (name) => imports[name]).default
  return component.setup({ quantity: 3819 }, { expose() {} })
}

function row(minQuantity, maxQuantity, codes) {
  const levels = ['S1', 'S2', 'S3', 'S4', 'I', 'II', 'III']
  const samples = Object.fromEntries(levels.map((level, i) => [level, { sampleCode: codes[i] }]))
  return { minQuantity, maxQuantity, samples }
}

test('PQC table groups ranges by level and shows adjusted sizes for the selected quantity', async () => {
  const state = dialog(async () => [
    row(1201, 3200, 'CDEGHKL'),
    row(3201, 10000, 'CDFGJLM'),
    row(10001, 35000, 'CDFHKMN')
  ])
  await state.open()
  assert.equal(state.groups.value.length, 7)
  const s3 = state.groups.value.find(group => group.level === 'S3')
  assert.deepEqual(s3.rows.map(r => [r.min, r.max, r.code]), [[1201, 3200, 'E'], [3201, 35000, 'F']])
  state.onlyCurrent.value = true
  const sizes = state.groups.value.map(group => {
    assert.equal(group.rows.length, 1)
    assert.equal(group.rows[0].cells.length, 26)
    return group.rows[0].cells.find(cell => cell.aql === 0.4).size
  })
  assert.deepEqual(sizes, [32, 32, 32, 32, 125, 200, 315])
})

test('out-of-range AQL is identified on its cell and a failed reload clears old data', async () => {
  let table = [row(500001, null, 'DEHKNQR')]
  const state = dialog(async () => table)
  await state.open()
  const cells = state.groups.value.at(-1).rows[0].cells
  assert.match(cells.find(cell => cell.aql === 0.015).error, /超出标准字码范围/)
  assert.equal(cells.find(cell => cell.aql === 0.025).size, 2000)
  table = []
  await state.open()
  assert.match(state.error.value, /未获取到抽样标准数据/)
  assert.equal(state.groups.value.length, 0)
})
