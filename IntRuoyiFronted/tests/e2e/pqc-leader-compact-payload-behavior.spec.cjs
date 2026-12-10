const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const ts = require('typescript')

const source = fs.readFileSync(path.resolve(__dirname,
  '../../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'), 'utf8').replace(/\r\n/g, '\n')
const helpers = source.slice(source.indexOf('const parsePqcOriginalPayload ='),
  source.indexOf('const resolvePqcPayloadPair ='))
const resolver = source.slice(source.indexOf('const resolvePqcItemSnapshotDetails ='),
  source.indexOf('const pqcDetailRows ='))
const context = {
  parseExactIntegerJson: JSON.parse,
  isRecord: value => value !== null && typeof value === 'object' && !Array.isArray(value),
  activeLeaderTab: { value: 'PQC' }, console
}
vm.createContext(context)
vm.runInContext(ts.transpileModule(helpers + resolver + '\nglobalThis.resolveItems = resolvePqcItemSnapshotDetails', {
  compilerOptions: { target: ts.ScriptTarget.ES2022 }
}).outputText, context)
const snapshot = (code, loss) => JSON.stringify({
  scrapQuantity: loss,
  pqcItemDetails: [{ itemCode: code, itemName: code, selectedEquipmentNumber: 'EQ-1',
    standardText: '10±1', inspectionMethod: '实测', sampleValues: ['9.5', '10.0'], itemResult: 'PASS' }]
})
const first = snapshot('A', 1)
const second = snapshot('B', 2)
const single = context.resolveItems({ originalPayloadJson: first })
assert.deepEqual(JSON.parse(JSON.stringify(single)), JSON.parse(JSON.stringify(context.resolveItems({
  originalPayloadJson: first, groupedOriginalPayloadJsons: [first]
}))), 'Single-member display must remain identical without a duplicate snapshot')
const grouped = context.resolveItems({ originalPayloadJson: first, groupedOriginalPayloadJsons: [first, second] })
assert.equal(grouped.length, 2)
assert.equal(grouped[0].itemCode, 'A')
assert.equal(grouped[1].itemCode, 'B')
assert.equal(grouped[1].lossQuantity, 2)
assert.equal(grouped[1].selectedEquipmentNumber, 'EQ-1')
assert.equal(grouped[1].standardText, '10±1')
assert.equal(grouped[1].inspectionMethod, '实测')
assert.equal(grouped[1].sampleValues.join(','), '9.5,10.0')
assert.equal(grouped[1].itemResult, 'PASS')
console.log('PASS compact PQC snapshots preserve single/group detail fields and measured values')
