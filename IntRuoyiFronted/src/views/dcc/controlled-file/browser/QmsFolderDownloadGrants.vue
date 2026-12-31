<template>
  <el-dialog
    v-model="visible" append-to-body destroy-on-close width="min(1680px, 97vw)"
    top="3vh" :close-on-click-modal="false" :before-close="close" :show-close="!saving"
    :close-on-press-escape="!saving" class="qms-download-dialog">
    <template #header>
      <div class="heading"><b>文件夹{{ grantLabel }}授权</b><span :title="path">{{ path }}</span></div>
    </template>
    <div class="workspace">
      <div class="hint">{{ grantType === 'BROWSE' ? '允许查看文件列表和在线预览，不授予原件下载权限。已有下载授权的人员仍可浏览。' : '允许浏览并下载原件。' }}适用于当前文件夹及所有下级文件夹，包含后续新增文件。</div>
      <el-tabs :model-value="tab" @tab-change="switchTab">
        <el-tab-pane :disabled="!allowTabChange()" label="授权管理" name="manage" />
        <el-tab-pane :disabled="!allowTabChange()" label="权限查询" name="lookup" />
        <el-tab-pane :disabled="!allowTabChange()" label="操作记录" name="history" />
      </el-tabs>
      <el-alert v-if="error" type="error" :closable="false">
        {{ error }}
        <el-button link type="primary" @click="retry">重试</el-button>
        <el-button v-if="loaded" link type="primary" @click="reconcile">重新核对草稿</el-button>
      </el-alert>
      <div v-loading="loading || saving" class="content">
        <div v-show="tab === 'manage'" class="columns">
          <section>
            <strong>组织架构 · 含下级有效人数</strong>
            <DeptTreeSelect
              v-if="nodes.length" ref="tree" class="organization" :departments="nodes"
              show-supervisor filter-placeholder="部门或主管姓名" @string-node-click="pick">
              <template #node="{ data }">
                <div class="department">
                  <el-checkbox
                    :model-value="deptIds.includes(data.id)" @click.stop
                    :disabled="!canToggleDept(data.id)" @change="toggle('TREE', data.id)" />
                  <span :title="data.name">{{ data.name }}<small>主管 · {{ data.supervisor?.userName || '未配置' }}</small></span>
                  <small>{{ covered(data.id) ? '已覆盖 · ' : '' }}{{ data.count }}</small>
                </div>
              </template>
            </DeptTreeSelect>
          </section>
          <section>
            <div class="bar"><strong>{{ scopeLabel }} · {{ manage?.users.total }} 人</strong>
              <el-button v-if="filter.department" link type="primary" @click="pick()">全部用户</el-button>
            </div>
            <el-input v-model="filter.keyword" :disabled="!manage" clearable placeholder="搜索用户昵称或用户名称" @input="search" />
            <div class="bar actions">
              <el-button link type="primary" :disabled="!pageEligible.length" @click="batch(false)">添加本页</el-button>
              <el-button link type="primary" :disabled="!manage?.eligible" @click="batch(true)">添加全部结果（{{ manage?.eligible }}）</el-button>
              <el-button link :disabled="!lastBatch.length" @click="undo">撤销批量添加</el-button>
            </div>
            <GrantPeople :source-label="grantLabel + '授权来源'"
              :page="manage?.users" :selected="userIds" :original="base?.userIds"
              :page-no="filter.page" @toggle="toggle('USER', $event)" @page="turn" />
          </section>
          <section>
            <strong>直接授权对象 · {{ deptIds.length + userIds.length }}</strong>
            <el-input v-model="find" clearable placeholder="搜索部门、昵称或用户名称" />
            <el-radio-group v-model="kind" size="small">
              <el-radio-button v-for="k in ['全部', '部门', '个人', '变更']" :key="k" :value="k">{{ k }}</el-radio-button>
            </el-radio-group>
            <div class="scroll">
              <div v-for="item in selected" :key="key(item)" class="target">
                <span :class="{ removed: item.state === '待移除' }">{{ item.name }}
                  <small>{{ item.type === 'USER' ? '个人' : '部门' }} · {{ item.state }}</small>
                </span>
                <el-button
                  link :type="item.state === '待移除' ? 'primary' : 'danger'"
                  @click="toggle(item.type, item.id)">{{ item.state === '待移除' ? '恢复' : '移除' }}</el-button>
              </div>
              <el-empty v-if="!selected.length" :image-size="54" description="暂无匹配的直接授权" />
            </div>
          </section>
        </div>
        <section v-show="tab === 'lookup'">
          <div class="bar">
            <strong>已保存结果 · 不含草稿</strong>
            <el-input v-model="lookup.keyword" clearable placeholder="用户昵称或用户名称" @input="search" />
            <el-select v-model="lookup.department" clearable filterable placeholder="全部部门（含下级）" @change="turn(1)">
              <el-option v-for="d in nodes" :key="d.id" :value="d.id" :label="d.name" />
            </el-select>
            <el-select v-model="lookup.granted" clearable placeholder="全部授权状态" @change="turn(1)">
              <el-option label="已授权" :value="true" /><el-option label="未授权" :value="false" />
            </el-select>
          </div>
          <GrantPeople :source-label="grantLabel + '授权来源'" :page="saved?.users" :page-no="lookup.page" @page="turn" />
        </section>
        <section v-show="tab === 'history'">
          <div class="bar">
            <strong>当前目录 · 已保存的直接授权变更</strong>
            <el-input v-model="history.actor" clearable placeholder="操作人" @input="search" />
            <el-input v-model="history.target" clearable placeholder="授权对象" @input="search" />
          </div>
          <el-table :data="records.list" height="100%" empty-text="暂无操作记录">
            <el-table-column label="操作时间" width="170"><template #default="{ row }">{{ formatDate(new Date(row.time)) }}</template></el-table-column>
            <el-table-column prop="change.actor" label="操作人" min-width="145" />
            <el-table-column prop="change.path" label="目录" min-width="180" />
            <el-table-column label="授权对象变更" min-width="320"><template #default="{ row }"><GrantChanges :change="row.change" /></template></el-table-column>
            <el-table-column label="覆盖人数" width="125"><template #default="{ row }">{{ row.change.before }} → {{ row.change.after }}</template></el-table-column>
          </el-table>
          <el-pagination layout="total, prev, pager, next" :total="records.total" :current-page="history.page" :page-size="10" @current-change="turn" />
        </section>
      </div>
      <small v-if="tab === 'manage'">点击部门名仅筛选，勾选部门自动包含下级并随调岗更新。已有个人及子部门授权独立保留。上级文件夹授权只读，可在权限查询中查看。</small>
    </div>
    <template #footer>
      <div class="bar footer">
        <strong v-if="manage && !error">部门 {{ deptIds.length }} · 个人 {{ userIds.length }} · 去重覆盖 {{ manage.change.after }} 人
          <span class="delta">+{{ manage.gained }} / −{{ manage.lost }}</span>{{ dirty ? '（未保存）' : '' }}</strong>
        <el-button :disabled="!dirty || saving || loading" @click="restore">恢复原始授权</el-button>
        <el-button :disabled="saving" @click="close()">取消</el-button>
        <el-button type="primary" :disabled="!dirty || loading || !!error || !manage" :loading="saving" @click="review">保存授权</el-button>
      </div>
    </template>
    <el-dialog
      v-model="confirming" :title="'确认' + grantLabel + '授权变更'" @closed="pin = ''" width="min(680px,92vw)" append-to-body
      :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
      <div v-if="manage" class="review">
        <strong>{{ path }}</strong>
        <p>同时影响 {{ manage.children }} 个下级文件夹及后续新增文件。</p>
        <GrantChanges :change="manage.change" />
        <p>当前文件夹覆盖 {{ manage.change.before }} → {{ manage.change.after }} 人（增加 {{ manage.gained }}，减少 {{ manage.lost }}）</p>
        <details v-if="manage.retained.length"><summary>仍有其他文件夹授权来源 · {{ manage.retained.length }} 人</summary>
          {{ manage.retained.join('、') }}</details>
        <p>以上人数只统计{{ grantLabel }}授权，其他权限来源不受影响。</p>
        <el-input v-model="pin" :disabled="saving" type="password" autocomplete="off" placeholder="请输入本人电子签名 PIN 码" @keyup.enter="save" />
      </div>
      <template #footer>
        <el-button :disabled="saving" @click="confirming = false">返回修改</el-button>
        <el-button type="primary" :loading="saving" :disabled="!pin.trim()" @click="save">确认保存</el-button>
      </template>
    </el-dialog>
  </el-dialog>
