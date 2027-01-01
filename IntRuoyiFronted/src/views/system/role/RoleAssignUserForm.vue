<template>
  <el-dialog v-model="visible" :title="'分配权限角色：' + role?.name" width="96%" top="3vh"
    destroy-on-close :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving">
    <div v-loading="loading || saving" class="assignment">
      <el-alert type="info" :closable="false" :title="manager
        ? '每位注册部经理必须选择至少一种注册证类型。同一类型可以指定多位经理。'
        : allowDepartments
          ? '点击部门名筛选，勾选部门授权本部门及下级，随调岗更新。红勾排除本角色的所有部门授权，调岗后仍排除。个人直授独立保留。'
          : '该角色不支持新增部门授权。可点击部门筛选人员，逐人分配。'" />
      <div class="columns">
        <section>
          <strong>组织架构 · 含下级有效人数</strong>
          <DeptTreeSelect v-if="departments.length" ref="tree" class="organization" :departments="departments"
            show-supervisor filter-placeholder="部门或主管姓名" @node-click="pick">
            <template #node="{ data }">
              <div class="department">
                <el-checkbox :model-value="deptIds.includes(data.id)" :aria-label="'授权部门 ' + data.name"
                  :disabled="!allowDepartments && !originalDepts.includes(data.id)"
                  @click.stop @change="toggleDept(data.id)" />
                <span>{{ data.name }}
                  <small>主管 · {{ data.supervisor?.userName || '未配置' }}</small>
                </span>
                <small>{{ inherited(data.id) ? '已覆盖 · ' : '' }}{{ counts.get(data.id) || 0 }}</small>
              </div>
            </template>
          </DeptTreeSelect>
        </section>
        <section>
          <div class="bar"><strong>{{ departmentName }} · {{ results.length }} 人</strong>
            <el-button v-if="deptId" link type="primary" @click="tree?.reset(); pick()">全部用户</el-button>
          </div>
          <el-input v-model="query" clearable placeholder="搜索用户昵称或用户名称" @input="page = 1" />
          <div class="bar">
            <el-button link type="primary" :disabled="!eligible(current).length" @click="add(current)">直授本页</el-button>
            <el-button link type="primary" :disabled="!eligible(results).length" @click="add(results)">直授全部结果（{{ eligible(results).length }}）</el-button>
            <el-button link :disabled="!batch.length" @click="undo">撤销批量添加</el-button>
          </div>
          <GrantPeople :page="{ list: current, total: results.length }" :selected="selected" :original="original"
            :page-no="page" selection-label="直授" source-label="角色授权来源" hide-positions @toggle="toggle" @page="page = $event">
            <template #before-selection>
              <el-table-column v-if="deptIds.length || excluded.length" width="62" align="center">
                <template #header><span class="warning">排除</span></template>
                <template #default="{ row }">
                  <el-checkbox v-if="covered.has(row.id) || excluded.includes(row.id)" class="exclude"
                    :aria-label="'排除部门授权 ' + row.username" :model-value="excluded.includes(row.id)"
                    @change="toggleExclusion(row.id)" />
                </template>
              </el-table-column>
            </template>
          </GrantPeople>
        </section>
        <section>
          <strong>直接授权对象 · {{ selected.length + deptIds.length }}</strong>
          <el-input v-model="find" clearable placeholder="搜索部门、昵称或用户名称" />
          <el-radio-group v-model="kind" size="small">
            <el-radio-button v-for="item in ['全部', '部门', '个人', '已排除', '变更']" :key="item" :value="item">{{ item }}</el-radio-button>
          </el-radio-group>
          <el-scrollbar>
            <div v-for="id in assignedDepts" :key="'dept-' + id" class="person">
              <div class="bar">
                <strong>{{ deptName(id) }}</strong>
                <el-button link :type="deptIds.includes(id) ? 'danger' : 'primary'" @click="toggleDept(id, false)">
                  {{ deptIds.includes(id) ? '移除' : '恢复' }}
                </el-button>
              </div>
              <small>部门及下级 · {{ !deptIds.includes(id) ? '待移除' : originalDepts.includes(id) ? '已授权' : '待新增' }}</small>
            </div>
            <div v-for="person in exclusions" :key="'ex-' + person.id" class="person">
              <div class="bar">
                <strong>{{ person.nickname }}（{{ person.username }}）</strong>
                <el-button link type="primary" @click="toggleExclusion(person.id)">
                  {{ excluded.includes(person.id) ? '恢复' : '重新排除' }}
                </el-button>
              </div>
              <small class="warning">{{ exclusionLabel(person.id) }}</small>
            </div>
            <div v-for="person in assigned" :key="person.id" class="person">
              <div class="bar">
                <strong>{{ person.nickname }}（{{ person.username }}）</strong>
                <el-button link :type="selected.includes(person.id) ? 'danger' : 'primary'" @click="toggle(person.id)">
                  {{ selected.includes(person.id) ? '移除' : '恢复' }}
                </el-button>
              </div>
              <small>个人 · {{ person.department }} · {{ status(person.id) }}</small>
              <template v-if="manager && selected.includes(person.id)">
                <RegistrationTypes v-model="types[person.id]" />
                <span v-if="!types[person.id]?.length" class="warning">待配置，请至少选择一种注册证类型</span>
              </template>
            </div>
            <el-empty v-if="!assigned.length && !assignedDepts.length && !exclusions.length" description="暂无匹配的授权对象" :image-size="66" />
          </el-scrollbar>
        </section>
      </div>
    </div>
    <template #footer>
      <div class="bar">
        <strong>部门 {{ deptIds.length }} · 个人 {{ selected.length }} · <span class="warning">排除 {{ excluded.length }} 人</span>
          · 去重覆盖 {{ effective.size }} 人（+{{ gained }} / −{{ lost }}）{{ dirty ? '未保存' : '' }}</strong>
        <div>
          <el-button :disabled="saving || !dirty" @click="reset">恢复原分配</el-button>
          <el-button :disabled="saving" @click="visible = false">取消</el-button>
          <el-button type="primary" :loading="saving" :disabled="loading || !dirty" @click="save">保存授权</el-button>
        </div>
      </div>
    </template>
  </el-dialog>
