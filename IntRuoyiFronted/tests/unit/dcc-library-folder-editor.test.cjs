// Offline component tests: run the actual compiled SFC setup with Vue reactivity.
// No browser/network/service, no external app-server, no shared dependency changes.
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const vm = require('node:vm')
const { parse, compileScript } = require('vue/compiler-sfc')
const ts = require('typescript')
const vue = require('vue')
const { webcrypto } = require('node:crypto')
const loadUuid = require('../helpers/load-secure-uuid.cjs')
const httpCrypto = { getRandomValues: bytes => webcrypto.getRandomValues(bytes) }
const root = path.resolve(__dirname, '../..')
const plain = value => JSON.parse(JSON.stringify(value))
const deferred = () => {
  let resolve, reject
  const promise = new Promise((yes, no) => { resolve = yes; reject = no })
  return { promise, resolve, reject }
}
const attributes = market => ({ targetMarkets: [market], licenseHolder: 'Y', actualManufacturer: 'N', documentTransfer: 'N' })
const template = (id, name, used = false) => ({
  id, name, description: name + '说明', active: true, editedByUserId: 7, everUsed: used,
  structureJson: JSON.stringify({ nodes: [{ key: 'root', parentKey: null, name, sortOrder: 0 }] })
})
function loadState() {
  const source = fs.readFileSync(path.join(root, 'src/views/dcc/controlled-file/project-attributes/state.ts'), 'utf8')
  const exportsObject = {}
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText,
    { exports: exportsObject, Error })
  return exportsObject
}
function loadFolderTree() {
  const source = fs.readFileSync(path.join(root, 'src/views/dcc/controlled-file/basic-data/components/project-folder-tree.ts'), 'utf8')
  const exportsObject = {}
  vm.runInNewContext(ts.transpileModule(source, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText,
    { exports: exportsObject, Error })
  return exportsObject
}
function setup(relative, mocks = {}, props = {}, crypto = httpCrypto) {
  const filename = path.join(root, relative)
  const { descriptor } = parse(fs.readFileSync(filename, 'utf8'), { filename })
  const script = compileScript(descriptor, { id: relative })
  const code = ts.transpileModule(script.content, { compilerOptions: { module: ts.ModuleKind.CommonJS } }).outputText
  const exportsObject = {}
  vm.runInNewContext(code, {
    exports: exportsObject, Error, crypto,
    require: id => {
      if (Object.hasOwn(mocks, id)) return mocks[id]
      if (id === 'vue') return vue
      if (id === '@/utils/uuid') return loadUuid(crypto)
      if (id === '@/utils/permission') return { checkPermi: () => true }
      if (id.endsWith('/state') || id === './state') return loadState()
      if (id.endsWith('.vue')) return {}
      throw new Error('Unconfigured component test dependency: ' + id)
    }
  })
  let exposed
  const events = []
  const scope = vue.effectScope()
  const componentProps = vue.reactive(props)
  const bindings = scope.run(() => exportsObject.default.setup(componentProps, {
    expose: value => { exposed = value }, emit: (...event) => events.push(event)
  }))
  return { bindings, exposed, events, props: componentProps, stop: () => scope.stop() }
}
const folderComponent = 'src/views/dcc/controlled-file/basic-data/components/FolderTemplateLibraryEditor.vue'
const configComponent = 'src/views/dcc/controlled-file/basic-data/components/ProjectAttributeConfigurationDialog.vue'
const applicationComponent = 'src/views/dcc/controlled-file/project-attributes/ProjectApplicationAttributes.vue'
const mappingComponent = 'src/views/dcc/controlled-file/basic-data/file-type-taxonomy/FileTypeCategoryMappingDialog.vue'
const projectFolderEditor = 'src/views/dcc/controlled-file/basic-data/components/ProjectFolderEditor.vue'
const templateSelector = 'src/views/dcc/controlled-file/basic-data/components/ProjectFolderTemplateSelector.vue'
const apiPath = '@/api/dcc/controlledFile/projectAttributes'
async function run() {
  const cases = []
  async function test(name, action) {
    try { await action(); console.log('PASS: ' + name) }
    catch (error) { cases.push({ name, error }); console.error('FAIL: ' + name + ': ' + error.message) }
  }
  const folderRows = projectId => [{ id: '10', projectCodeId: String(projectId), parentId: '0', name: '正式根目录',
    sortOrder: 0, active: true, sourceTemplateId: '5', sourceNodeKey: 'root' }]
  await test('独立模板页按选中身份打开最新模板，保留已使用标记并可切回新增', async () => {
    const instance = setup(folderComponent, {
      [apiPath]: { getFolderTemplates: async () => [template(5, '最新模板', true)] },
      'element-plus': { ElMessageBox: {} }
    })
    await instance.exposed.open(5)
    assert.equal(instance.bindings.form.id, 5)
    assert.equal(instance.bindings.form.name, '最新模板')
    assert.equal(instance.bindings.selectedUsed.value, true)
    assert.equal(instance.bindings.loading.value, false)
    instance.bindings.reset()
    assert.equal(instance.bindings.form.id, undefined)
    assert.equal(instance.bindings.form.name, '')
    instance.stop()
  })
  await test('目标模板已删除时明确报错并禁止误存为新模板', async () => {
    let writes = 0
    const instance = setup(folderComponent, {
      [apiPath]: { getFolderTemplates: async () => [], saveFolderTemplate: async () => { writes++ } },
      'element-plus': { ElMessageBox: {} }
    })
    await instance.exposed.open(5)
    assert.match(instance.bindings.error.value, /模板已不存在/)
    assert.equal(instance.bindings.ready.value, false)
    await instance.bindings.save()
    assert.equal(writes, 0)
    instance.stop()
  })
  await test('HTTP无randomUUID仍能新增目录，UUID v4键保持父子关系和删除保护', async () => {
    const instance = setup(folderComponent, {
      [apiPath]: { getFolderTemplates: async () => [] },
      'element-plus': { ElMessageBox: {} }
    })
    await instance.exposed.open()
    instance.bindings.add()
    instance.bindings.add()
    const nodes = instance.bindings.form.structure.nodes
    assert.equal(nodes.length, 2)
    for (const [index, node] of nodes.entries()) {
      assert.match(node.key, /^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/)
      assert.equal(node.parentKey, null)
      assert.equal(node.sortOrder, index)
    }
    assert.notEqual(nodes[0].key, nodes[1].key)
    nodes[1].parentKey = nodes[0].key
    instance.bindings.remove(0)
    assert.equal(nodes.length, 2)
    assert.equal(instance.bindings.error.value, '请先移除或调整子文件夹')
    instance.bindings.remove(1)
    instance.bindings.remove(0)
    assert.equal(nodes.length, 0)
    instance.stop()
  })
  await test('缺少安全随机源时新增目录明确失败且不改变现有结构', async () => {
    const instance = setup(folderComponent, {
      [apiPath]: { getFolderTemplates: async () => [template(5, '模板05')] },
      'element-plus': { ElMessageBox: {} }
    }, {}, {})
    await instance.exposed.open()
    instance.bindings.choose(template(5, '模板05'))
    const before = plain(instance.bindings.form.structure)
    assert.throws(() => instance.bindings.add(), /不支持安全随机数/)
    assert.deepEqual(plain(instance.bindings.form.structure), before)
    assert.equal(instance.events.length, 0)
    instance.stop()
  })
  await test('模板保存和删除缺少原因时就地提示，不确认、不请求、不报成功', async () => {
    let writes = 0, confirms = 0
    const instance = setup(folderComponent, {
      [apiPath]: { getFolderTemplates: async () => [template(5, '模板05')],
        saveFolderTemplate: async () => { writes++; return 5 },
        deleteFolderTemplate: async () => { writes++; return true } },
      'element-plus': { ElMessageBox: { confirm: async () => { confirms++ } } }
    })
    await instance.exposed.open()
    instance.bindings.choose(template(5, '模板05'))
    for (const reason of ['', '   ', '原'.repeat(501)]) {
      instance.bindings.form.changeReason = reason
      await instance.bindings.removeTemplate()
      await instance.bindings.save()
      assert.ok(instance.bindings.error.value.includes('原因'))
      assert.equal(instance.bindings.form.id, 5)
    }
    assert.equal(writes, 0)
    assert.equal(confirms, 0)
    assert.equal(instance.events.length, 0)
    instance.stop()
  })
  await test('模板删除确认显示名称，取消保留原记录，确认后传用户原因并刷新', async () => {
    const writes = [], confirmations = []
    let cancel = true, deleted = false
    const instance = setup(folderComponent, {
      [apiPath]: { getFolderTemplates: async () => deleted ? [] : [template(5, '模板05')],
        deleteFolderTemplate: async (id, reason) => { writes.push({ id, reason }); deleted = true; return true } },
      'element-plus': { ElMessageBox: { confirm: async message => { confirmations.push(message); if (cancel) throw 'cancel' } } }
    })
    await instance.exposed.open()
    instance.bindings.choose(template(5, '模板05'))
    instance.bindings.form.changeReason = '删除多余测试模板'
    await instance.bindings.removeTemplate()
    assert.equal(writes.length, 0)
    assert.equal(instance.bindings.form.id, 5)
    assert.equal(instance.events.length, 0)
    cancel = false
    await instance.bindings.removeTemplate()
    assert.ok(confirmations.every(message => message.includes('模板05')))
    assert.deepEqual(writes, [{ id: 5, reason: '删除多余测试模板' }])
    assert.equal(instance.bindings.form.id, undefined)
    assert.equal(instance.bindings.templates.value.length, 0)
    assert.equal(instance.events.length, 1)
    assert.equal(instance.events[0][0], 'saved')
    instance.stop()
  })
  await test('已使用模板仍不能删除', async () => {
    let writes = 0, confirms = 0
    const instance = setup(folderComponent, {
      [apiPath]: { getFolderTemplates: async () => [template(5, '已用模板', true)],
        deleteFolderTemplate: async () => { writes++; return true } },
      'element-plus': { ElMessageBox: { confirm: async () => { confirms++ } } }
    })
    await instance.exposed.open()
    instance.bindings.choose(template(5, '已用模板', true))
    instance.bindings.form.changeReason = '尝试删除已使用模板'
    await instance.bindings.removeTemplate()
    assert.equal(writes, 0)
    assert.equal(confirms, 0)
    assert.equal(instance.events.length, 0)
    instance.stop()
  })

  function folderLibrary(api) {
    const messages = []
    const instance = setup(folderComponent, {
      [apiPath]: api,
      'element-plus': { ElMessage: Object.fromEntries(['success', 'error', 'warning'].map(type =>
        [type, text => messages.push({ type, text })])) }
    })
    return { ...instance, messages }
  }
  await test('模板名称或修改原因为空时明确提示且不发送保存请求', async () => {
    let writes = 0
    const instance = folderLibrary({ getFolderTemplates: async () => [template(1, 'G44')],
      saveFolderTemplate: async () => { writes++; return 1 } })
    await instance.exposed.open(); instance.bindings.choose(template(1, 'G44'))
    await instance.bindings.save()
    assert.equal(writes, 0)
    assert.match(instance.bindings.error.value, /修改或删除原因/)
    assert.equal(instance.bindings.visible.value, true)
    assert.equal(instance.messages.length, 0)
    instance.bindings.form.changeReason = '调整目录'; instance.bindings.form.name = '  '
    await instance.bindings.save()
    assert.equal(writes, 0)
    assert.match(instance.messages.at(-1).text, /模板名称/)
    instance.stop()
  })
  await test('模板保存并重新读取后提示成功并关闭弹窗，保留模板身份并通知调用页面', async () => {
    let saved = template(1, 'G44'), writes = 0
    const instance = folderLibrary({ getFolderTemplates: async () => [saved], saveFolderTemplate: async payload => {
      writes++; saved = { ...saved, name: payload.name, structureJson: JSON.stringify(payload.structure) }; return 1
    } })
    await instance.exposed.open(); instance.bindings.choose(saved)
    instance.bindings.form.name = '新目录模板'; instance.bindings.form.changeReason = '调整目录'
    await instance.bindings.save()
    assert.equal(writes, 1)
    assert.equal(instance.bindings.form.id, 1)
    assert.equal(instance.bindings.templates.value[0].name, '新目录模板')
    assert.equal(instance.messages.length, 1)
    assert.equal(instance.messages[0].type, 'success')
    assert.match(instance.messages[0].text, /已保存/)
    assert.deepEqual(plain(instance.events), [['saved']])
    assert.equal(instance.bindings.error.value, '')
    assert.equal(instance.bindings.visible.value, false)
    instance.stop()
  })
  await test('模板保存失败时显示错误，保留修改内容且不报告成功', async () => {
    const instance = folderLibrary({ getFolderTemplates: async () => [template(1, 'G44')],
      saveFolderTemplate: async () => { throw new Error('审计写入失败') } })
    await instance.exposed.open(); instance.bindings.choose(template(1, 'G44'))
    instance.bindings.form.changeReason = '调整目录'; instance.bindings.form.name = '保留修改'
    await instance.bindings.save()
    assert.match(instance.messages[0].text, /模板未保存：审计写入失败/)
    assert.equal(instance.messages[0].type, 'error')
    assert.equal(instance.bindings.form.name, '保留修改')
    assert.equal(instance.bindings.visible.value, true)
    assert.equal(instance.bindings.ready.value, true)
    assert.equal(instance.events.length, 0)
    instance.stop()
  })
  await test('模板已保存但刷新失败时明确区分结果，刷新期间禁止重复写入', async () => {
    let reads = 0, writes = 0
    const refresh = deferred()
    const instance = folderLibrary({ getFolderTemplates: async () => ++reads === 1 ? [template(1, 'G44')] : refresh.promise,
      saveFolderTemplate: async () => { writes++; return 1 } })
    await instance.exposed.open(); instance.bindings.choose(template(1, 'G44'))
    instance.bindings.form.changeReason = '调整目录'
    const pending = instance.bindings.save()
    await Promise.resolve(); await Promise.resolve()
    await instance.bindings.save()
    assert.equal(writes, 1)
    refresh.reject(new Error('列表读取失败')); await pending
    assert.equal(instance.messages.length, 1)
    assert.equal(instance.messages[0].type, 'warning')
    assert.match(instance.messages[0].text, /模板已保存，列表刷新失败：列表读取失败/)
    assert.equal(instance.bindings.ready.value, false)
    assert.equal(instance.bindings.visible.value, true)
    assert.deepEqual(plain(instance.events), [['saved']])
    instance.stop()
  })
  await test('项目人工目录保存正式身份并不伪造模板来源', async () => {
    const calls = []
    const instance = setup(projectFolderEditor, {
      [apiPath]: { getProjectFolders: async id => folderRows(id), saveProjectFolder: async (id, payload) => {
        calls.push({ id, payload }); return { ...payload, id: '11', projectCodeId: String(id), active: true }
      } },
      './project-folder-tree': loadFolderTree(),
      'element-plus': { ElMessageBox: { confirm: async () => undefined } }
    })
    await instance.exposed.open('1')
    instance.bindings.form.name = '人工目录'
    instance.bindings.form.parentId = '10'
    instance.bindings.form.changeReason = '新增项目内目录'
    await instance.bindings.save()
    assert.equal(calls.length, 1)
    assert.equal(calls[0].id, '1')
    assert.equal(calls[0].payload.parentId, '10')
    assert.equal(calls[0].payload.sourceTemplateId, undefined)
    assert.equal(instance.events[0][0], 'saved')
    assert.equal(instance.events[0][1], '1')
    assert.equal(instance.bindings.visible.value, false)
    instance.stop()
  })
  await test('目录保存A晚返回不能关闭重开B且事件归真实项目', async () => {
    const writing = deferred()
    const instance = setup(projectFolderEditor, {
      [apiPath]: { getProjectFolders: async id => folderRows(id), saveProjectFolder: async () => writing.promise },
      './project-folder-tree': loadFolderTree(),
      'element-plus': { ElMessageBox: { confirm: async () => undefined } }
    })
    await instance.exposed.open('1', '10')
    instance.bindings.form.changeReason = '编辑A'
    const pending = instance.bindings.save()
    await instance.exposed.open('2')
    writing.resolve(folderRows('1')[0])
    await pending
    assert.equal(instance.bindings.visible.value, true)
    assert.equal(instance.bindings.projectId.value, '2')
    assert.equal(instance.bindings.form.id, undefined)
    assert.ok(instance.events.some(event => event[0] === 'saved' && event[1] === '1'))
    assert.ok(!instance.events.some(event => event[0] === 'saved' && event[1] === '2'))
    instance.stop()
  })
  await test('目录保存错误在本地可见且不发成功事件', async () => {
    const instance = setup(projectFolderEditor, {
      [apiPath]: { getProjectFolders: async id => folderRows(id), saveProjectFolder: async () => { throw new Error('目录形成循环，拒绝保存') } },
      './project-folder-tree': loadFolderTree(),
      'element-plus': { ElMessageBox: { confirm: async () => undefined } }
    })
    await instance.exposed.open('1', '10')
    instance.bindings.form.changeReason = '测试父级校验'
    await instance.bindings.save()
    assert.equal(instance.bindings.visible.value, true)
    assert.equal(instance.bindings.error.value, '目录形成循环，拒绝保存')
    assert.equal(instance.events.length, 0)
    instance.stop()
  })
  await test('目录加载跨项目返回明确拒绝且保存门禁关闭', async () => {
    let writes = 0
    const instance = setup(projectFolderEditor, {
      [apiPath]: { getProjectFolders: async () => folderRows('2'), saveProjectFolder: async () => { writes++; return {} } },
      './project-folder-tree': loadFolderTree(),
      'element-plus': { ElMessageBox: { confirm: async () => undefined } }
    })
    await instance.exposed.open('1')
    assert.equal(instance.bindings.ready.value, false)
    assert.ok(instance.bindings.error.value.includes('身份'))
    await instance.bindings.save()
    assert.equal(writes, 0)
    instance.stop()
  })
  await test('项目目录删除必须二次确认并发送精确ID和用户原因', async () => {
    const writes = []
    let confirmed = false
    const instance = setup(projectFolderEditor, {
      [apiPath]: { getProjectFolders: async id => folderRows(id), deleteProjectFolder: async (project, folder, data) => { writes.push({ project, folder, data }); return true } },
      './project-folder-tree': loadFolderTree(),
      'element-plus': { ElMessageBox: { confirm: async () => { if (!confirmed) throw 'cancel' } } }
    })
    await instance.exposed.openDelete('1', '10')
    instance.bindings.form.changeReason = '删除当前空目录'
    await instance.bindings.remove()
    assert.equal(writes.length, 0, '取消二次确认不能删除')
    confirmed = true
    await instance.bindings.remove()
    assert.deepEqual(plain(writes), [{ project: '1', folder: '10', data: { confirmed: true, changeReason: '删除当前空目录' } }])
    assert.ok(instance.events.some(event => event[0] === 'deleted' && event[1] === '1'))
    instance.stop()
  })
  for (const libraryScope of ['QMS', 'GENERAL']) await test(`${libraryScope}编辑可增改、禁止无签名删除，浏览不能维护，写入走对应文件库`, async () => {
    const calls = []
    const instance = setup(projectFolderEditor, {
      [apiPath]: { getProjectFolders: async id => folderRows(id),
        saveLibraryFolder: async (scope, data) => { calls.push(['save',scope,plain(data)]);return {...data,id:data.id || '11',projectCodeId:'1',active:true} } },
      '@/utils/permission': {checkPermi:()=>false},
      './project-folder-tree': loadFolderTree(),
      'element-plus': { ElMessageBox: { confirm: async () => undefined } }
    }, {libraryScope,libraryCanEdit:true})
    await instance.exposed.open('1',undefined,'10')
    assert.equal(instance.bindings.form.parentId,'10')
    instance.bindings.form.name='子目录';instance.bindings.form.changeReason='新增子目录'
    if (libraryScope === 'QMS') {
      await instance.bindings.save()
      assert.equal(calls.length,0)
      instance.bindings.pin.value='test-pin'
    }
    await instance.bindings.save();assert.equal(calls.length,1)
    assert.equal(calls[0][1],libraryScope);assert.equal(calls[0][2].parentId,'10')
    await instance.exposed.open('1','10');instance.bindings.form.name='改名';instance.bindings.form.changeReason='修改目录'
    if (libraryScope === 'QMS') {
      assert.equal(calls[0][2].signaturePassword,'test-pin')
      assert.equal(instance.bindings.pin.value,'')
      instance.bindings.pin.value='test-pin'
    }
    await instance.bindings.save();assert.equal(calls[1][2].id,'10')
    await assert.rejects(instance.exposed.openDelete('1','10'), /电子签名/)
    instance.props.libraryCanEdit=false
    await instance.exposed.open('1');instance.bindings.form.name='禁止';instance.bindings.form.changeReason='禁止'
    await instance.bindings.save()
    assert.equal(calls.length,2)
    instance.stop()
  })
  await test('正式项目负责人无全局菜单权限仍可保存，切换为非负责人后禁止保存',async()=>{
    const calls=[]
    const instance=setup(projectFolderEditor,{
      [apiPath]:{getProjectFolders:async id=>folderRows(id),saveProjectFolder:async(project,data)=>{
        calls.push([project,plain(data)]);return {...data,id:'11',projectCodeId:project,active:true}
      }},
      '@/utils/permission':{checkPermi:()=>false},'./project-folder-tree':loadFolderTree(),
      'element-plus':{ElMessageBox:{confirm:async()=>undefined}}
    },{projectIsLeader:true})
    await instance.exposed.open('1');instance.bindings.form.name='负责人目录';instance.bindings.form.changeReason='负责人新增目录'
    assert.equal(instance.bindings.canMaintain.value,true);await instance.bindings.save();assert.equal(calls.length,1)
    instance.props.projectIsLeader=false
    await instance.exposed.open('1');instance.bindings.form.name='禁止';instance.bindings.form.changeReason='禁止'
    assert.equal(instance.bindings.canMaintain.value,false);await instance.bindings.save();assert.equal(calls.length,1)
    instance.stop()
  })
  await test('已有项目仅选择启用模板，预览不改模板，无原因不应用，成功通知真实项目', async () => {
    const source = template(5, '标准目录'), disabled = { ...template(6, '停用目录'), active: false }
    const writes = [], messages = []
    const instance = setup(templateSelector, {
      [apiPath]: { getFolderTemplates: async () => [source, disabled], applyProjectFolderTemplate: async (id, data) => { writes.push([id, plain(data)]); return true } },
      'element-plus': { ElMessage: { success: text => messages.push(text) } }
    })
    await instance.exposed.open('101')
    assert.deepEqual(plain(instance.bindings.templates.value), [source])
    instance.bindings.choose(source)
    assert.equal(instance.bindings.nodes.value[0].name, '标准目录')
    await instance.bindings.apply()
    assert.equal(writes.length, 0)
    instance.bindings.changeReason.value = '给已有项目建立目录'
    await instance.bindings.apply()
    assert.deepEqual(writes, [['101', { templateId: 5, changeReason: '给已有项目建立目录' }]])
    assert.equal(instance.events[0][0], 'applied'); assert.equal(instance.events[0][1], '101')
    assert.equal(instance.bindings.visible.value, false); assert.equal(messages.length, 1)
    assert.equal(JSON.parse(source.structureJson).nodes[0].name, '标准目录')
    instance.stop()
  })
  await test('模板加载失败、非法结构和应用冲突就地报错，不模拟成功', async () => {
    let failRead = true
    const instance = setup(templateSelector, {
      [apiPath]: { getFolderTemplates: async () => { if (failRead) throw new Error('模板服务不可用'); return [template(5, '目录')] },
        applyProjectFolderTemplate: async () => { throw new Error('项目根目录已存在同名文件夹') } },
      'element-plus': { ElMessage: { success: () => assert.fail('失败不能提示成功') } }
    })
    await instance.exposed.open('101'); assert.match(instance.bindings.error.value, /服务不可用/)
    assert.equal(instance.bindings.selected.value, undefined)
    failRead = false; await instance.exposed.open('101')
    instance.bindings.choose({ ...template(5, '错误'), structureJson: '{}' })
    assert.equal(instance.bindings.selected.value, undefined); assert.match(instance.bindings.error.value, /结构缺失/)
    instance.bindings.choose(template(5, '目录')); instance.bindings.changeReason.value = '应用目录'
    await instance.bindings.apply()
    assert.match(instance.bindings.error.value, /同名/); assert.equal(instance.bindings.visible.value, true)
    assert.equal(instance.events.length, 0); assert.equal(instance.bindings.writing.value, false)
    instance.stop()
  })
  await test('跨项目模板加载晚返回不串项目，应用中不重复提交或切换模板', async () => {
    const first = deferred(), write = deferred(), calls = []
    const instance = setup(templateSelector, {
      [apiPath]: { getFolderTemplates: async () => calls.length ? [template(6, 'B')] : (calls.push('loadA'), first.promise),
        applyProjectFolderTemplate: async (id, data) => { calls.push([id, plain(data)]); return write.promise } },
      'element-plus': { ElMessage: { success: () => undefined } }
    })
    const pending = instance.exposed.open('101')
    await instance.exposed.open('202')
    first.resolve([template(5, 'A')]); await pending
    assert.equal(instance.bindings.templates.value[0].id, 6)
    instance.bindings.choose(template(6, 'B')); instance.bindings.changeReason.value = '建立B目录'
    const saving = instance.bindings.apply()
    instance.bindings.choose(template(5, 'A')); await instance.bindings.apply(); await instance.exposed.open('303')
    assert.equal(instance.bindings.selected.value.id, 6)
    assert.equal(calls.length, 2)
    write.resolve(true); await saving
    assert.equal(instance.events[0][1], '202')
    instance.stop()
  })
  await test('library move signs the displayed scope and clears PIN after a failed attempt', async () => {
    const nodes = [
      [0, 0, '作废文件夹', 'ARCHIVE'], [1, 0, 'QMS', 'QMS'], [2, 1, 'A', 'QMS'], [3, 2, 'B', 'QMS'],
      [4, 0, '通用', 'GENERAL'], [5, 0, '历史', 'ARCHIVE'], [6, 1, 'C', 'QMS']
    ].map(([id, parentId, name, scope]) => ({ id, parentId, name, scope, files: id === 3 ? 2 : 0, root: id === 1 || id === 4 }))
    const calls = [], warnings = []
    const instance = setup('src/views/dcc/controlled-file/browser/LibraryFolderDialog.vue', {
      '@/config/axios': { default: {
        get: async () => nodes,
        post: async ({ data }) => { calls.push(data); if (calls.length === 1) throw new Error('签名失败') }
      } },
      'element-plus': { ElMessage: { success: () => {}, warning: msg => warnings.push(msg) } }
    })
    const ui = instance.bindings
    await instance.exposed.open('DELETE', '2')
    assert.equal(warnings.length, 1)
    assert.equal(ui.visible.value, false)
    await instance.exposed.open('MOVE', '2')
    assert.deepEqual(plain(ui.options.value.map(n => n.id)), ['0', '4', '5', '6'])
    ui.target.value = '5'
    ui.reason.value = '整理'
    ui.pin.value = 'wrong'
    await assert.rejects(ui.submit(), /签名失败/)
    assert.equal(ui.pin.value, '')
    assert.equal(ui.visible.value, true)
    ui.pin.value = 'test-pin'
    await ui.submit()
    assert.equal(calls[1].signaturePassword, 'test-pin')
    assert.equal(calls[1].expectedPath, 'QMS / A')
    assert.equal(calls[1].targetPath, '作废文件夹 / 历史')
    assert.equal(calls[1].files, 2)
    assert.equal(calls[1].folders, 1)
    assert.equal(ui.pin.value, '')
    assert.equal(instance.events.length, 1)
    instance.stop()
  })
  await test('QMS批量移动只提交所选文件，禁止同目录，签名失败后清空 PIN', async () => {
    const calls = []
    const instance = setup('src/views/dcc/controlled-file/browser/QmsFileMoveDialog.vue', {
      '@/config/axios': { default: { get: async () => [
        {id:'0',parentId:'0',scope:'ARCHIVE',name:'作废文件夹'},
        {id:'1',parentId:'0',scope:'QMS',name:'原目录'},
        {id:'2',parentId:'0',scope:'GENERAL',name:'目标'},
        {id:'3',parentId:'0',scope:'ARCHIVE',name:'历史'}
      ], post: async ({ data }) => {
        calls.push(data)
        if (calls.length === 1) throw new Error('签名失败')
        return true
      } } },
      'element-plus': { ElMessage: { success() {} } }
    }, { source: '1' })
    const ui = instance.bindings
    await instance.exposed.open([{controlledFileId:'9007199254740993'}, {controlledFileId:'13'}])
    assert.equal(ui.paths.get('0'), '作废文件夹')
    assert.equal(ui.paths.get('3'), '作废文件夹 / 历史')
    ui.reason.value = '整理'
    ui.target.value = '1'
    ui.pin.value = 'wrong'
    await ui.submit()
    assert.equal(calls.length, 0)
    ui.target.value = '2'
    await ui.submit()
    assert.equal(ui.error.value, '签名失败')
    assert.equal(ui.pin.value, '')
    assert.equal(instance.events.length, 0)
    ui.pin.value = 'test-pin'
    await ui.submit()
    assert.deepEqual(plain(calls[1]), {sourceId:'1',targetId:'2',sourceScope:'QMS',targetScope:'GENERAL',fileIds:['9007199254740993','13'],reason:'整理',signaturePassword:'test-pin'})
    assert.equal(ui.pin.value, '')
    assert.equal(instance.events[0][0], 'saved')
    instance.stop()
  })
  if (cases.length) throw new Error(cases.length + ' component behavior tests failed')
}
run().catch(error => { console.error(error); process.exitCode = 1 })
