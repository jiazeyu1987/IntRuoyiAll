<template>
  <el-dialog v-model="visible" :title="'分配权限角色：' + role?.name" width="96%" top="3vh"
    destroy-on-close :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
    <div v-loading="loading || saving" class="assignment">
      <el-alert type="info" :closable="false" :title="manager
        ? '每位注册部经理必须选择至少一种注册证类型。同一类型可以指定多位经理。'
        : '点击部门筛选人员，勾选用户添加角色。确认保存后生效。'" />
      <div class="columns">
        <section>
          <strong>组织架构 · 含下级部门</strong>
          <DeptTreeSelect v-if="departments.length" ref="tree" class="organization" :departments="departments"
            show-supervisor filter-placeholder="部门或主管姓名" @node-click="pick" />
        </section>
        <section>
          <div class="bar"><strong>{{ departmentName }} · {{ results.length }} 人</strong>
            <el-button v-if="deptId" link type="primary" @click="tree?.reset(); pick()">全部用户</el-button>
          </div>
          <el-input v-model="query" clearable placeholder="搜索用户昵称或用户名称" @input="page = 1" />
          <div class="bar">
            <el-button link type="primary" :disabled="!eligible(current).length" @click="add(current)">添加本页</el-button>
            <el-button link type="primary" :disabled="!eligible(results).length" @click="add(results)">添加全部结果（{{ eligible(results).length }}）</el-button>
            <el-button link :disabled="!batch.length" @click="undo">撤销批量添加</el-button>
          </div>
          <GrantPeople :page="{ list: current, total: results.length }" :selected="selected" :original="original"
            :page-no="page" source-label="角色分配状态" hide-positions @toggle="toggle" @page="page = $event" />
        </section>
        <section>
          <div class="bar"><strong>已分配人员 · {{ selected.length }} 人</strong>
            <el-switch v-model="changesOnly" active-text="仅看变更" />
          </div>
          <el-input v-model="find" clearable placeholder="搜索部门、昵称或用户名称" />
          <el-scrollbar>
            <div v-for="person in assigned" :key="person.id" class="person">
              <div class="bar">
                <strong>{{ person.nickname }}（{{ person.username }}）</strong>
                <el-button link :type="selected.includes(person.id) ? 'danger' : 'primary'" @click="toggle(person.id)">
                  {{ selected.includes(person.id) ? '移除' : '恢复' }}
                </el-button>
              </div>
              <small>{{ person.department }} · {{ status(person.id) }}</small>
              <template v-if="manager && selected.includes(person.id)">
                <RegistrationTypes v-model="types[person.id]" />
                <span v-if="!types[person.id]?.length" class="warning">待配置，请至少选择一种注册证类型</span>
              </template>
            </div>
            <el-empty v-if="!assigned.length" description="暂无匹配人员" :image-size="66" />
          </el-scrollbar>
        </section>
      </div>
    </div>
    <template #footer>
      <div class="bar">
        <strong>已选 {{ selected.length }} 人 · 新增 {{ added.length }} · 移除 {{ removed.length }} · 修改 {{ edited.length }}</strong>
        <div>
          <el-button :disabled="saving || !changes.length" @click="reset">恢复原分配</el-button>
          <el-button :disabled="saving" @click="visible = false">取消</el-button>
          <el-button type="primary" :loading="saving" :disabled="loading || !changes.length" @click="save">保存授权</el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import type { RoleVO } from '@/api/system/role'
import * as PermissionApi from '@/api/system/permission'
import * as DeptApi from '@/api/system/dept'
import { getSelectionPage } from '@/api/system/user'
import { createPermissionAuditIdempotencyKey } from '@/utils/permissionAudit'
import DeptTreeSelect from '../dept/components/DeptTreeSelect.vue'
import { departmentIds, type UserOption } from '../user/components/userPicker'
import GrantPeople from '@/views/dcc/controlled-file/browser/GrantPeople.vue'
import type { Person } from '@/views/dcc/controlled-file/browser/qms-grants'
import RegistrationTypes from './RegistrationTypes.vue'

const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const role = ref<RoleVO>()
const manager = computed(() => role.value?.code === PermissionApi.registrationManagerCode)
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const tree = ref<InstanceType<typeof DeptTreeSelect>>()
const departments = ref<DeptApi.DeptVO[]>([])
const users = ref<UserOption[]>([])
const deptId = ref<number>()
const query = ref('')
const page = ref(1)
const find = ref('')
const changesOnly = ref(false)
const selected = ref<string[]>([])
const original = ref<string[]>([])
const batch = ref<string[]>([])
const types = ref<Record<string, string[]>>({})
const initial = ref<Record<string, string[]>>({})
const added = computed(() => selected.value.filter(id => !original.value.includes(id)))
const removed = computed(() => original.value.filter(id => !selected.value.includes(id)))
const signature = (items: string[] = []) => [...items].sort().join(',')
const edited = computed(() => manager.value ? selected.value.filter(id =>
  original.value.includes(id) && signature(types.value[id]) !== signature(initial.value[id])) : [])
const changes = computed(() => [...added.value, ...edited.value, ...removed.value])
const status = (id: string) => added.value.includes(id) ? '待新增' : removed.value.includes(id) ? '待移除'
  : edited.value.includes(id) ? '待修改' : original.value.includes(id) ? '已分配' : '未分配'
const departmentName = computed(() => departments.value.find(d => d.id === deptId.value)?.name || '全部用户')
const matches = (person: Person, text: string) =>
  [person.nickname, person.username, person.department].some(value => value.toLowerCase().includes(text.trim().toLowerCase()))
