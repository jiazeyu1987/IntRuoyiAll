const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const test = require('node:test')
const vm = require('node:vm')
const ts = require('typescript')

const page = fs.readFileSync(
  path.join(__dirname, '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'),
  'utf8'
)
const start = page.indexOf('const resolveCorrectionMaterialNames = async')
const end = page.indexOf('const resolvePqcItemSnapshotDetails', start)
assert.ok(start >= 0 && end > start)
const placeholder = page.slice(page.indexOf('const isPlaceholderMaterialName ='), page.indexOf('const resolveSubmittedMaterialName ='))
const source = ts.transpileModule(placeholder + page.slice(start, end), {
  compilerOptions: { target: ts.ScriptTarget.ES2022, module: ts.ModuleKind.None }
}).outputText

function setup(getItemNames, cached = {}, getItem) {
  const cache = { value: cached }
  const context = vm.createContext({
    MdItemApi: { getItemNames, getItem },
    submissionMaterialNameCache: cache,
    resolveProductionMaterialRows: (row) => row.materialDetails
  })
  vm.runInContext(source + '\nthis.enrich = enrichSubmissionMaterialNames; this.resolveNames = resolveCorrectionMaterialNames', context)
  return { enrich: context.enrich, resolveNames: context.resolveNames, cache }
}

test('deduplicates missing materials into one batch and reuses cached names', async () => {
  let calls = 0
  const { enrich, cache } = setup(async (ids) => {
    calls++
    assert.deepEqual(Array.from(ids), [11, 12])
    return { 11: '弹簧', 12: '导管' }
  }, { 13: '已有名称' })
  const rows = [{ materialDetails: [
    { materialId: 11 }, { materialId: 11 }, { materialId: 12, materialName: '物料12' },
    { materialId: 13 }, { materialId: 14, materialName: '已记录名称' }
  ] }]
  await enrich(rows)
  await enrich(rows)
  assert.equal(calls, 1)
  assert.equal(cache.value['11'], '弹簧')
  assert.equal(cache.value['12'], '导管')
})

test('does not request names when all material snapshots are complete', async () => {
  const { enrich } = setup(() => assert.fail('unexpected name lookup'))
  await enrich([{ materialDetails: [{ materialId: 11, materialName: '弹簧' }] }])
  await enrich([])
})

test('missing batch result fails without caching a partial result', async () => {
  const { enrich, cache } = setup(async () => ({ 11: '弹簧' }))
  await assert.rejects(
    enrich([{ materialDetails: [{ materialId: 11 }, { materialId: 12 }] }]),
    /报工物料缺少真实名称，不能展示明细，请核对物料主数据/
  )
  assert.deepEqual(cache.value, {})
})

for (const name of ['物料名称未记录', '物料 12']) {
  test(`rejects placeholder ${name} in both report display and correction`, async () => {
    const { enrich, resolveNames, cache } = setup(
      async () => ({ 11: '弹簧', 12: name }), { 13: '已有名称' }, async () => ({ name })
    )
    await assert.rejects(enrich([{ materialDetails: [{ materialId: 11 }, { materialId: 12 }] }]), /不能展示明细/)
    assert.deepEqual(cache.value, { 13: '已有名称' })
    await assert.rejects(resolveNames([{ materialId: 12 }]), /不能修改/)
  })
}

test('lookup failure propagates to the page error handler', async () => {
  const failure = new Error('物料服务不可用')
  const { enrich } = setup(async () => { throw failure })
  await assert.rejects(enrich([{ materialDetails: [{ materialId: 11 }] }]), (e) => e === failure)
})
