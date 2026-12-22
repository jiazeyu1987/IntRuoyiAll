import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { join } from 'node:path'

const root = process.cwd()
const exists = (relativePath) => existsSync(join(root, relativePath))
const read = (relativePath) => readFileSync(join(root, relativePath), 'utf8')
const appRoot = exists('src') ? '' : 'IntRuoyiFronted'
const uploadDialogPath = `${appRoot ? `${appRoot}/` : ''}src/views/dcc/registration-certificate/upload/UploadDialog.vue`

assert.equal(exists(uploadDialogPath), true, `${uploadDialogPath} must exist`)

const base = `${appRoot ? `${appRoot}/` : ''}src/views/dcc/registration-certificate`
const source = read(uploadDialogPath)
const fields = read(`${base}/upload/CreationFactsFields.vue`)
const change = read(`${base}/change/ChangeDialog.vue`)
for (const dialog of [source, change]) {
  assert.match(dialog, /<CreationFactsFields v-model="facts" section="attributes"/)
}
const select = fields.match(/<select\s+id="creation-classification"[\s\S]*?<\/select>/)?.[0]
assert.ok(select)
assert.match(select, /v-model="model.classification"/)
assert.match(select, /data-testid="registration-certificate-upload-classification"/)
assert.match(select, /v-for="value in classifications"/)
assert.match(fields, /classificationOptions\(model\.value\.certificateType\)\s*\.filter\(value => !props\.approved \|\| filing\.value \|\| value !== '第一类'\)/)
assert.match(select, /:value="value">{{ value }}/)
assert.doesNotMatch(fields, /<input[^>]*classification/)
assert.match(source, /payload.append\('classification',facts.value.classification\)/)
assert.doesNotMatch(source, /classification:old.classification/)
