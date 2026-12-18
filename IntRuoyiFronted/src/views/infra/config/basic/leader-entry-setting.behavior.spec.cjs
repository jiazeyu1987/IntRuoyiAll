const assert = require('node:assert/strict')
const { test } = require('node:test')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const ts = require('typescript')
const { ref, computed, watch, nextTick } = require('vue')
const { parse } = require('vue/compiler-sfc')

const source = readFileSync(join(__dirname, 'components/LeaderEntrySetting.vue'), 'utf8')
const script = parse(source).descriptor.scriptSetup.content
const js = ts.transpileModule(script.slice(script.indexOf('const props')), {
  compilerOptions: { target: ts.ScriptTarget.ES2020 }
}).outputText
const enabled = { productionRequired: true, packagingRequired: true }
function panel({ canUpdate = true, read = async () => enabled, result = true } = {}) {
  const writes = [], messages = [], authContextRevision = ref(0)
  const deps = {
    ref, computed, watch, authContextRevision, defineProps: () => ({ canUpdate }),
    useMessage: () => ({ success: text => messages.push(text) }), toChineseErrorMessage: text => text,
    getLeaderEntrySetting: read, updateLeaderEntrySetting: async data => { writes.push(data); return result },
    onActivated() {}, onDeactivated() {}, onBeforeUnmount() {}
  }
  const state = new Function(...Object.keys(deps), js + '\nreturn { draft, saved, canSave, save, error }')(...Object.values(deps))
  return { ...state, writes, messages, authContextRevision }
}

test('each switch saves independently; unchanged and read-only settings cannot be submitted', async () => {
  for (const key of Object.keys(enabled)) {
    for (const canUpdate of [true, false]) {
      const page = panel({ canUpdate })
      await nextTick()
      await page.save()
      assert.equal(page.writes.length, 0)
      page.draft.value[key] = false
      assert.equal(page.canSave.value, canUpdate)
      await page.save()
      assert.deepEqual(page.writes, canUpdate ? [{ ...enabled, [key]: false }] : [])
      assert.equal(page.canSave.value, false)
    }
  }
})

test('failed save is not reported as success; an invalid tenant response clears editable state', async () => {
  let config = enabled
  const page = panel({ read: async () => config, result: false })
  await nextTick()
  page.draft.value.productionRequired = false
  await page.save()
  assert.equal(page.messages.length, 0)
  assert.deepEqual(page.saved.value, enabled)
  assert.match(page.error.value, /保存失败/)
  config = { packagingRequired: false }
  page.authContextRevision.value++
  assert.equal(page.draft.value, undefined)
  await nextTick()
  assert.match(page.error.value, /配置无效/)
  assert.equal(page.canSave.value, false)
})
