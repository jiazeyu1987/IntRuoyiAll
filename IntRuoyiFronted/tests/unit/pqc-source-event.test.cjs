const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const vm = require('node:vm')
const exportsObject = {}
const code = ts.transpileModule(fs.readFileSync(path.resolve(__dirname, '../../src/views/mes/pro/processpool/components/pqcSourceEvent.ts'), 'utf8'), { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
vm.runInNewContext(code, { exports: exportsObject })
const { matchesPqcSourceEvent } = exportsObject
test('focus matches actual submitted event identities including grouped records', () => {
  assert.equal(matchesPqcSourceEvent({ submittedEventId: 160 }, '160'), true)
  assert.equal(matchesPqcSourceEvent({ submittedEventId: 159, submittedEventIds: [159, 160] }, 160), true)
  assert.equal(matchesPqcSourceEvent({ submittedEventId: 159 }, 160), false)
  assert.equal(matchesPqcSourceEvent({ pqcTaskId: 160, productionEventId: 160, eventId: 160 }, 160), false)
  assert.equal(matchesPqcSourceEvent({}, 'undefined'), false)
})