</template>
<script setup lang="ts">
import type { RoleVO } from '@/api/system/role'
import * as PermissionApi from '@/api/system/permission'
import type * as DeptApi from '@/api/system/dept'
import { getDepartmentTree, getSelectionPage } from '@/api/system/user'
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
const kind = ref('全部')
const allowDepartments = ref(false)
const deptIds = ref<number[]>([])
const originalDepts = ref<number[]>([])
const excluded = ref<string[]>([])
const originalExcluded = ref<string[]>([])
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
const changedIds = <T,>(before: T[], after: T[]) => [
  ...after.filter(id => !before.includes(id)), ...before.filter(id => !after.includes(id))
]
const deptChanges = computed(() => changedIds(originalDepts.value, deptIds.value))
const exclusionChanges = computed(() => changedIds(originalExcluded.value, excluded.value))
const dirty = computed(() => !!(changes.value.length || deptChanges.value.length || exclusionChanges.value.length))
const deptMap = computed(() => new Map(departments.value.map(d => [d.id, d])))
const deptName = (id: number) => deptMap.value.get(id)?.name || '已停用或删除的部门（' + id + '）'
const paths = computed(() => {
  const result = new Map<number, number[]>()
  for (const dept of departments.value) {
    const path = new Set<number>()
    let node = deptMap.value.get(dept.id)
    while (node && !path.has(node.id)) {
      path.add(node.id)
      node = deptMap.value.get(node.parentId)
    }
    result.set(dept.id, [...path])
  }
  return result
})
const inherited = (id: number) => paths.value.get(id)?.some(parent => parent !== id && deptIds.value.includes(parent))
const counts = computed(() => {
  const result = new Map<number, number>()
  for (const u of users.value) {
    if (u.status !== 0) continue
    for (const id of paths.value.get(Number(u.deptId)) || []) result.set(id, (result.get(id) || 0) + 1)
  }
  return result
})
const sourcesByUser = (roots: number[]) => {
  const result = new Map<string, number[]>()
  const selectedDepts = new Set(roots)
  for (const user of users.value) {
    if (user.status !== 0) continue
    const matches = paths.value.get(Number(user.deptId))?.filter(id => selectedDepts.has(id))
    if (matches?.length) result.set(String(user.id), matches)
  }
  return result
}
const covered = computed(() => sourcesByUser(deptIds.value))
const coverage = (direct: string[], departments: Map<string, number[]>, exceptions: string[]) => {
  const ids = new Set(direct)
  const skipped = new Set(exceptions)
  return new Set(users.value.filter(u => {
    const id = String(u.id)
    return u.status === 0 && (ids.has(id) || (departments.has(id) && !skipped.has(id)))
  }).map(u => String(u.id)))
}
const effective = computed(() => coverage(selected.value, covered.value, excluded.value))
const previous = computed(() => coverage(original.value, sourcesByUser(originalDepts.value), originalExcluded.value))
const gained = computed(() => [...effective.value].filter(id => !previous.value.has(id)).length)
const lost = computed(() => [...previous.value].filter(id => !effective.value.has(id)).length)
const exclusionLabel = (id: string) => {
  if (!excluded.value.includes(id)) return '待恢复部门授权'
  if (selected.value.includes(id)) return '已排除部门授权，仍有个人直授'
  return covered.value.has(id) ? '已排除部门授权' : '已排除 · 当前不在授权部门'
}
const sources = (id: string) => {
  if (excluded.value.includes(id)) return [exclusionLabel(id)]
  const result = (covered.value.get(id) || []).map(dept => '部门 · ' + deptName(dept))
  if (selected.value.includes(id) || removed.value.includes(id)) result.unshift('个人 · ' + status(id))
  return result
}
const departmentName = computed(() => departments.value.find(d => d.id === deptId.value)?.name || '全部用户')
const matches = (person: Person, text: string) =>
  [person.nickname, person.username, person.department].some(value => value.toLowerCase().includes(text.trim().toLowerCase()))