</template>
<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/config/axios'
import { formatDate } from '@/utils/formatTime'
import DeptTreeSelect from '@/views/system/dept/components/DeptTreeSelect.vue'
import GrantPeople from './GrantPeople.vue'
import GrantChanges from './GrantChanges.vue'
import type { Change, Options, Target, View } from './qms-grants'
import { mergeDraft, selectedTargets } from './qms-grants'

const emit = defineEmits<{ saved: [] }>()
const visible = ref(false)
const folderId = ref('')
const folderName = ref('')
const base = ref<View>()
const path = computed(() => base.value?.path || folderName.value)
const loaded = computed(() => !!base.value)
const deptIds = ref<string[]>([])
const userIds = ref<string[]>([])
const loading = ref(false)
const saving = ref(false)
const confirming = ref(false)
const error = ref('')
const tab = ref('manage')
const find = ref('')
const kind = ref('全部')
const tree = ref<InstanceType<typeof DeptTreeSelect>>()
const manage = ref<Options>()
const saved = ref<Options>()
const lastBatch = ref<string[]>([])
const emptyFilter = () => ({ page: 1, size: 10, keyword: '', department: undefined as string | undefined, granted: undefined as boolean | undefined })
const filter = reactive(emptyFilter())
const lookup = reactive(emptyFilter())
const history = reactive({ page: 1, size: 10, actor: '', target: '' })
const records = ref<{ list: { time: number; change: Change }[]; total: number }>({ list: [], total: 0 })
const nodes = ref<{ id: string; name: string; parentId: string; count: number; supervisor: { status: 'DIRECT'; userName?: string } }[]>([])
const scopeLabel = computed(() => nodes.value.find(d => d.id === filter.department)?.name || '全部用户')
const grantType = ref<'BROWSE' | 'DOWNLOAD'>('DOWNLOAD')
const grantLabel = computed(() => grantType.value === 'BROWSE' ? '浏览' : '下载')
const pin = ref('')
const url = () => '/dcc/qms-folder-' + grantType.value.toLowerCase() + '-grants/' + folderId.value
const draft = () => ({ deptIds: [...deptIds.value], userIds: [...userIds.value], revision: base.value?.revision })
const key = (t: Target) => (t.type === 'USER' ? 'U' : 'D') + t.id
const selected = computed(() => selectedTargets(base.value?.direct || [], manage.value?.selected || [], kind.value, find.value))
const pageEligible = computed(() => manage.value?.users.list.filter(u => u.selectable).map(u => u.id) || [])
const dirty = computed(() => {
  if (!base.value) return false
  const changed = (a: string[], b: string[]) => a.length !== b.length || a.some(id => !b.includes(id))
  return changed(deptIds.value, base.value.deptIds) || changed(userIds.value, base.value.userIds)
})
const covered = (id: string) => manage.value?.departments.some(d => d.id === id && d.covered) && !deptIds.value.includes(id)
const canToggleDept = (id: string) => deptIds.value.includes(id) || base.value?.deptIds.includes(id) ||
  (!covered(id) && manage.value?.departments.some(d => d.id === id && d.enabled))

