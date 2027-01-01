<template>
  <Dialog
    v-model="visible"
    :title="`克隆租户 · ${source?.name}`"
    width="min(920px, 96vw)"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    :before-close="beforeClose"
    @closed="reset"
  >
    <el-steps :active="step" simple class="mb-16px" finish-status="success">
      <el-step title="选择目标" />
      <el-step title="勾选范围" />
      <el-step title="核对并克隆" />
    </el-steps>
    <section v-loading="busy && !copying" class="clone-body">
      <template v-if="step === 0">
        <el-radio-group v-model="mode" class="mb-16px">
          <el-radio-button value="new">新建租户</el-radio-button>
          <el-radio-button value="existing">已有租户</el-radio-button>
        </el-radio-group>
        <el-form
          v-if="mode === 'new'"
          ref="formRef"
          :model="form"
          label-position="top"
          :rules="rules"
          class="field-grid"
        >
          <el-form-item label="新租户名称" prop="name">
            <el-input
              v-model.trim="form.name"
              maxlength="30"
              placeholder="名称不能与其他租户重复"
            />
          </el-form-item>
          <el-form-item label="租户套餐" prop="packageId">
            <el-select v-model="form.packageId" placeholder="选择授权范围">
              <el-option v-for="pkg in packages" :key="pkg.id" :label="pkg.name" :value="pkg.id" />
            </el-select>
          </el-form-item>
          <el-form-item label="联系人" prop="contactName"
            ><el-input v-model.trim="form.contactName" maxlength="30"
          /></el-form-item>
          <el-form-item label="联系手机" prop="contactMobile"
            ><el-input v-model.trim="form.contactMobile" maxlength="11" placeholder="选填"
          /></el-form-item>
          <el-form-item label="独立管理员账号" prop="username">
            <el-input
              v-model.trim="form.username"
              autocomplete="off"
              placeholder="不能与要复制的账号重名"
            />
          </el-form-item>
          <el-form-item label="管理员初始密码" prop="password">
            <el-input
              v-model="form.password"
              autocomplete="new-password"
              type="password"
              show-password
              placeholder="至少 8 位，含大小写字母、数字和特殊字符"
            />
          </el-form-item>
          <el-form-item label="账号额度（含管理员）" prop="accountCount">
            <el-input-number
              v-model="form.accountCount"
              :min="1"
              :precision="0"
              controls-position="right"
            />
          </el-form-item>
          <el-form-item label="到期时间" prop="expireTime">
            <el-date-picker
              v-model="form.expireTime"
              type="datetime"
              value-format="x"
              placeholder="请选择未来的时间"
            />
          </el-form-item>
        </el-form>
        <template v-else>
          <el-select
            v-model="targetId"
            filterable
            placeholder="选择已启用且未过期的目标租户"
            class="mb-16px"
          >
            <el-option
              v-for="item in targets"
              :key="item.id"
              :value="item.id"
              :label="`${item.name}（${item.id}）`"
            />
          </el-select>
          <el-alert
            type="warning"
            :closable="false"
            title="不合并、不覆盖。选中的组织模块须处于初始化状态，保留原管理员；复制业务数据时目标不能有业务数据、更新历史或相关生产记录。"
          />
        </template>
      </template>
      <template v-else-if="step === 1">
        <div class="template-bar">
          <el-select
            v-model="templateId"
            clearable
            placeholder="使用我的克隆模板"
            @change="applyTemplate"
          >
            <el-option
              v-for="item in catalog.templates"
              :key="item.id"
              :label="item.name"
              :value="item.id"
            />
          </el-select>
          <el-popconfirm title="删除这个范围模板？不影响租户数据。" @confirm="removeTemplate">
            <template #reference
              ><el-button :disabled="!templateId || busy" link type="danger"
                >删除模板</el-button
              ></template
            >
          </el-popconfirm>
          <el-button :disabled="busy" @click="selectAll">全选已支持项</el-button>
          <el-button :disabled="busy" @click="clearAll">清空</el-button>
        </div>
        <p class="muted"
          >模板只保存勾选范围。即使全选，也不会复制工艺、审批、生产执行、批记录或附件。</p
        >
        <div v-for="group in groups" :key="group.name" class="scope-group">
          <el-checkbox
            :model-value="group.all"
            :indeterminate="group.partial"
            @change="toggleGroup(group.codes, !!$event)"
          >
            <strong>{{ businessDisplayText(group.name) }}</strong>
          </el-checkbox>
          <el-checkbox-group v-model="selected" class="options" @change="templateId = undefined">
            <el-checkbox v-for="item in group.items" :key="item.code" :value="item.code">{{
              businessDisplayText(item.label)
            }}</el-checkbox>
          </el-checkbox-group>
        </div>
        <el-alert v-if="missing.length" type="warning" :closable="false" title="尚未勾选必要依赖">
          {{ missing.map((item) => businessDisplayText(item.label)).join('、') }}
          <el-button type="primary" link @click="includeMissing">勾选这些依赖</el-button>
        </el-alert>
        <div v-if="hasErp" class="muted"
          >来源和目标须使用相同的数据连接地址及账套。已有目标请先关闭数据连接外部写入和自动更新。</div
        >
        <div class="template-bar save-bar">
          <el-input
            v-model.trim="templateName"
            maxlength="60"
            placeholder="模板名，如：人员、权限和物料"
          />
          <el-button :disabled="!ready || !templateName" @click="saveTemplate"
            >保存为我的模板</el-button
          >
        </div>
      </template>
      <template v-else-if="result">
        <el-alert
          v-if="result.copied"
          type="success"
          :closable="false"
          :title="`克隆完成，目标租户：${result.targetName}（${result.targetTenantId}）`"
        />
        <el-alert
          v-else-if="copying"
          type="info"
          :closable="false"
          title="正在写入并校验。大量数据可能需要数小时，请勿关闭页面或重复提交。"
        />
        <el-alert
          v-else
          type="warning"
          :closable="false"
          title="请核对复制方向和数量。预检查 15 分钟内有效，确认后会写入目标租户。"
        />
        <h3
          >{{ result.sourceName }}（{{ result.sourceTenantId }}） → {{ result.targetName
          }}{{ result.targetTenantId ? `（${result.targetTenantId}）` : '（新建）' }}</h3
        >
        <ul class="notices"
          ><li v-for="notice in result.notices" :key="notice">{{ businessDisplayText(notice) }}</li></ul
        >
        <el-table :data="result.tables" size="small" max-height="310" stripe>
          <el-table-column prop="label" label="内容">
            <template #default="{ row }">{{ businessDisplayText(row.label) }}</template>
          </el-table-column>
          <el-table-column
            prop="count"
            :label="result.copied ? '已复制条数' : '预计条数'"
            width="140"
            align="right"
          />
        </el-table>
      </template>
    </section>
    <template #footer>
      <div class="clone-footer">
        <span v-if="result">合计 {{ Number(result.total).toLocaleString() }} 条记录</span>
        <span v-else-if="step === 1">已选 {{ selected.length }} 项</span>
        <div class="actions">
          <el-button :disabled="busy" @click="visible = false">{{
            result?.copied ? '关闭' : '取消'
          }}</el-button>
          <el-button v-if="step > 0 && !result?.copied" :disabled="busy" @click="back"
            >上一步</el-button
          >
          <el-button
            v-if="step === 0"
            type="primary"
            :disabled="busy || !catalog.options.length"
            @click="next"
            >选择范围</el-button
          >
          <el-button
            v-if="step === 1"
            type="primary"
            :disabled="!ready"
            :loading="previewing"
            @click="preview"
            >检查并预览</el-button
          >
          <el-button
            v-if="result && !result.copied"
            type="primary"
            :disabled="busy"
            :loading="copying"
            @click="execute"
            >确认克隆</el-button
          >
        </div>
      </div>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { businessDisplayText } from '@/utils/errorMessage'
