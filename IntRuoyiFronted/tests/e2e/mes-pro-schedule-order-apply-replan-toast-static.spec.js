// Manual replan now executes directly; exercise the real handler instead of the retired drawer.
const { test } = require('node:test')
const assert = require('node:assert/strict')
const { cases, source } = require('../helpers/manual-replan-cases.cjs')
assert.doesNotMatch(source, /replanDrawerVisible|replanStartDateDialogVisible|replanSettingsDialogVisible|autoOpenReplan/)
test('direct replan: success', cases.success)
test('direct replan: partial', cases.partial)
test('direct replan: unapplied', cases.unapplied)
test('direct replan: refreshFailure', cases.refreshFailure)
