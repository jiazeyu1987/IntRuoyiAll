<template>
  <el-button
    v-hasPermi="['system:permission:assign-role-menu']"
    plain
    type="primary"
    :loading="loading"
    @click="open"
    >租户通用权限</el-button
  >
  <Dialog v-model="visible" title="租户通用权限">
    <p
      >勾选的权限对本租户所有用户生效，包括以后新增的用户。菜单入口和操作权限分别勾选，用户重新登录后可看到菜单。</p
    >
    <el-alert
      v-if="unavailable"
      type="warning"
      :closable="false"
      title="部分原授权已不可用，保存时将移除。"
    />
    <el-tree
      ref="tree"
      class="max-h-360px overflow-auto"
      :data="options"
      :props="defaultProps"
      node-key="id"
      show-checkbox
      check-strictly
      :default-checked-keys="initial"
    />
    <el-input
      v-model="reason"
      type="textarea"
      class="mt-12px"
      maxlength="500"
      show-word-limit
      placeholder="请输入权限变更原因"
    />
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button type="primary" :disabled="!reason.trim()" :loading="saving" @click="save"
        >保存</el-button
      >
    </template>
  </Dialog>
</template>
<script setup lang="ts">
import { ElTree } from 'element-plus'
import { defaultProps, handleTree } from '@/utils/tree'
import { authContextRevision } from '@/utils/auth'
import { createPermissionAuditIdempotencyKey } from '@/utils/permissionAudit'
import { getTenantCommonMenus, saveTenantCommonMenus } from '@/api/system/permission'

const message = useMessage()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const tenantId = ref<number>()
const tree = ref<InstanceType<typeof ElTree>>()
const options = ref<ReturnType<typeof handleTree>>([])
const initial = ref<number[]>([])
const unavailable = ref(0)
const reason = ref('')

watch(authContextRevision, () => {
  visible.value = false
  tenantId.value = undefined
})

const open = async () => {
  const revision = authContextRevision.value
  loading.value = true
  try {
    const config = await getTenantCommonMenus()
    if (revision !== authContextRevision.value) return
    tenantId.value = config.tenantId
    const available = new Set(config.choices.map((m) => m.id))
    initial.value = config.menuIds.filter((id) => available.has(id))
    unavailable.value = config.menuIds.length - initial.value.length
    options.value = handleTree(config.choices)
    reason.value = ''
    visible.value = true
    await nextTick()
    tree.value?.setCheckedKeys(initial.value)
  } finally {
    loading.value = false
  }
}

const save = async () => {
  if (!tenantId.value || !tree.value || !reason.value.trim()) return
  saving.value = true
  try {
    await saveTenantCommonMenus({
      tenantId: tenantId.value,
      menuIds: tree.value.getCheckedKeys() as number[],
      reason: reason.value.trim(),
      idempotencyKey: createPermissionAuditIdempotencyKey('TENANT-COMMON-MENU', tenantId.value)
    })
    visible.value = false
    message.success('租户通用权限已保存')
  } finally {
    saving.value = false
  }
}
</script>