const people = computed<Person[]>(() => users.value.map(user => ({
  id: String(user.id), username: user.username || '', nickname: user.nickname || '',
  department: user.deptName || '未分配部门', positions: '', selectable: user.status === 0,
  unavailable: user.status === 0 ? '' : '停用', sources: sources(String(user.id))
})))
const results = computed(() => {
  const ids = deptId.value ? departmentIds(deptId.value, true, departments.value) : undefined
  return people.value.filter((person, i) => (!ids || ids.includes(Number(users.value[i].deptId))) && matches(person, query.value))
})
const current = computed(() => results.value.slice((page.value - 1) * 10, page.value * 10))
const assigned = computed(() => people.value.filter(person =>
  (kind.value === '变更' ? changes.value : ['全部', '个人'].includes(kind.value) ? selected.value : [])
    .includes(person.id) && matches(person, find.value)))
const assignedDepts = computed(() =>
  (kind.value === '变更' ? deptChanges.value : ['全部', '部门'].includes(kind.value) ? deptIds.value : [])
    .filter(id => deptName(id).toLowerCase().includes(find.value.trim().toLowerCase())))
const exclusions = computed(() => people.value.filter(person =>
  (kind.value === '变更' ? exclusionChanges.value : ['全部', '已排除'].includes(kind.value) ? excluded.value : [])
    .includes(person.id) && matches(person, find.value)))
const pick = (id?: number) => { deptId.value = id; page.value = 1 }
const toggleDept = (id: number, focus = true) => {
  if (deptIds.value.includes(id)) {
    deptIds.value = deptIds.value.filter(value => value !== id)
    // An unsaved exclusion cannot be created for someone no longer in a selected branch.
    excluded.value = excluded.value.filter(uid => covered.value.has(uid) || originalExcluded.value.includes(uid))
    return
  }
  if (!allowDepartments.value && !originalDepts.value.includes(id)) return
  deptIds.value.push(id)
  if (focus) {
    query.value = ''
    pick(id)
    tree.value?.setCurrent(id)
  }
}
const toggleExclusion = (id: string) => {
  if (excluded.value.includes(id)) excluded.value = excluded.value.filter(value => value !== id)
  else if (covered.value.has(id) || originalExcluded.value.includes(id)) excluded.value.push(id)
}
const eligible = (rows: Person[]) => rows.filter(row => row.selectable && !selected.value.includes(row.id)
  && !covered.value.has(row.id) && !excluded.value.includes(row.id))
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
  kind.value = '全部'
  deptIds.value = [...originalDepts.value]
  excluded.value = [...originalExcluded.value]
}
async function loadUsers() {
  const list: UserOption[] = []
  for (let pageNo = 1; ; pageNo++) {
    const result = await getSelectionPage({ pageNo, pageSize: 200 })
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
    const [depts, all, targets, scopes] = await Promise.all([
      getDepartmentTree(), loadUsers(), PermissionApi.getRoleTargets(row.id),
      manager.value ? PermissionApi.getRegistrationScopes() : {}
    ])
    departments.value = depts
    users.value = all
    original.value = targets.userIds.map(String)
    originalDepts.value = targets.deptIds
    originalExcluded.value = targets.excludedUserIds.map(String)
    allowDepartments.value = targets.allowDepartments
    initial.value = scopes
    reset()
    visible.value = true
  } finally { loading.value = false }
}
defineExpose({ open })

