const fs = require('node:fs')
const path = require('node:path')
const assert = require('node:assert/strict')
const { test } = require('node:test')
const ts = require('typescript')
const { parse, compileTemplate } = require('vue/compiler-sfc')
const { createSSRApp, ref } = require('vue')
const { renderToString } = require('vue/server-renderer')

const filename = path.resolve(__dirname, '../../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue')
const { descriptor } = parse(fs.readFileSync(filename, 'utf8'))
const template = descriptor.template.content
assert.deepEqual(compileTemplate({ source: template, filename, id: 'equipment' }).errors, [])
const column = template.match(/<el-table-column label="检验设备"[^>]*>\s*<template #default="\{ row \}">([\s\S]*?)<\/template>\s*<\/el-table-column>/)[1]
const ast = ts.createSourceFile('panel.ts', descriptor.scriptSetup.content, ts.ScriptTarget.Latest, true)
const names = ['FRONTLINE_VISUAL_INSPECTION_LABEL', 'FRONTLINE_VISUAL_INSPECTION_VALUE',
  'FRONTLINE_OTHER_OPTION_VALUE', 'FRONTLINE_OTHER_OPTION_LABEL', 'getPqcValidationCellKey', 'isPqcValidationCellMissing', 'hasPqcEquipmentOptions', 'getPqcItemSelectionKey', 'getPqcItemSelection',
  'isPqcActiveInspectionRow', 'isPqcEquipmentSelectionReadonly', 'getUniquePqcEquipmentOptions', 'formatPqcEquipmentLabel',
  'getPqcSubmittedEquipmentNumber', 'getPqcUnconfiguredEquipmentLabel', 'getPqcSelectedEquipmentOption', 'getPqcRowEquipmentLabel',
  'getPqcCustomEquipmentText', 'isPqcCustomEquipmentSelection', 'getPqcSelectedEquipmentParameters',
  'FRONTLINE_OTHER_OPTION_VALUE', 'FRONTLINE_OTHER_OPTION_LABEL']
const methods = ast.statements.filter(s => ts.isVariableStatement(s) &&
  s.declarationList.declarations.some(d => names.includes(d.name.getText(ast))))
const code = ts.transpileModule(methods.map(s => s.getText(ast)).join('\n') + `\nreturn {${names}}`,
  { compilerOptions: { target: ts.ScriptTarget.ES2022 } }).outputText
const device = { equipmentId: 1, equipmentName: '撤压机', equipmentNumber: 'C01017' }
const patrol = { pqcTaskId: 2, taskStatus: 'PENDING' }
async function renderCell(task, options, selection, active = false, inspectionTool = '目测') {
  const row = { taskOption: task, item: { key: 'A', inspectionTool, equipmentOptions: options } }
  const activePqcTaskOption = ref(active ? task : { pqcTaskId: 1 })
  const selections = { '1:A': { selectedEquipmentNumber: '另一行设备' }, '2:A': selection }
  const helpers = new Function('activePqcTaskOption', 'pqcItemSelections', 'pqcMissingInspectionCell', code)(activePqcTaskOption, selections, ref())
  const app = createSSRApp({ template: column, setup: () => ({ ...helpers, row,
    pqcSelectedTaskReadonly: active && ['SUBMITTED', 'CONFIRMED'].includes(task.taskStatus),
    pqcSubmitResultUncertain: false }) })
  app.component('el-button', { template: '<button><slot /></button>' })
  return renderToString(app)
}

test('visual rows show visual inspection and pending task rows offer equipment selection', async () => {
  assert.match(await renderCell(undefined, []), />目测</)
  assert.match(await renderCell(patrol, [], undefined, false, '手感'), />手感</)
  const uncreated = await renderCell(undefined, [device])
  assert.doesNotMatch(uncreated, /撤压机|C01017/)
  const html = await renderCell(patrol, [device])
  assert.match(html, /data-pqc-equipment-select/)
  assert.match(html, /撤压机 \/ C01017/)
  assert.doesNotMatch(html, /另一行设备/)
  assert.match(html, /<option value="__FRONTLINE_VISUAL_INSPECTION__">目测<\/option>/)
})

test('historical rows with no saved equipment show the missing record explicitly', async () => {
  const submitted = { ...patrol, taskStatus: 'SUBMITTED', submittedInspection: { items: [{ itemCode: 'A' }] } }
  const returned = { ...patrol, returnedSubmission: { pqc: { items: [{ itemCode: 'A' }] } } }
  for (const task of [submitted, returned]) {
    const html = await renderCell(task, [])
    assert.match(html, />未记录</)
    assert.doesNotMatch(html, />目测</)
  }
})

test('equipment choices and manual input remain tied to the patrol row', async () => {
  const options = [device, { equipmentId: 2, equipmentName: '撤压机', equipmentNumber: 'C01018' }]
  assert.match(await renderCell(patrol, options), /撤压机 \/ C01017/)
  assert.match(await renderCell(patrol, options, { selectedEquipmentNumber: '手填设备' }), /value=\"手填设备\"[\s\S]*data-pqc-custom-equipment-input/)
  assert.match(await renderCell(patrol, options, { selectedEquipmentId: 2, selectedEquipmentNumber: 'C01018' }), /<select[^>]*value=\"2\"/)
  assert.match(await renderCell(patrol, options, { selectedEquipmentId: 2 }, true), /data-pqc-equipment-select/)
})

test('submitted and confirmed rows show the saved equipment without enabling edits', async () => {
  for (const taskStatus of ['SUBMITTED', 'CONFIRMED']) {
    const task = { ...patrol, taskStatus, submittedInspection: { items: [
      { itemCode: 'B', selectedEquipmentNumber: '其他项目' }, { itemCode: 'A', selectedEquipmentNumber: 'C01017' }
    ] } }
    const html = await renderCell(task, [device], { selectedEquipmentNumber: '旧草稿' }, true)
    assert.match(html, /撤压机 \/ C01017/)
    assert.doesNotMatch(html, /旧草稿|其他项目|<select/)
    const withoutCurrentOption = await renderCell(task, [])
    assert.match(withoutCurrentOption, /C01017/)
    assert.doesNotMatch(withoutCurrentOption, /<select/)
  }
})