import type { FormInstance, FormRules } from 'element-plus'
import type { TenantPackageVO } from '@/api/system/tenantPackage'
import type { TenantVO } from '@/api/system/tenant'
import * as api from '@/api/erp/tenantCopy/clone'

defineProps<{ packages: TenantPackageVO[] }>()
const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const visible = ref(false)
const source = ref<TenantVO>()
const mode = ref<'new' | 'existing'>('new')
const targetId = ref<number>()
const formRef = ref<FormInstance>()
const blank = (): api.NewTenant => ({
  name: '',
  contactName: '',
  contactMobile: '',
  username: '',
  password: '',
  accountCount: 1,
  expireTime: '',
  status: 0
})
const form = ref(blank())
const rules: FormRules = {
  name: [{ required: true, message: '请填写租户名称' }],
  packageId: [{ required: true, message: '请选择套餐' }],
  contactName: [{ required: true, message: '请填写联系人' }],
  contactMobile: [{ pattern: /^1[3-9]\d{9}$/, message: '请输入 11 位手机号' }],
  username: [
    { required: true, pattern: /^[a-zA-Z0-9]{4,30}$/, message: '请使用 4–30 位字母或数字' }
  ],
  password: [{ required: true, min: 8, message: '请填写至少 8 位的管理员初始密码' }],
  accountCount: [{ required: true, message: '请填写账号额度' }],
  expireTime: [{ required: true, message: '请选择到期时间' }]
}
const selected = ref<string[]>([])
const catalog = ref<api.CloneCatalog>({ options: [], templates: [], targets: [] })
const templateId = ref<number>()
const templateName = ref('')
const result = ref<api.CloneResult>()
const loading = ref(false)
const previewing = ref(false)
const copying = ref(false)
const busy = computed(() => loading.value || previewing.value || copying.value)
const step = computed(() => (result.value ? (result.value.copied ? 3 : 2) : choosing.value ? 1 : 0))
const choosing = ref(false)
const targets = computed(() => catalog.value.targets.filter((t) => t.id !== source.value?.id))
const hasErp = computed(() =>
  catalog.value.options.some(
    (item) => item.group !== '系统管理' && selected.value.includes(item.code)
  )
)
const groups = computed(() =>
  [...new Set(catalog.value.options.map((item) => item.group))].map((name) => {
    const items = catalog.value.options.filter((item) => item.group === name)
    const codes = items.map((item) => item.code)
    const count = codes.filter((code) => selected.value.includes(code)).length
    return {
      name,
      items,
      codes,
      all: count === codes.length,
      partial: count > 0 && count < codes.length
    }
  })
)
const missing = computed(() => {
  const needed = new Set(selected.value)
  for (const code of needed) {
    const option = catalog.value.options.find((item) => item.code === code)
    if (!option) throw new Error('克隆模块已失效，请重新选择')
    option.requires.forEach((dependency) => needed.add(dependency))
  }
  return catalog.value.options.filter(
    (item) => needed.has(item.code) && !selected.value.includes(item.code)
  )
})
const ready = computed(() => !busy.value && selected.value.length > 0 && !missing.value.length)
const beforeClose = (done: () => void) => {
  if (!busy.value) done()
}
const reset = () => {
  form.value = blank()
  result.value = undefined
  targetId.value = undefined
  mode.value = 'new'
  choosing.value = false
  templateName.value = ''
  clearAll()
}
const open = async (row: TenantVO) => {
  if (loading.value || visible.value) return
  reset()
  source.value = row
  form.value.packageId = row.packageId
  form.value.accountCount = Number(row.accountCount) + 1
  loading.value = true
  try {
    catalog.value = await api.getCloneCatalog()
    visible.value = true
  } finally {
    loading.value = false
  }
}
const next = async () => {
  if (mode.value === 'new') {
    if (!formRef.value) return
    let valid = false
    await formRef.value.validate((ok) => {
      valid = ok
    })
    if (!valid) return
  } else if (!targetId.value) return message.warning('请选择目标租户')
  choosing.value = true
}
const back = () => {
  if (result.value) result.value = undefined
  else choosing.value = false
}
const toggleGroup = (codes: string[], checked: boolean) => {
  templateId.value = undefined
  selected.value = checked
    ? [...new Set([...selected.value, ...codes])]
    : selected.value.filter((code) => !codes.includes(code))
}
const clearAll = () => {
  selected.value = []
  templateId.value = undefined
}
const selectAll = () =>
  toggleGroup(
    catalog.value.options.map((item) => item.code),
    true
  )
