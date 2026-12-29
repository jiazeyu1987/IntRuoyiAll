const { test } = require('node:test')
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { parse, compileScript } = require('vue/compiler-sfc')
const source = fs.readFileSync(path.resolve(__dirname, '../../src/views/dcc/registration-certificate/upload/UploadDialog.vue'), 'utf8')
test('普通上传必选项目或无，办理任务保留原项目', () => {
 assert.doesNotMatch(source, /CatalogProductPicker|catalogDetailIds:\s*\[/)
 assert.match(source, /aria-required="true"/)
 assert.match(source, /必须保留任务所属项目/)
 assert.match(source, /请选择系统项目代码或“无”/)
 assert.match(source, /v-if="taskProjectId == null" label="无"/)
 assert.match(source, /check\('数据所属公司', companyId\.value\)/)
 assert.doesNotMatch(source, /:disabled="item.disabled"|item.bindingMessage/)
 assert.match(source, /delete values.catalogDetailIds/)
 assert.match(source, /watch\(companyId/)
 assert.match(source, /productName\.value=''/)
})
test('搜索前后无始终在首位，任务上传不显示无', () => {
 const vue = require('vue')
 const select = source.match(/<el-select id="creation-project"[^]*?<\/el-select>/)[0]
 const render = vue.compile('<div>' + select.slice(select.indexOf('>') + 1, select.indexOf('</el-select>')) + '</div>', { isCustomElement: tag => tag.startsWith('el-') })
 const options = (projects, taskProjectId) => {
  const tree = render({ projects, taskProjectId, NO_PROJECT:'none' }, [])
  return tree.children.flatMap(node => node.type === vue.Fragment ? node.children : [node])
   .filter(node => node.type === 'el-option').map(node => node.props.label)
 }
 assert.deepEqual(options([]), ['无'])
 assert.deepEqual(options([{id: 1, projectCode:'P1'}, {id: 2, projectCode:'P2'}]), ['无','P1','P2'])
 assert.deepEqual(options([{id: 2, projectCode:'P2'}]), ['无','P2'])
 assert.deepEqual(options([{id: 2, projectCode:'P2'}], '2'), ['P2'])
})
test('无和项目互斥，清空后恢复未选择状态', () => {
 const { computed, ref } = require('vue')
 const facts = ref({}), ids = ref([])
 const script = source.slice(source.indexOf('const NO_PROJECT ='), source.indexOf('const files=ref'))
 const js = require('typescript').transpile(script, { target: require('typescript').ScriptTarget.ES2022 })
 const selection = new Function('computed','facts','projectCodeIds','taskProjectId', js + '\nreturn projectSelection')(computed, facts, ids, ref())
 assert.deepEqual(selection.value, [])
 selection.value = ['1','2','none']
 assert.deepEqual(selection.value, ['none'])
 assert.deepEqual(ids.value, [])
 assert.equal(facts.value.noProjectCode, true)
 selection.value = ['none','3']
 assert.deepEqual(ids.value, ['3'])
 assert.equal(facts.value.noProjectCode, undefined)
 selection.value = ['none']
 selection.value = []
 assert.deepEqual(selection.value, [])
 assert.equal(facts.value.noProjectCode, undefined)
})
test('上传模板脚本编译', () => {
 const parsed = parse(source)
 assert.deepEqual(parsed.errors, [])
 assert.ok(compileScript(parsed.descriptor, { id:'upload-project-required', inlineTemplate:true }).content)
})
