const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { parse } = require('vue/compiler-sfc')

const file = path.join(__dirname, '../../src/views/bpm/processInstance/detail/ProcessInstanceOperationButton.vue')
const { descriptor } = parse(fs.readFileSync(file, 'utf8'))
const condition = descriptor.template.content.match(/:visible="popOverVisible\.cancel"[\s\S]*?v-if="([\s\S]*?)"/)[1]
const visible = new Function('checkPermi', 'userId', 'processInstance', 'isEndProcessStatus', 'isDccControlledFileProcess', `return (${condition})`)

test('applicant cancellation requires the same permission as the backend endpoint', () => {
  for (const allowed of [false, true]) {
    const checkPermi = permissions => {
      assert.deepEqual(permissions, ['bpm:process-instance:cancel'])
      return allowed
    }
    assert.equal(visible(checkPermi, 22, { startUser: { id: 22 }, status: 1 }, s => s !== 1, false), allowed)
  }
})

test('cancellation permission does not bypass applicant, running status or controlled-file restrictions', () => {
  assert.equal(visible(() => true, 23, { startUser: { id: 22 }, status: 1 }, s => s !== 1, false), false)
  assert.equal(visible(() => true, 22, { startUser: { id: 22 }, status: 2 }, s => s !== 1, false), false)
  assert.equal(visible(() => true, 22, { startUser: { id: 22 }, status: 1 }, s => s !== 1, true), false)
})