const people = computed<Person[]>(() => users.value.map(user => ({
  id: String(user.id), username: user.username || '', nickname: user.nickname || '',
  department: user.deptName || '未分配部门', positions: '', selectable: user.status === 0,
  unavailable: user.status === 0 ? '' : '停用', sources: [status(String(user.id))]
})))
const results = computed(() => {
  const ids = deptId.value ? departmentIds(deptId.value, true, departments.value) : undefined
  return people.value.filter((person, i) => (!ids || ids.includes(Number(users.value[i].deptId))) && matches(person, query.value))
})
const current = computed(() => results.value.slice((page.value - 1) * 10, page.value * 10))
const assigned = computed(() => people.value.filter(person =>
  (changesOnly.value ? changes.value : selected.value).includes(person.id) && matches(person, find.value)))
const pick = (id?: number) => { deptId.value = id; page.value = 1 }
const eligible = (rows: Person[]) => rows.filter(row => row.selectable && !selected.value.includes(row.id))
const add = (rows: Person[]) => {
  batch.value = [...new Set(eligible(rows).map(row => row.id))]
  selected.value.push(...batch.value)
}
const undo = () => {
  selected.value = selected.value.filter(id => !batch.value.includes(id))
  batch.value = []
}
const toggle = (id: string) => {
  batch.value = batch.value.filter(value => value !== id)
  if (selected.value.includes(id)) selected.value = selected.value.filter(value => value !== id)
  else selected.value.push(id)
}
const reset = () => {
  selected.value = [...original.value]
  types.value = Object.fromEntries(users.value.map(user => [user.id, [...(initial.value[user.id] || [])]]))
  batch.value = []
  find.value = ''
  changesOnly.value = false
}
async function loadUsers(scopeRoleId?: number) {
  const list: UserOption[] = []
  for (let pageNo = 1; ; pageNo++) {
    const result = await getSelectionPage({ pageNo, pageSize: 200, scopeRoleId })
    list.push(...result.list)
    if (list.length >= result.total) return list
    if (!result.list.length) throw new Error('人员列表加载不完整，请重试')
  }
}
const open = async (row: RoleVO) => {
  if (loading.value || saving.value) return
  loading.value = true
  role.value = row
  query.value = ''
  pick()
  try {
    const [depts, all, members, scopes] = await Promise.all([
      DeptApi.getSimpleDeptList(), loadUsers(), loadUsers(row.id),
      manager.value ? PermissionApi.getRegistrationScopes() : {}
    ])
    departments.value = depts
    users.value = all
    original.value = [...new Set(members.map(user => String(user.id)))]
    initial.value = scopes
    reset()
    visible.value = true
  } finally { loading.value = false }
}
defineExpose({ open })

const save = async () => {
  if (!role.value || saving.value || loading.value || !changes.value.length) return
  const roleId = role.value.id
  if (manager.value && selected.value.some(id => !types.value[id]?.length)) {
    find.value = ''
    changesOnly.value = false
    return message.error('请为每位注册部经理至少选择一种注册证类型')
  }
  const ids = [...changes.value]
  saving.value = true
  let done = 0
  try {
    const names = new Map(people.value.map(person => [person.id, person.nickname]))
    if (ids.some(id => !names.has(id) || !Number.isSafeInteger(Number(id)) || Number(id) <= 0)) {
      throw new Error('人员列表已变化，请重新打开并核对')
    }
    const summary = ids.slice(0, 8).map(id => status(id) + ' ' + names.get(id)).join('、')
    await message.confirm('确认保存“' + role.value.name + '”的 ' + ids.length + ' 项人员授权变更？\n' +
      summary + (ids.length > 8 ? ' 等' : ''))
    for (const id of ids) {
      const userId = Number(id)
      const roleIds: number[] = await PermissionApi.getUserRoleList(userId)
      const removing = !selected.value.includes(id)
      if (roleIds.includes(roleId) !== original.value.includes(id)) {
        throw new Error('角色分配已变化，请重新打开后核对')
      }
      await PermissionApi.assignUserRole({
        userId, roleIds: removing ? roleIds.filter(value => value !== roleId) : [...new Set([...roleIds, roleId])],
        registrationTypes: manager.value && !removing ? types.value[id] : undefined,
        reason: '权限角色页面' + status(id).slice(1) + '：' + role.value.name + '，用户ID ' + id,
        idempotencyKey: createPermissionAuditIdempotencyKey('USER-ROLE', userId)
      })
      if (removing) original.value = original.value.filter(value => value !== id)
      else if (!original.value.includes(id)) original.value.push(id)
      initial.value[id] = removing ? [] : [...types.value[id]]
      done++
    }
    message.success('已保存 ' + done + ' 项授权变更')
    visible.value = false
  } catch (error) {
    if (error === 'cancel' || error === 'close') return
    message.error('已保存 ' + done + ' 项，后续变更已停止。' + (error instanceof Error ? error.message : '请重新核对'))
    throw error
  } finally {
    saving.value = false
    if (done) emit('success')
  }
}
</script>
<style scoped>
.assignment, section { display: flex; flex-direction: column; gap: 10px; min-height: 0; }
.columns { display: grid; grid-template-columns: minmax(260px, 1fr) minmax(500px, 2fr) minmax(260px, 1.15fr); gap: 12px; height: 68vh; overflow: auto; }
section { min-width: 260px; padding: 12px; border: 1px solid var(--el-border-color-lighter); border-radius: 8px; }
section:nth-child(2) { min-width: 500px; }
.organization, section :deep(.el-table), section > .el-scrollbar { flex: 1; min-height: 0; }
.bar { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.person { padding: 10px 4px; border-bottom: 1px solid var(--el-border-color-lighter); overflow-wrap: anywhere; }
small { color: var(--el-text-color-secondary); }
.warning { color: var(--el-color-danger); font-size: 12px; }
section :deep(.el-pagination) { justify-content: center; }
</style>
