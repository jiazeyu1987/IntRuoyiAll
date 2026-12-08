import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import ts from 'typescript'
const read = path => readFileSync(new URL(path, import.meta.url), 'utf8')
const source = read('../src/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue')
const section = (start, end) => source.slice(source.indexOf(start), source.indexOf(end, source.indexOf(start)))
const context = {
    requiresOwnProductionReturnCorrection: () => false,
  isRecord: value => value && typeof value === 'object',
  optionalCorrectionNumber: value => value === undefined ? undefined : Number(value),
  normalizeSubmissionArray: value => value || [],
  resolveSubmittedMaterialName: value => value.materialName,
  toCorrectionParameterRow: value => value,
  resolveCorrectionMaterialDevices: () => [], correctionParameterRows: () => [],
  correctionForm: { outputQuantity: 2, lossDetails: [], deviceParameterReadings: [] },
  correctionEvent: { value: { id: 7 } },
  requirePositiveNumber: value => value,
  requireCorrectionAuditFields: () => ({ changeReason: 'correction', signaturePassword: 'test' })
}
const code = read('../src/utils/exactJavaLong.ts').replace('export ', '') +
  read('../src/utils/exactIntegerJson.ts').replace('export ', '') +
  section('const toProductionMaterialRow =', 'const mergeSubmittedMaterialIdentity =') +
  section('const buildProductionCorrectionRequest =', 'const buildPqcCorrectionRequest =') +
  '\nglobalThis.parse = parseExactIntegerJson; globalThis.row = toProductionMaterialRow; globalThis.build = buildProductionCorrectionRequest;'
runInNewContext(ts.transpileModule(code, { compilerOptions: { target: ts.ScriptTarget.ES2020 } }).outputText, context)
test('large material IDs survive snapshot, editable row and correction request without rounding', () => {
  for (const identity of ['2121333283992751767', '2121333283992751768', '9223372036854775807']) {
    const parsed = context.parse(`{"materialId":${identity},"outputQuantity":3,"lossQuantity":0}`)
    const row = context.row(parsed)
    row.outputQuantity = 2
    context.correctionForm.materialDetails = [row]
    assert.equal(row.materialId, identity)
    assert.equal(context.build().materialDetails[0].materialId, identity)
    assert.throws(() => context.row({ ...parsed, materialId: Number(identity) }), /不是精确标识/)
  }
})
