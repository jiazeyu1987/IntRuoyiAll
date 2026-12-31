const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const ts = require('typescript')
const Vue = require('vue')
const { parse } = require('vue/compiler-sfc')
const { renderToString } = require('vue/server-renderer')

const read = file => fs.readFileSync(path.resolve(__dirname, '../../src', file), 'utf8')
const dir = 'views/mes/pro/edhr/'
const { descriptor, errors } = parse(read(dir + 'FieldAuditDetailPage.vue'))
assert.deepEqual(errors, [])

// Exercise the page's actual template and computed properties without mounting a router or fetching records.
function evaluate(source, bindings, names) {
  const ast = ts.createSourceFile('page.ts', source, ts.ScriptTarget.Latest, true)
  const statements = ast.statements.filter(s => !ts.isImportDeclaration(s))
    .map(s => s.getText(ast)).join('\n')
  const js = ts.transpileModule(statements, { compilerOptions: {
    module: ts.ModuleKind.CommonJS, target: ts.ScriptTarget.ES2022
  } }).outputText
  return Function('exports', ...Object.keys(bindings), js + '\nreturn {' + names + '}')({}, ...Object.values(bindings))
}
const { formatDate } = evaluate(read('utils/formatTime.ts'), { dayjs: require('dayjs') }, 'formatDate')
const { formatEdhrDateTime } = evaluate(read(dir + 'shared/dateTime.ts'), { formatDate }, 'formatEdhrDateTime')
const render = Vue.compile(descriptor.template.content)
async function view(signature, changedAt) {
  const empty = () => {}
  const values = evaluate(descriptor.scriptSetup.content, {
    ref: Vue.ref, computed: Vue.computed, useRoute: empty, useRouter: empty, useMessage: empty,
    watch: empty, onMounted: empty, defineOptions: empty, EDHR_HASH_STATUS_LABEL_MAP: {},
    EDHR_HASH_STATUS_TAG_TYPE_MAP: {}
  }, [
    'loading', 'verifyLoading', 'loadError', 'verificationError', 'detail', 'isDraft', 'credentialLabel',
    'fieldAuditDetailTechnicalEvidenceNames', 'FIELD_CHANGE_ACTION_LABEL', 'FIELD_CHANGE_ACTION_CODE',
    'handleVerify', 'backToPage', 'resolveHashStatusType', 'resolveHashStatusLabel'
  ])
  values.detail.value = { auditBatch: { changedAt }, signature, items: [] }
  const app = Vue.createSSRApp({ render, setup: () => ({ ...values, formatEdhrDateTime }) })
  for (const name of ['ContentWrap', 'el-button', 'el-dialog', 'Icon', 'el-alert', 'el-tag', 'el-table',
    'el-table-column', 'ReadableData', 'el-collapse', 'el-collapse-item', 'el-descriptions', 'el-descriptions-item']) {
    app.component(name, {
      inheritAttrs: false,
      setup(_, { slots, attrs }) {
        return () => Vue.h('span', [attrs.label, name === 'el-table' ? null : slots.default?.()])
      }
    })
  }
  const link = parse(read('views/signature-governance/components/SignatureTimeLink.vue')).descriptor
  const { signatureRecordSignedAt, formatSignatureLinkText } = evaluate(
    read('views/signature-governance/components/signatureRecordEvidence.ts'), {}, 'signatureRecordSignedAt,formatSignatureLinkText')
  app.component('SignatureTimeLink', {
    props: ['signatureId', 'signer', 'signedAt', 'completedAt', 'showSigner'],
    setup(props) {
      return evaluate(link.scriptSetup.content, {
        defineProps: () => props, withDefaults: value => value, ref: Vue.ref, computed: Vue.computed,
        watch: Vue.watch, signatureRecordSignedAt, formatSignatureLinkText
      }, 'completionText,visible,signatureRecordSignedAt')
    },
    render: Vue.compile(link.template.content)
  })
  app.directive('hasPermi', {})
  app.directive('loading', {})
  app.config.warnHandler = message => { throw new Error(message) }
  return (await renderToString(app)).replace(/<[^>]+>/g, '').replace(/\s+/g, ' ').trim()
}

const formal = { signatureId: 501, actorName: '甲', passwordVerified: true, signedAt: '2026-12-24T10:30:15' }
test('PIN 和跨日完成时间与变更时间、服务器签署时间分别展示', async () => {
  const text = await view({ ...formal, signatureMode: 'PIN', businessOccurredAt: '2026-12-23T20:22:01' },
    '2026-12-24T10:30:16')
  assert.match(text, /变更时间\s*2026-12-24 10:30:16/)
  assert.match(text, /签署时间\s*2026-12-24 10:30:15/)
  assert.match(text, /实际完成时间\s*2026-12-23 20:22:01/)
  assert.match(text, /PIN 码已验证/)
  assert.doesNotMatch(text, /密码验证|密码已验证/)
})
test('未选完成时间时按电子签名时间展示，变更时间保持原值', async () => {
  const text = await view({ ...formal, signatureMode: 'PASSWORD' })
  assert.match(text, /密码已验证/)
  assert.match(text, /变更时间\s*--/)
  assert.match(text, /签署时间\s*2026-12-24 10:30:15/)
  assert.match(text, /实际完成时间\s*2026-12-24 10:30:15/)
})
test('草稿显示会话保存，不能显示为正式签名或凭据失败', async () => {
  const text = await view({ ...formal, signatureMode: 'DRAFT_SESSION', passwordVerified: false }, formal.signedAt)
  assert.match(text, /草稿会话保存（未电子签名）/)
  assert.match(text, /保存时间\s*2026-12-24 10:30:15/)
  assert.match(text, /活动编号\s*501/)
  assert.doesNotMatch(text, /未通过|签名人|签名编号|签署时间|实际完成时间|凭据验证/)
})
test('凭据未通过和缺少签名证据分别提示', async () => {
  assert.match(await view({ ...formal, signatureMode: 'PIN', passwordVerified: false }), /PIN 码未通过/)
  const missing = await view(undefined)
  assert.match(missing, /缺少签名证据/)
  assert.doesNotMatch(missing, /已验证|草稿会话保存/)
})
