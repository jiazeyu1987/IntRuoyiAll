import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'

const read = (file) =>
  readFileSync(new URL('../src/views/dcc/registration-certificate/' + file, import.meta.url), 'utf8')
const create = read('upload/UploadDialog.vue')
const change = read('change/ChangeDialog.vue')
const renew = read('renewal/RenewalDialog.vue')
const ce = read('shared/OptionalCeMaterials.vue')
const slot = read('shared/UploadMaterialSlot.vue')
const style = read('shared/uploadMaterialLayout.css')
const form = read('upload/creationForm.css')

test('new, change and renewal use the same grid with the original material bindings', () => {
  for (const page of [create, change, renew]) {
    assert.match(page, /class="upload-material-grid"/)
    assert.match(page, /<OptionalCeMaterials[^>]+v-model:doc="ceDocFiles"[^>]+v-model:ifu="ceIfuFiles"[^>]+v-model:other="ceOtherFiles"/)
    assert.match(page, /class="upload-category__rows"/)
    const secondary = page.match(/<UploadMaterialSlot\b[^>]*\bv-model="(?!files"|attachments")[^>]*>/g)
    assert.ok(secondary?.length, 'missing attachment rows')
    for (const row of secondary) {
      if (/\bv-model="fdaListingFiles"/.test(row)) {
        assert.match(row, /v-if="isFdaExempt\(facts\)"/)
        assert.match(row, /\bprototype\b[^>]*title="列名截图" hint="选择文件（选传）"/)
      } else if (/\bv-model="instructionFiles"/.test(row)) {
        assert.equal(page, change)
        assert.match(row, /prototype required title="说明书"/)
      } else assert.match(row, /\bgrouped\b/)
    }
  }
  for (const page of [create, change]) {
    assert.match(page, /class="field-wrap">\s*<label/)
    assert.match(page, /<h2>上传材料<\/h2>[\s\S]*?class="upload-material-grid"/)
    assert.match(page, /<UploadMaterialSlot[^>]+v-model="files"/)
    assert.match(page, /<UploadMaterialSlot[^>]+v-model="fdaSummaryFiles"/)
    assert.match(page, /<UploadMaterialSlot[^>]+v-model="fdaIndicationsFiles"/)
    assert.match(page, /<UploadMaterialSlot[^>]+v-model="fdaLabelingFiles"/)
  }
  assert.match(change, /<UploadMaterialSlot[^>]+v-model="attachments"/)
  assert.doesNotMatch(ce, /<el-select\b|<el-option\b|visibleCategories|changeSelection/)
  assert.match(ce, /<UploadMaterialSlot[^>]+v-for="item in categories"[^>]+grouped[^>]+:model-value="files\(item.key\)"[^>]+:title="item.label"[^>]+@update:model-value="updateFiles\(item.key, \$event\)"/)
  assert.match(renew, /<el-form-item class="renewal-primary"[^>]*label-position="top"/)
  assert.match(renew, /<el-upload\b[^>]+v-model:file-list="fileList"[^>]+:limit="1"[^>]+:on-change="handleFileChange"[^>]+:on-remove="handleFileRemove"/)
})

test('the loaded styles align headings and frames without fixed panel heights or full-width FDA rows', () => {
  assert.match(slot, /<style src="\.\/uploadMaterialLayout\.css">/)
  assert.match(form, /\.field-wrap > label\s*\{[^}]*display:\s*block/)
  assert.match(form, /\.certificate-section-heading\s*\{[^}]*margin-bottom:\s*[1-9]\d*px/)
  assert.doesNotMatch(form, /\.upload-material-grid|\.upload-category\b/)
  const desktop = style.split('@media')[0]
  assert.match(desktop, /\.upload-material-grid\s*\{[^}]*display:\s*grid[^}]*grid-template-columns:\s*minmax\(0, \d+fr\) minmax\(0, \d+fr\);[^}]*align-items:\s*stretch/)
  assert.match(desktop, /\.is-prototype,\s*\.upload-material-grid > \.upload-category,\s*\.upload-material-grid > \.renewal-primary\.el-form-item\s*\{[^}]*grid-row:\s*span 2;[^}]*grid-template-rows:\s*subgrid/)
  assert.doesNotMatch(desktop, /(?:^|[;{\s])(?:height|max-height):|grid-column:\s*1\s*\/\s*-1|\.is-fda\b/)
  assert.match(slot, /\.is-grouped \+ \.is-grouped\s*\{[^}]*border-top:/)
  assert.match(slot, /\.is-grouped \.upload-material-slot__error\s*\{[^}]*grid-column:\s*1\s*\/\s*-1/)
  assert.match(slot, /\.upload-material-slot__file-name\s*\{[^}]*min-width:\s*0;[^}]*text-overflow:\s*ellipsis/)
})

test('narrow layouts retain separate FDA, domestic change, renewal and default breakpoints', () => {
  const blocks = style.split('@media').slice(1)
  for (const [width, selector] of [[767, '.is-fda'], [767, '.is-domestic'], [720, '.registration-certificate-renewal-dialog'], [639, '.upload-material-grid {']]) {
    const block = blocks.find((rule) => rule.includes('max-width: ' + width + 'px'))
    assert.ok(block?.includes(selector), selector)
    assert.match(block, /grid-template-columns:\s*minmax\(0, 1fr\)/)
  }
})
