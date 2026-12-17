import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { stripTypeScriptTypes } from 'node:module'
const source = readFileSync(new URL('../src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue', import.meta.url), 'utf8')
// Drafts are scoped to task and item. Navigation within a cached workspace
// retains them; only a real departure needs a discard decision.
const guard = source.slice(source.indexOf('const hasPqcPieceDraftChanges ='), source.indexOf('onBeforeRouteLeave(confirmPqcPageLeave)'))
function run({ changed, answer, cached = false }) {
  const drafts = changed ? { '31:dimension': ['1.25'] } : {}
  let prompts = 0
  const { confirmPqcPieceContextSwitch, confirmPqcPageLeave } = new Function(
    'pqcNumericDraftValues', 'pqcTouchedTaskIds', 'isPqcMode', 'tagsViewStore', 'window',
    stripTypeScriptTypes(guard) +
      '\nreturn {confirmPqcPieceContextSwitch, confirmPqcPageLeave}'
  )(drafts, new Set(), { value: true }, { getCachedViews: cached ? ['Pqc'] : [] },
    { confirm: () => { prompts++; return answer } })
  assert.equal(confirmPqcPieceContextSwitch(), true)
  assert.equal(prompts, 0)
  const result = confirmPqcPageLeave({ path: '/other' }, { path: '/pqc', name: 'Pqc' })
  if (changed) assert.deepEqual(drafts['31:dimension'], ['1.25'])
  return { result, prompts }
}
test('unchanged default values do not prompt', () => assert.deepEqual(run({ changed: false }), { result: true, prompts: 0 }))
test('cancel leaving retains numeric edits', () => assert.deepEqual(run({ changed: true, answer: false }), { result: false, prompts: 1 }))
test('confirmed departure prompts once', () => assert.deepEqual(run({ changed: true, answer: true }), { result: true, prompts: 1 }))
test('cached page retains edits without a discard prompt', () => assert.deepEqual(run({ changed: true, cached: true }), { result: true, prompts: 0 }))