const includeMissing = () =>
  toggleGroup(
    missing.value.map((item) => item.code),
    true
  )
const applyTemplate = () => {
  const saved = catalog.value.templates.find((t) => t.id === templateId.value)
  if (!saved) return
  if (saved.scopes.some((code) => !catalog.value.options.some((item) => item.code === code))) {
    selected.value = []
    return message.error('此模板包含已停用的模块，请重新选择范围')
  }
  selected.value = [...saved.scopes]
}
const saveTemplate = async () => {
  if (!ready.value || !templateName.value) return
  loading.value = true
  try {
    await api.saveCloneTemplate(templateName.value, selected.value)
    catalog.value = await api.getCloneCatalog()
    templateId.value = catalog.value.templates.find((t) => t.name === templateName.value)?.id
    templateName.value = ''
    message.success('已保存克隆范围')
  } finally {
    loading.value = false
  }
}
const removeTemplate = async () => {
  if (!templateId.value || busy.value) return
  loading.value = true
  try {
    await api.deleteCloneTemplate(templateId.value)
    catalog.value = await api.getCloneCatalog()
    templateId.value = undefined
    message.success('已删除模板')
  } finally {
    loading.value = false
  }
}
const request = (): api.CloneRequest => ({
  sourceTenantId: source.value!.id,
  scopes: [...selected.value],
  ...(mode.value === 'new' ? { newTenant: { ...form.value } } : { targetTenantId: targetId.value })
})
const preview = async () => {
  if (!ready.value) return
  previewing.value = true
  try {
    result.value = await api.previewClone(request())
  } finally {
    previewing.value = false
  }
}
const execute = async () => {
  if (busy.value || !result.value?.previewId) return
  copying.value = true
  try {
    result.value = await api.executeClone({ ...request(), previewId: result.value.previewId })
    emit('success')
  } finally {
    copying.value = false
    if (!result.value?.copied) result.value = undefined
    else form.value.password = ''
  }
}
watch(visible, (value) => {
  if (!value) form.value.password = ''
})
defineExpose({ open })
</script>

<style scoped>
.clone-body {
  max-height: 58vh;
  overflow: auto;
  padding: 0 8px 4px 0;
}
.field-grid,
.options {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 300px), 1fr));
  column-gap: 20px;
}
.options {
  grid-template-columns: repeat(auto-fit, minmax(min(100%, 225px), 1fr));
  padding-left: 22px;
}
.options :deep(.el-checkbox) {
  margin-right: 0;
}
.clone-footer,
.template-bar,
.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-wrap: wrap;
}
.template-bar .el-select,
.save-bar .el-input {
  flex: 1;
  min-width: 175px;
}
.template-bar :deep(.el-button),
.actions :deep(.el-button) {
  margin-left: 0;
}
.scope-group {
  border-top: 1px solid var(--el-border-color-lighter);
  padding: 6px 0;
}
.muted,
.notices {
  color: var(--el-text-color-secondary);
  font-size: 13px;
  line-height: 1.65;
}
.notices {
  padding-left: 20px;
}
.save-bar {
  margin-top: 14px;
}
.actions {
  margin-left: auto;
}
</style>
