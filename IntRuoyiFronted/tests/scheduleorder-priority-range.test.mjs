import { readFileSync } from 'node:fs'
import assert from 'node:assert/strict'
import test from 'node:test'

const source = readFileSync(new URL('../src/views/mes/pro/scheduleorder/index.vue', import.meta.url), 'utf8')

test('priority input limits values to the backend Integer range', () => {
  const input = source.match(/<el-input-number\s+v-model="priorityForm.priorityNo"[\s\S]*?\/>/)
  assert.ok(input)
  assert.match(input[0], /:min="1"/)
  assert.match(input[0], /:max="2147483647"/)
})

for (const [handler, formName, savingName, dialogName] of [
  ['submitPriorityAdjust', 'priorityForm', 'prioritySaving', 'priorityDialogVisible'],
  ['submitPromiseDateReset', 'promiseDateForm', 'promiseDateSaving', 'promiseDateDialogVisible']
]) {
  for (const value of [1, 2147483647, 0, -1, 1.5, 2147483648, NaN, Infinity]) {
    test(`${handler}: priority ${value} only submits when in Integer range`, async () => {
      // Execute the actual page handler with isolated dependencies; no server or database is touched.
      const match = source.match(new RegExp(`const ${handler} = async \\(\\) => \\{([\\s\\S]*?)\\n\\}`))
      assert.ok(match, `Missing page handler: ${handler}`)
      const calls = []
      const warnings = []
      let refreshes = 0
      const saving = { value: false }
      const dialog = { value: true }
      const form = { id: 1, priorityNo: value, promiseDate: '2026-12-06', reason: 'priority correction' }
      const execute = new Function(formName, savingName, dialogName, 'message', 'MesProScheduleOrderApi',
        'getScheduleOrderList', `return async () => {${match[1]}\n}`)(form, saving, dialog,
        { warning: text => warnings.push(text), success: () => {} },
        { updateScheduleOrder: async payload => calls.push(payload) }, async () => { refreshes++ })
      await execute()
      const valid = Number.isInteger(value) && value >= 1 && value <= 2147483647
      assert.equal(calls.length, valid ? 1 : 0)
      assert.equal(warnings.length, valid ? 0 : 1)
      assert.equal(refreshes, valid ? 1 : 0)
      assert.equal(dialog.value, !valid)
      assert.equal(saving.value, false)
      if (valid) assert.equal(calls[0].priorityNo, value)
    })
  }
}
