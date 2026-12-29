const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const root = process.cwd()
const source = fs
  .readFileSync(
    path.join(root, 'src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue'),
    'utf8'
  )
  .replace(/\r\n/g, '\n')

const rootStart = source.indexOf('<section')
const rootOpenEnd = source.indexOf('>', rootStart)
const rootOpenTag =
  rootStart >= 0 && rootOpenEnd > rootStart ? source.slice(rootStart, rootOpenEnd) : ''
const scriptStart = source.indexOf('\n<script')
const signatureModalBlock = source.match(/<ElectronicSignatureDialog\s+v-if="pqcSignatureDialogVisible"[\s\S]*?<\/ElectronicSignatureDialog>/)[0]
const signatureModalIndex = source.indexOf(signatureModalBlock)
const signatureDialogDataIndex = source.indexOf('data-pqc-signature-dialog')
assert.ok(rootStart >= 0, 'PQC panel template must have a root section.')
assert.match(
  rootOpenTag,
  /ref="frontlinePanelRef"[\s\S]*data-pqc-fullscreen-root/,
  'PQC browser fullscreen root must expose a stable data-pqc-fullscreen-root selector.'
)
assert.match(
  rootOpenTag,
  /class="frontline-operator-panel"/,
  'PQC fullscreen root must remain the operator panel, not a nested child or body overlay.'
)
assert.ok(
  signatureModalIndex > rootStart && signatureModalIndex < scriptStart,
  'PQC submit signature modal must be rendered inside the fullscreen root template subtree.'
)
assert.ok(
  signatureDialogDataIndex > signatureModalIndex && signatureDialogDataIndex < scriptStart,
  'PQC submit signature modal must keep a stable data-pqc-signature-dialog selector.'
)
assert.doesNotMatch(signatureModalBlock, /<teleport\b|to=["']body["']/)
assert.match(signatureModalBlock, /:append-to-body="!isPqcFullscreen"/)
assert.match(signatureModalBlock, /:confirm-action="handleConfirmPqcSubmit"[\s\S]*auto-confirm-pin/)
assert.doesNotMatch(signatureModalBlock, /credentialType|credential-type|data-pqc-signature-method/)
assert.match(signatureModalBlock, /data-pqc-submit-confirm-accept\s+@click="confirm"/)
const shared = fs.readFileSync('src/components/SignatureCredentialInput/ElectronicSignatureDialog.vue','utf8')
assert.match(shared, /<el-dialog[\s\S]*v-bind="\$attrs"[\s\S]*<SignatureCredentialInput[\s\S]*@keyup.enter.stop="confirm"/)