const save = async () => {
  if (!role.value || saving.value || loading.value || !dirty.value) return
  const roleId = role.value.id
  if (manager.value && selected.value.some(id => !types.value[id]?.length)) {
    find.value = ''
    kind.value = '个人'
    return message.error('请为每位注册部经理至少选择一种注册证类型')
  }
  const ids = [...changes.value]
  saving.value = true
  let done = 0
  try {
    const names = new Map(people.value.map(person => [person.id, person.nickname]))
    if (deptIds.value.some(id => !Number.isSafeInteger(id) || id <= 0)
      || [...ids, ...exclusionChanges.value].some(id => !names.has(id) || !Number.isSafeInteger(Number(id)) || Number(id) <= 0)) {
      throw new Error('人员列表已变化，请重新打开并核对')
    }
    const lines = [
      ...deptChanges.value.map(id => (deptIds.value.includes(id) ? '授权部门 ' : '移除部门 ') + deptName(id)),
      ...exclusionChanges.value.map(id => (excluded.value.includes(id) ? '排除 ' : '恢复 ') + names.get(id)),
      ...ids.map(id => status(id) + ' ' + names.get(id))
    ]
    const retained = excluded.value.filter(id => selected.value.includes(id))
    const warning = retained.length ? '\n仍有个人直授：' + retained.map(id => names.get(id)).join('、') : ''
    await message.confirm('确认保存“' + role.value.name + '”的 ' + lines.length + ' 项授权变更？\n' +
      lines.slice(0, 8).join('、') + (lines.length > 8 ? ' 等' : '') +
      '\n有效覆盖 ' + previous.value.size + ' → ' + effective.value.size + ' 人' + warning)
    const departmentEdits = deptChanges.value.length + exclusionChanges.value.length
    if (departmentEdits) {
      await PermissionApi.assignRoleDepartments({
        roleId, expectedDeptIds: originalDepts.value, deptIds: deptIds.value,
        expectedExcludedUserIds: originalExcluded.value.map(Number), excludedUserIds: excluded.value.map(Number),
        reason: '权限角色页面调整部门授权及排除人员：' + role.value.name,
        idempotencyKey: createPermissionAuditIdempotencyKey('ROLE-DEPARTMENT', roleId)
      })
      originalDepts.value = [...deptIds.value]
      originalExcluded.value = [...excluded.value]
      done += departmentEdits
    }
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
.organization { overflow: auto; }
.department { display: flex; align-items: center; gap: 8px; flex: 1; min-width: 0; padding: 4px 8px 4px 0; }
.department span { flex: 1; white-space: normal; overflow-wrap: anywhere; line-height: 1.45; }
.department small { display: block; }
.exclude {
  --el-checkbox-checked-bg-color: var(--el-color-danger-light-9);
  --el-checkbox-checked-input-border-color: var(--el-color-danger);
  --el-checkbox-checked-icon-color: var(--el-color-danger);
  --el-checkbox-input-border-color-hover: var(--el-color-danger);
}
.exclude :deep(.el-checkbox__input.is-checked .el-checkbox__inner::after) {
  border-color: var(--el-color-danger);
  border-width: 0 2px 2px 0;
}
section :deep(.el-pagination) { justify-content: center; }
</style>
