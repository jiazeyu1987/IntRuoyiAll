const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const { parse, compileScript, compileTemplate } = require('vue/compiler-sfc')

const componentDirectory = path.resolve(__dirname, '../src/views/mes/pro/processpool/components')
const source = fs.readFileSync(path.join(componentDirectory, 'pqcReviewProductionOverview.ts'), 'utf8')
const compiled = ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } })
const helperModule = { exports: {} }
new Function('exports', 'module', compiled.outputText)(helperModule.exports, helperModule)
const { productionParameters, productionParameterValue } = helperModule.exports

const { productionProgress } = helperModule.exports
assert.equal(productionProgress({ submittedQuantity: 0, requiredQuantity: 10 }), 0)
assert.equal(productionProgress({ submittedQuantity: '5.5', requiredQuantity: '10' }), 55)
assert.equal(productionProgress({ submittedQuantity: 99999, requiredQuantity: 100000 }), 99.9)
assert.equal(productionProgress({ submittedQuantity: 10, requiredQuantity: 10 }), 100)
assert.equal(productionProgress({ submittedQuantity: 11, requiredQuantity: 10 }), 100)
assert.throws(() => productionProgress({ submittedQuantity: 1, requiredQuantity: 0 }))
assert.throws(() => productionProgress({ submittedQuantity: null, requiredQuantity: 10 }))

const parameter = { parameterCode: 'TEMP', value: 0, lowerLimit: 0, upperLimit: 10 }
const signature = { signatureId: 501, signerName: '张三', signedAt: '2026-12-29 10:00:00', completedAt: '2026-12-29 09:00:00' }
const records = [{
  eventId: '9007199254740993', submittedAt: '2026-12-29 10:00:00', submitterName: '张三',
  submitterSignature: signature,
  deviceParameters: [parameter],
  materials: [{ materialCode: 'M01', materialName: '原料', deviceParameters: [{ ...parameter, textValue: '合格' }] }]
}, {
  eventId: '9007199254740994', submittedAt: '2026-12-29 11:00:00', submitterName: '李四',
  deviceParameters: [{ ...parameter, value: '5.230' }], materials: []
}]
const parameters = productionParameters({ submissions: records })
assert.equal(parameters.length, 3)
assert.equal(parameters[0].eventId, '9007199254740993')
assert.equal(parameters[0].value, 0)
assert.equal(parameters[0].submitterSignature, signature)
assert.equal(parameters[1].submitterSignature, signature)
assert.equal(parameters[2].submitterSignature, undefined)
assert.equal(parameters[1].materialCode, 'M01')
assert.equal(parameters[1].materialName, '原料')
assert.equal(parameters[2].submitterName, '李四')
assert.equal(parameters[2].value, '5.230')
assert.equal(productionParameterValue(parameter), '0')
assert.equal(productionParameterValue({ ...parameter, textValue: '合格' }), '合格')
assert.equal(productionParameterValue({ parameterCode: 'TEMP' }), '未记录')
assert.deepEqual(productionParameters({ submissions: [] }), [])
assert.equal(records[0].deviceParameters.length, 1)

for (const filename of ['PqcReviewProductionOverview.vue', 'MaterialBalance.vue', 'InputLossDetails.vue']) {
  const { descriptor, errors } = parse(fs.readFileSync(path.join(componentDirectory, filename), 'utf8'), { filename })
  assert.deepEqual(errors, [])
  const script = compileScript(descriptor, { id: filename })
  const template = compileTemplate({
    source: descriptor.template.content,
    filename,
    id: filename,
    compilerOptions: { bindingMetadata: script.bindings }
  })
  assert.deepEqual(template.errors, [])
  if (filename !== 'MaterialBalance.vue') assert.ok(!script.content.includes('request.get'))
}
console.log('PQC生产全况参数来源、零值、精确编号、缺失值、空记录及生产全况/物料平衡Vue编译检查通过')