let sequence = 0
let timer: ReturnType<typeof setTimeout> | undefined
const run = async (work: (valid: () => boolean) => Promise<void>) => {
  clearTimeout(timer)
  const token = ++sequence
  const valid = () => token === sequence
  loading.value = true
  error.value = ''
  try {
    await work(valid)
  } catch (cause: any) {
    if (valid() && cause !== 'cancel' && cause !== 'close') error.value = cause?.message || String(cause)
  } finally {
    if (valid()) loading.value = false
  }
}
const options = async (query: typeof filter, allResults = false): Promise<Options> => {
  const result = await request.post({ url: url() + '/options', ignoreErrorMessage: true,
    data: { ...query, allResults, draft: query === filter ? draft() : null } })
  if (!result?.preview || !Array.isArray(result.users?.list) || !Array.isArray(result.departments) || !Array.isArray(result.selected))
    throw new Error('授权预览响应不完整')
  return result
}
const refresh = async (valid: () => boolean) => {
  if (tab.value === 'history') {
    const result = await request.get({ url: url() + '/history', params: { ...history }, ignoreErrorMessage: true })
    if (valid()) records.value = result
    return
  }
  const editing = tab.value === 'manage'
  const result = await options(editing ? filter : lookup)
  if (!valid()) return
  if (editing) manage.value = result
  else saved.value = result
}
const load = (merge = false) => run(async valid => {
  const view: View = await request.get({ url: url(), ignoreErrorMessage: true })
  if (!valid()) return
  if (view?.folderId !== folderId.value || !view.revision || !Array.isArray(view.direct) ||
      !Array.isArray(view.deptIds) || !Array.isArray(view.userIds)) throw new Error('授权响应与当前目录不符')
  const old = merge ? base.value : undefined
  deptIds.value = old ? mergeDraft(old.deptIds, deptIds.value, view.deptIds) : [...view.deptIds]
  userIds.value = old ? mergeDraft(old.userIds, userIds.value, view.userIds) : [...view.userIds]
  base.value = view
  tab.value = 'manage'
  lastBatch.value = []
  // Keep the last object labels available for removing an invalid draft after a conflict.
  await refresh(valid)
  if (!valid()) return
  nodes.value = (manage.value as Options | undefined)?.departments.map(d => ({
    ...d, supervisor: { status: 'DIRECT' as const, userName: d.supervisor }
  })) || []
})
const retry = () => !loaded.value || !manage.value ? load(true) : run(refresh)
const reconcile = async () => {
  const confirmed = await ElMessageBox.confirm('将读取最新授权，保留你本次增删的对象。请重新核对变更后再保存。', '重新核对草稿', { confirmButtonText: '重新核对' })
    .then(() => true, e => { if (e === 'cancel' || e === 'close') return false; throw e })
  if (confirmed) await load(true)
}
const open = async (id: string, name: string, type: 'BROWSE' | 'DOWNLOAD' = 'DOWNLOAD') => {
  if (saving.value) return
  grantType.value = type
  pin.value = ''
  folderId.value = id
  folderName.value = name
  base.value = manage.value = saved.value = undefined
  records.value = { list: [], total: 0 }
  nodes.value = []
  lastBatch.value = []
  userIds.value = []
  deptIds.value = []
  tab.value = 'manage'
  kind.value = '全部'
  find.value = ''
  Object.assign(filter, emptyFilter())
  Object.assign(lookup, emptyFilter())
  Object.assign(history, { page: 1, actor: '', target: '' })
  visible.value = true
  await load()
}
const allowTabChange = () => loaded.value && !!manage.value && !saving.value && !loading.value
const switchTab = (next: string | number) => {
  if (!allowTabChange()) return
  tab.value = String(next)
  return run(refresh)
}
const turn = (page: number) => {
  const q = tab.value === 'history' ? history : tab.value === 'manage' ? filter : lookup
  q.page = page
  return run(refresh)
}
const search = () => {
  clearTimeout(timer)
  ++sequence
  loading.value = true
  timer = setTimeout(() => turn(1), 300)
}
const pick = (id?: string) => {
  if (!id) tree.value?.reset()
  filter.department = id
  return turn(1)
}
const toggle = async (type: string, id: string) => {
  const personal = type === 'USER'
  const values = personal ? userIds : deptIds
  const adding = !values.value.includes(id)
  if (!personal && adding && (userIds.value.length || deptIds.value.length))
    ElMessage.info('已选个人和子部门的独立授权会保留，重叠人员只统计一次。')
  values.value = adding ? [...values.value, id] : values.value.filter(item => item !== id)
  if (personal) lastBatch.value = lastBatch.value.filter(item => item !== id)
  await run(refresh)
}
const batch = (all: boolean) => run(async valid => {
  const ids = all ? (await options(filter, true)).eligibleIds : pageEligible.value
  if (!valid() || !ids.length) return
  if (all || !filter.department) {
    const range = filter.department ? scopeLabel.value + '及下级' : '全公司'
    const term = filter.keyword.trim() ? '，筛选“' + filter.keyword.trim() + '”' : ''
    await ElMessageBox.confirm(range + term + '，' + (all ? '全部结果' : '本页') + '将添加 ' + ids.length +
      ' 人的独立个人授权。后续调岗仍保留。', '确认批量添加', { confirmButtonText: '确认添加' })
  }
  if (!valid()) return
  lastBatch.value = ids.filter(id => !userIds.value.includes(id))
  userIds.value = [...userIds.value, ...lastBatch.value]
  await refresh(valid)
})
const undo = () => {
  const added = new Set(lastBatch.value)
  userIds.value = userIds.value.filter(id => !added.has(id))
  lastBatch.value = []
  return run(refresh)
}
const restore = () => {
  if (!base.value) return
  userIds.value = [...base.value.userIds]
  deptIds.value = [...base.value.deptIds]
  lastBatch.value = []
  kind.value = '全部'
  find.value = ''
  return switchTab('manage')
}
const close = async (done?: () => void) => {
  if (saving.value) return
  if (dirty.value) {
    const discard = await ElMessageBox.confirm('本次调整尚未生效，关闭后将放弃草稿。', '放弃未保存的修改？',
      { confirmButtonText: '放弃修改', cancelButtonText: '继续编辑' })
      .then(() => true, e => { if (e === 'cancel' || e === 'close') return false; throw e })
    if (!discard) return
  }
  ++sequence
  clearTimeout(timer)
  if (done) done()
  else visible.value = false
}
const review = () => run(async valid => {
  if (!dirty.value) return
  const result = await options(filter)
  if (valid()) {
    manage.value = result
    confirming.value = true
  }
})
const save = async () => {
  if (!pin.value.trim() || !confirming.value || !manage.value || loading.value || saving.value || !dirty.value) return
  saving.value = true
  try {
    const ok = await request.put({ url: url(), data: { ...draft(), preview: manage.value.preview, signaturePassword: pin.value }, ignoreErrorMessage: true })
    if (ok !== true) throw new Error('服务器未确认保存成功')
    visible.value = false
    ElMessage.success(grantLabel.value + '授权已保存')
    emit('saved')
  } catch (cause: any) {
    error.value = cause?.message || String(cause)
    tab.value = 'manage'
  } finally {
    pin.value = ''
    confirming.value = saving.value = false
  }
}
defineExpose({ open })
</script>
<style scoped>
.workspace, section { display: flex; flex-direction: column; min-height: 0; gap: 10px; }
.workspace { height: calc(92vh - 128px); }
.heading, .bar, .target, .department { display: flex; align-items: center; gap: 10px; min-width: 0; }
.heading b { font-size: 18px; color: var(--el-text-color-primary); flex: none; }
.heading span { max-height: 42px; overflow: auto; overflow-wrap: anywhere; line-height: 20px; }
.hint { padding: 9px 14px; background: var(--el-color-primary-light-9); color: var(--el-color-primary); border-radius: 6px; }
.workspace :deep(.el-tabs__header) { margin: 0; }
.content { flex: 1; min-height: 0; }
.columns { height: 100%; display: grid; grid-template-columns: minmax(0,1fr) minmax(0,2fr) minmax(0,1fr); gap: 12px; }
section { height: 100%; border: 1px solid var(--el-border-color-lighter); border-radius: 8px; padding: 12px; overflow: hidden; box-sizing: border-box; }
.organization, .scroll { min-height: 0; flex: 1; overflow: auto; }
.organization :deep(.el-tree-node__content) { padding-right: 8px; }
.organization :deep(.el-tree-node__content > .department) { flex: 1; padding: 4px 0; }
.department span, .target span { flex: 1; min-width: 0; overflow-wrap: anywhere; white-space: normal; line-height: 1.45; }
.department small { flex: none; }
.target { border-bottom: 1px solid var(--el-border-color-lighter); padding: 9px 0; }
small { display: block; color: var(--el-text-color-secondary); font-size: 12px; line-height: 18px; }
.removed { text-decoration: line-through; color: var(--el-color-danger); }
.bar strong { margin-right: auto; overflow: hidden; white-space: nowrap; text-overflow: ellipsis; }
.bar .el-input, .bar .el-select { max-width: 240px; }
.actions, .footer { flex-wrap: wrap; }
.actions .el-button:last-child { margin-left: auto; }
.footer { text-align: left; }
.footer .el-button { margin-left: 0; }
.delta { color: var(--el-color-primary); }
.review { max-height: 55vh; overflow: auto; overflow-wrap: anywhere; line-height: 1.8; }
:deep(summary) { cursor: pointer; color: var(--el-color-primary); }
section :deep(.el-table) { flex: 1; min-height: 0; }
section :deep(.el-pagination) { flex: none; justify-content: center; }
@media (max-width: 1080px) {
  .columns { grid-template-columns: 1fr; overflow: auto; grid-auto-rows: 380px; }
}
</style>
