const { test } = require('node:test')
const assert = require('node:assert/strict')
const load = require('../helpers/load-source-module.cjs')
const base = 'src/views/dcc/registration-certificate/'
const { buildDirectory, limitPanelWidth } = load(base + 'index/directoryModel.ts')
const { cellValue, productNames, rowKey } = load(base + 'index/listModel.ts', {
  '../shared/facts': load(base + 'shared/facts.ts'),
  '../shared/state': load(base + 'shared/state.ts')
})

test('source, sequence, name and text code search retain separate ancestry and zero-certificate products', () => {
  const data = { nodes: [], details: [] }
  for (const offset of [0, 10]) {
    const branch = [offset === 0 ? '含璞慧' : '子公司', '器械', '鞘', '长鞘']
    data.nodes.push(...branch.map((name, i) => ({
      id: offset + i + 1, depth: i + 1, parentId: i ? offset + i : 0,
      name, productSequence: i === 3 ? '01' : undefined
    })))
  }
  data.details.push({ id: 1, nodeId: 4, productCode: '0313140101' },
    { id: 2, nodeId: 4, productCode: '0313140102' }, { id: 3, nodeId: 14, productCode: 'A103' })
  const tree = buildDirectory(data)
  assert.equal(tree.fullPath(4), '全部产品 / 含璞慧 / 器械 / 鞘 / 01 长鞘')
  assert.deepEqual(tree.ancestors(14), [11, 12, 13])
  for (const term of ['0313140101', '0313140102', '含璞慧'])
    assert.deepEqual([...tree.search(term)], [0, 1, 2, 3, 4])
  assert.deepEqual([...tree.search('a103')], [0, 11, 12, 13, 14])
  assert.equal(tree.search('01 长鞘').size, 9)
  assert.equal(tree.search(''), undefined)
  data.nodes[0].name = '新来源'
  data.nodes[3].parentId = 13
  const moved = buildDirectory(data)
  assert.deepEqual(moved.ancestors(4), [11, 12, 13])
  assert.equal(moved.search('含璞慧').size, 1)
  assert.deepEqual([...moved.search('0313140102')], [0, 11, 12, 13, 4])
})

test('row identity is independent of printed number, code and exemption labels', () => {
  const a = { certificateId: 12, versionId: 23, productCatalogId: 1 }
  assert.notEqual(rowKey(a), rowKey({ ...a, productCatalogId: 2 }))
  assert.notEqual(rowKey(a), rowKey({ ...a, versionId: 24 }))
  assert.notEqual(rowKey(a), rowKey({ ...a, certificateId: 13 }))
  const row = facts => ({ factsJson: JSON.stringify(facts), catalogProductCode: '00Z' })
  const fda = row({ certificateType: 'FDA', productNameEn: 'Catheter', kpNumber: 'K01', productCode: 'ABC' })
  assert.deepEqual(productNames(fda), [{ language: 'en', value: 'Catheter' }])
  assert.deepEqual(productNames({ ...fda, productName: '导管' }).map(n => n.value), ['Catheter', '导管'])
  assert.deepEqual(productNames({ ...row({certificateType:'CE'}),productName:' 备注 ' }), [{language:'zh',value:'备注'}])
  assert.deepEqual(productNames(row({certificateType:'CE',productNameEn:'  '})), [])
  assert.deepEqual(productNames({ ...row({certificateType:'DOMESTIC',productNameEn:'stale'}),productName:'血管鞘' }).map(n=>n.value), ['血管鞘'])
  assert.equal(cellValue({...fda,productName:'<b>导管</b>'},'productName'), 'Catheter\n<b>导管</b>')
  assert.equal(cellValue(fda, 'catalogProductCode'), '00Z')
  assert.equal(cellValue(fda, 'productCode'), 'ABC')
  assert.equal(cellValue(fda, 'displayNumber'), 'K01')
  assert.equal(cellValue(row({ certificateType: 'FDA', submissionType: 'EXEMPT' }), 'displayNumber'), '豁免')
  assert.equal(cellValue(row({ certificateType: 'FDA' }), 'displayNumber'), '')
  assert.equal(cellValue(row({ certificateType: 'CE', ceCertificates: [
    { certificateNo: '001' }, { certificateNo: 'REV20' }
  ] }), 'displayNumber'), '001、REV20')
  assert.equal(cellValue(row({ certificateType: 'DOMESTIC', classification: '第一类', certificateNo: '备案01' }),
    'displayNumber'), '备案01')
})

test('splitter clamps both panes to the space available', () => {
  assert.equal(limitPanelWidth(100, 1200), 270)
  assert.equal(limitPanelWidth(830, 1800), 620)
  assert.equal(limitPanelWidth(610, 820), 328)
})
