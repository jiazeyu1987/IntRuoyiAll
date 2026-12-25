import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
const read = path => readFileSync(new URL('../../' + path, import.meta.url), 'utf8')
const base = 'IntRuoyiFronted/src/views/dcc/registration-certificate/'
const detail = read(base + 'detail/index.vue')
const evidence = read(base + 'history/EvidencePanel.vue')
assert.match(detail, /const canDirectDownload[\s\S]*?canDownloadRegistrationFiles\.value && downloadAuthorizedFileIds\.value\.has/)
assert.match(detail, /const downloadAttachment = async[\s\S]*?if \(!canDownloadRegistrationFiles\.value\) \{[\s\S]*?return\s*\}/)
assert.match(detail, /if \(!canDownloadRegistrationFiles\.value \|\| businessFileIds\.length === 0\)/)
assert.match(evidence, /v-if="canDownload && authorizedFileIds\.has\(String\(row\.id\)\)"/)
for (const source of [detail, evidence]) assert.doesNotMatch(source, /申请下载|requestDownload|openDownloadRequest|submitRegistrationCertificateAccessRequest/)
console.log('registration certificate per-file authorized download UI contract passed')
