const fs = require('node:fs')
const assert = require('node:assert/strict')
const root = '../IntRuoyiBackend/yudao-module-mes/src/main/resources/mapper/pro/processpool/'
const timeline = fs.readFileSync(root + 'MesProProcessPoolTimelineReadMapper.xml', 'utf8')
const detail = fs.readFileSync(root + 'MesProcessPoolActiveOrderDetailReadMapper.xml', 'utf8')
const fragment = (xml, id) => {
  const match = xml.match(new RegExp(`<sql id="${id}">([\\s\\S]*?)</sql>`))
  assert.ok(match, `Missing SQL fragment: ${id}`)
  return match[1].trim()
}
const expandIdentity = (xml, sql) => sql.replaceAll('<include refid="ProductionLeaderCorrectionIdentity"/>',
  fragment(xml, 'ProductionLeaderCorrectionIdentity'))
const scoped = fragment(timeline, 'ScopedSubmissionReviewRows')
const projection = scoped.match(/CASE WHEN[\s\S]*?END AS review_status,/)
assert.ok(projection, 'Missing timeline review status')
const expected = expandIdentity(timeline, projection[0].replace(/ AS review_status,$/, ''))
  .replaceAll('ranked_review.', 'latest_review.').replaceAll('review_event.', 'pool_event.')
const normalize = value => value.replace(/\s+/g, ' ').trim()
const actual = expandIdentity(detail, fragment(detail, 'EffectiveSubmissionReviewStatus'))
assert.equal(normalize(actual), normalize(expected))
assert.match(actual, /latest_review\.review_status = 'APPROVED' AND latest_review\.leader_type = 'PRODUCTION'/)
assert.match(actual, /'APPROVED_PRODUCTION_CORRECTION'/)
assert.equal((detail.match(/<include refid="EffectiveSubmissionReviewStatus"\/> AS reviewStatus/g) || []).length, 2)
const joins = fragment(detail, 'LatestReviewJoins')
assert.match(joins, /SELECT id, tenant_id, event_id, leader_user_id, leader_type, review_signature_id/)
assert.match(joins, /review_log\.leader_type,/)
for (const id of ['FormalActiveOrderDetailRead', 'selectEventPartiesByEventIds']) {
  const query = detail.split(' id="' + id + '"')[1]?.split(/<\/(?:sql|select)>/)[0]
  assert.match(query, /<include refid="LatestReviewJoins"\/>/, id)
}
for (const alias of ['ranked_review.', 'review_event.']) assert.ok(!actual.includes(alias))
console.log('PASS: both detail review projections match Timeline correction, superseded review and handoff facts with complete aliases')
