const fs = require('node:fs'), vm = require('node:vm'), assert = require('node:assert/strict'), ts = require('typescript')
const { watchEffect, reactive, nextTick } = require('vue')
const permissions = reactive(new Set(['read'])), output = {}
const styles = []
const document = { createElement: () => ({}), head: { appendChild: style => styles.push(style) } }
const source = fs.readFileSync('src/directives/permission/hasPermi.ts', 'utf8').replace(/^import .*$/gm, '')
vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText, { exports: output, document, watchEffect, useI18n: () => ({ t: x => x }), useUserStore: () => ({ permissions }), requiresExplicitErpGrant: p => p.startsWith('erp:'), WeakMap, Array, Error })
let d
output.hasPermi({ directive: (_, value) => { d = value } })
const attrs = new Set()
const el = { setAttribute: key => attrs.add(key), removeAttribute: key => attrs.delete(key), style: { display: 'inline-flex' }, parentNode: { removeChild: () => { throw Error('Vue node removed') } } }
;(async () => {
 assert.match(styles[0].textContent, /display: none !important/)
 d.beforeMount(el, { value: ['read'] }); assert.equal(el.style.display, 'inline-flex')
 permissions.clear(); await nextTick(); assert.equal(attrs.has('data-has-permi-denied'), true)
 el.style.display = 'none'; permissions.add('read'); await nextTick(); assert.equal(el.style.display, 'none'); assert.equal(attrs.has('data-has-permi-denied'), false)
 d.updated(el, { value: ['write'] }); assert.equal(attrs.has('data-has-permi-denied'), true)
 permissions.add('*:*:*'); await nextTick(); assert.equal(el.style.display, 'none')
 d.updated(el, { value: ['erp:read'] }); assert.equal(attrs.has('data-has-permi-denied'), true)
 d.beforeUnmount(el); permissions.add('erp:read'); await nextTick(); assert.equal(attrs.has('data-has-permi-denied'), true)
 assert.throws(() => d.beforeMount(el, { value: [] }))
 console.log('PASS: logout reactivity, restoration, binding update, ERP wildcard boundary, disposal')
})().catch(e => { console.error(e); process.exitCode = 1 })

// Exercise actual Vue reconciliation: permission revocation followed by a keyed insertion and teardown.
const { createRenderer, h, withDirectives, ref } = require('vue')
const node = type => ({ setAttribute(key) { this[key] = '' }, removeAttribute(key) { delete this[key] }, type, children: [], parent: null, style: { display: '' } })
const renderer = createRenderer({
 createElement: node, createText: node, createComment: node,
 setText() {}, setElementText() {}, patchProp() {},
 parentNode: n => n.parent, nextSibling: n => n.parent?.children[n.parent.children.indexOf(n) + 1] || null,
 insert(n, parent, anchor = null) {
  if (anchor && anchor.parent !== parent) throw Error('insertBefore anchor detached')
  if (n.parent) n.parent.children.splice(n.parent.children.indexOf(n), 1)
  parent.children.splice(anchor ? parent.children.indexOf(anchor) : parent.children.length, 0, n); n.parent = parent
 },
 remove(n) { if (n.parent) n.parent.children.splice(n.parent.children.indexOf(n), 1); n.parent = null }
})
;(async () => {
 permissions.add('render')
 const changed = ref(false), errors = [], root = node('root')
 const app = renderer.createApp({ render: () => h('div', changed.value
  ? [h('span', { key: 'new' }), withDirectives(h('button', { key: 'button' }), [[d, ['render']]])]
  : [withDirectives(h('button', { key: 'button' }), [[d, ['render']]])]) })
 app.config.errorHandler = e => errors.push(e)
 app.mount(root)
 permissions.delete('render'); await nextTick()
 changed.value = true; await nextTick()
 app.unmount(); await nextTick()
 assert.deepEqual(errors, [])
 assert.equal(root.children.length, 0)
 console.log('PASS: real Vue keyed reconciliation and logout teardown')
})().catch(e => { console.error(e); process.exitCode = 1 })
