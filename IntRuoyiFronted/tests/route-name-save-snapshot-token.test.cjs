const { readFileSync } = require('node:fs')
const { test } = require('node:test')
const assert = require('node:assert/strict')
const source = readFileSync('src/views/mes/pro/route/RouteFlowGraphDesigner.vue', 'utf8').replace(/\r\n/g, '\n')
const body = source.match(/const acknowledgeRouteNameDraftSave = \([\s\S]*?\) => \{([\s\S]*?)\n\}\n\ndefineExpose/)[1]
const acknowledge = new Function('selectedProcessRouteConfigCache', 'sameRouteProcessId', 'routeVersionId', 'previousRouteSnapshotSha256', 'routeSnapshotSha256', body)
const apply = (cache, previous, next, id = 7) => acknowledge(cache, (a, b) => String(a) === String(b), id, previous, next)
const makeCache = () => ({ value: { productionProcessConfigSnapshot: { routeVersionId: 7, routeSnapshotSha256: 'loaded', productionProcessConfigs: [{ coefficient: 2 }] } } })
test('own name save advances token without discarding local config', () => {
 const cache = makeCache(); const draft = cache.value.productionProcessConfigSnapshot.productionProcessConfigs
 apply(cache, 'loaded', 'own-save')
 assert.equal(cache.value.productionProcessConfigSnapshot.routeSnapshotSha256, 'own-save')
 assert.equal(cache.value.productionProcessConfigSnapshot.productionProcessConfigs, draft)
})
test('external update before name save keeps stale token for CAS rejection', () => {
 const cache = makeCache(); apply(cache, 'external', 'own-save')
 assert.equal(cache.value.productionProcessConfigSnapshot.routeSnapshotSha256, 'loaded')
})
test('external update after own save still mismatches next CAS', () => {
 const cache = makeCache(); apply(cache, 'loaded', 'own-save')
 assert.notEqual(cache.value.productionProcessConfigSnapshot.routeSnapshotSha256, 'external-after-save')
})
test('another version or invalid receipt cannot advance token', () => {
 const cache = makeCache(); apply(cache, 'loaded', 'other', 8); apply(cache, 'loaded', '')
 assert.equal(cache.value.productionProcessConfigSnapshot.routeSnapshotSha256, 'loaded')
})
