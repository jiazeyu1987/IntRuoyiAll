<template>
  <el-card class="mb-16px" v-loading="loading">
    <el-alert v-if="error" :title="error" type="error" :closable="false" show-icon />
    <el-select
      v-model="group"
      filterable
      aria-label="筛选工序或任务分组"
      class="my-12px"
      style="width: min(520px, 100%)"
      ><el-option label="全部" value="全部" /><el-option
        v-for="name in groups"
        :key="name"
        :label="displayGroup(name)"
        :value="name"
    /></el-select>
    <el-table :data="shown" max-height="520" empty-text="无可更正的人工记录">
      <el-table-column prop="group" label="分组" width="110">
        <template #default="{ row }">{{ displayGroup(row.group) }}</template>
      </el-table-column>
      <el-table-column prop="label" label="记录内容" min-width="220" />
      <el-table-column label="当前值" min-width="180"
        ><template #default="{ row }"
          >{{ displayValue(row.currentValue, row) }}
          <el-tag v-if="row.revision" type="warning">已更正</el-tag></template
        ></el-table-column
      >
      <el-table-column label="原始值（保留）" min-width="160"
        ><template #default="{ row }">{{
          displayValue(row.originalValue, row)
        }}</template></el-table-column
      >
      <el-table-column label="操作" width="140"
        ><template #default="{ row }"
          ><el-button link type="primary" @click="open(row)">{{
            editable ? '更正 / 历史' : '查看历史'
          }}</el-button></template
        ></el-table-column
      >
    </el-table>
    <el-collapse class="mt-12px"
      ><el-collapse-item title="附件版本（保留所有旧文件）"
        ><el-table :data="versions"
          ><el-table-column prop="fileName" label="文件名" min-width="220" /><el-table-column
            prop="categoryKey"
            label="资料分类"
            min-width="180"
          /><el-table-column prop="sha256" label="文件指纹" min-width="240" /><el-table-column
            label="操作"
            width="100"
            ><template #default="{ row }"
              ><el-button link type="primary" @click="previewVersion(row)"
                >预览</el-button
              ></template
            ></el-table-column
          ></el-table
        ></el-collapse-item
      ></el-collapse
    ><el-collapse class="mt-12px"
      ><el-collapse-item title="批次全部更正历史" name="history"
        ><el-table :data="allHistory" max-height="420"
          ><el-table-column prop="label" label="字段" min-width="180" /><el-table-column
            prop="beforeValue"
            label="修改前"
            min-width="140" /><el-table-column
            prop="afterValue"
            label="修改后"
            min-width="140" /><el-table-column
            prop="actorName"
            label="修改人"
            width="120" /><el-table-column
            label="实际完成时间" min-width="180">
          <template #default="{ row }">
            <SignatureTimeLink :signer="row.actorName" :signature-id="row.signatureId"
              :signed-at="row.signedAt" :completed-at="row.completedAt" />
          </template>
        </el-table-column><el-table-column
            prop="reason"
            label="原因"
            min-width="280" /></el-table></el-collapse-item
    ></el-collapse>
  </el-card>
  <ElectronicSignatureDialog
    v-if="selected"
    v-model="visible"
    :title="selected.label"
    width="min(960px, 95vw)"
    :close-on-click-modal="false"
    :show-close="!saving"
    :close-on-press-escape="!saving"
    v-model:credential="password"
    :signature="signatureFields"
    :confirm-action="save"
    :loading="saving"
    :blocked="(selected.type === 'file' ? !file : !hasChanges) || !reason.trim() || !password"
    :signing="editable && !selected.blockedReason"
  >
    <p
      >原始值：{{ displayValue(selected.originalValue, selected) }}　当前值：{{
        displayValue(selected.currentValue, selected)
      }}</p
    >
    <el-alert
      v-if="selected.blockedReason"
      :title="selected.blockedReason"
      type="warning"
      :closable="false"
    />
    <el-alert v-if="saveError" :title="saveError" type="error" :closable="false" />
    <el-table
      :data="
        selected.history.map((entry) => ({
          ...entry,
          beforeValue: displayValue(entry.beforeValue, selected),
          afterValue: displayValue(entry.afterValue, selected)
        }))
      "
      max-height="300"
      ><el-table-column prop="beforeValue" label="修改前" min-width="130" /><el-table-column
        prop="afterValue"
        label="修改后"
        min-width="130" /><el-table-column
        prop="actorName"
        label="修改人"
        width="110" /><el-table-column
        label="实际完成时间" min-width="180">
          <template #default="{ row }">
            <SignatureTimeLink :signer="row.actorName" :signature-id="row.signatureId"
              :signed-at="row.signedAt" :completed-at="row.completedAt" />
          </template>
        </el-table-column><el-table-column prop="reason" label="原因" min-width="260"
    /></el-table>
    <el-form
      v-if="editable && !selected.blockedReason"
      label-position="top"
      :disabled="saving"
      class="mt-12px"
    >
      <div v-if="selected.type === 'production_quantities'">
        <el-form-item label="生产数量"
          ><el-input-number v-model="production.outputQuantity" :min="0"
        /></el-form-item>
        <h4>损耗原因与数量</h4>
        <div v-for="(loss, index) in production.lossDetails" :key="index" class="sample-editor-row"
          ><el-select v-model="loss.reasonId"
            ><el-option
              v-for="option in editorOptions"
              :key="String(option.value)"
              :label="option.label"
              :value="option.value" /></el-select
          ><el-input-number v-model="loss.quantity" :min="0" /><el-button
            type="danger"
            @click="production.lossDetails.splice(index, 1)"
            >删除</el-button
          ></div
        >
        <el-button
          @click="
            production.lossDetails.push({
              reasonId: selected.options[0]?.value as string | number,
              quantity: 0
            })
          "
          >添加损耗原因</el-button
        >
        <h4>物料产量与损耗</h4
        ><div
          v-for="material in production.materials"
          :key="material.materialId"
          class="sample-editor-row"
          ><span>物料 {{ material.materialId }}</span
          ><el-form-item label="产量"
            ><el-input-number v-model="material.outputQuantity" :min="0" /></el-form-item
          ><el-form-item label="损耗"
            ><el-input-number v-model="material.lossQuantity" :min="0" /></el-form-item
        ></div>
      </div>
      <div v-else-if="selected.type === 'pqc_samples'">
        <el-form-item label="检验损耗数量"
          ><el-input-number v-model="samples.scrapQuantity" :min="0" :precision="0"
        /></el-form-item>
        <section v-for="option in editorOptions" :key="String(option.value)" class="mb-16px">
          <strong>{{ option.label }}</strong>
          <div
            v-for="(_, index) in samples.items[String(option.value)]"
            :key="index"
            class="sample-editor-row"
          >
            <span>样本 {{ index + 1 }}</span
            ><el-input
              v-model="samples.items[String(option.value)][index]"
              placeholder="填写实测值或选择结果"
            /><el-button
              type="danger"
              plain
              @click="samples.items[String(option.value)].splice(index, 1)"
              >删除此样本</el-button
            >
          </div>
          <el-button class="mt-8px" @click="samples.items[String(option.value)].push('')"
            >添加样本</el-button
          >
        </section>
        <p>所有项目的逐支结果与损耗数量将一起更正。系统保存时按原检验标准检查。</p>
      </div>
      <el-form-item v-else-if="selected.type === 'file'" label="新版本附件"
        ><input type="file" @change="chooseFile" /></el-form-item
      ><el-form-item v-else label="新值"
        ><el-select v-if="selected.type === 'select' || selected.type === 'boolean'" v-model="value"
          ><template #label="{ label }">{{
            selected.type === 'select' ? displayValue(value, selected) : label
          }}</template
          ><el-option
            v-for="option in editorOptions"
            :key="String(option.value)"
            :label="option.label"
            :value="String(option.value)" /></el-select
        ><el-input
          v-else
          v-model="value"
          :type="selected.type === 'number' ? 'number' : 'textarea'"
      /></el-form-item>
      <el-form-item label="更正原因"
        ><el-input v-model="reason" type="textarea" :rows="3" maxlength="512" show-word-limit
      /></el-form-item>
    </el-form>
    <template #footer="{ confirm }"
      ><el-button :disabled="saving" @click="visible = false">关闭</el-button
      ><el-button
        v-if="editable && !selected.blockedReason"
        type="primary"
        :loading="saving"
        :disabled="(selected.type === 'file' ? !file : !hasChanges) || !reason.trim() || !password"
        @click="confirm"
        >签名并保存更正</el-button
      ></template
    >
  </ElectronicSignatureDialog>
  <el-dialog
    v-model="previewVisible"
    title="更正附件版本预览"
    append-to-body
    width="min(1120px, 95vw)"
    destroy-on-close
    ><ProtectedPdfViewer v-if="previewSource" :preview-source="previewSource" :title="previewTitle"
  /></el-dialog>
</template>
<script setup lang="ts">
import SignatureTimeLink from '@/views/signature-governance/components/SignatureTimeLink.vue'
import ElectronicSignatureDialog from '@/components/SignatureCredentialInput/ElectronicSignatureDialog.vue'
import { createSignature } from '@/components/SignatureCredentialInput/signatureTime'
import { computed, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import {
  buildMesActiveOrderDossierFilePreviewSource,
  type OnlineFilePreviewSource
} from '@/api/common/filePreview'
import { hasPermission } from '@/directives/permission/hasPermi'
import {
  getReleasedCorrections,
  saveReleasedCorrection,
  uploadReleasedAttachment,
  getReleasedAttachmentVersions,
  type ReleasedValue,
  type ReleasedSamples,
  type ReleasedProduction,
  type ReleasedAttachmentVersion,
  type ReleasedCorrectionField
} from '@/api/mes/pro/edhr/releasedCorrections'

const signatureFields = createSignature()
const props = defineProps<{ batchId: string; activeOrderId?: number; readOnly?: boolean }>()
const emit = defineEmits<{ saved: [] }>()
const fields = ref<ReleasedCorrectionField[]>([]),
  loading = ref(false),
  saving = ref(false),
  visible = ref(false)
const error = ref(''),
  saveError = ref(''),
  group = ref('全部'),
  value = ref(''),
  reason = ref(''),
  password = ref('')
const selected = ref<ReleasedCorrectionField>()
const file = ref<File>()
const editorOptions = computed(() =>
  selected.value?.type === 'boolean'
    ? [
        { value: true, label: '是' },
        { value: false, label: '否' }
      ]
    : (selected.value?.options ?? [])
)
const production = ref<ReleasedProduction>({ outputQuantity: 0, lossDetails: [], materials: [] })
const samples = ref<ReleasedSamples>({ items: {}, scrapQuantity: 0 })
const versions = ref<ReleasedAttachmentVersion[]>([])
const previewVisible = ref(false),
  previewTitle = ref('')
const previewSource = ref<OnlineFilePreviewSource>()
const previewVersion = (row: ReleasedAttachmentVersion) => {
  previewSource.value = buildMesActiveOrderDossierFilePreviewSource(row.fileId)
  previewTitle.value = row.fileName
  previewVisible.value = true
}
const hasChanges = computed(() =>
  selected.value?.type === 'production_quantities'
    ? JSON.stringify(production.value) !== JSON.stringify(selected.value.currentValue)
    : selected.value?.type === 'pqc_samples'
      ? JSON.stringify(samples.value) !== JSON.stringify(selected.value.currentValue)
      : value.value !== String(selected.value?.currentValue ?? '')
)
const displayValue = (entry: ReleasedValue, field?: ReleasedCorrectionField): string => {
  if (entry === null) return '未记录'
  if (typeof entry === 'boolean') return entry ? '是' : '否'
  if (typeof entry !== 'object') {
    if (field?.type === 'select') {
      const option = field.options.find((option) => String(option.value) === String(entry))
      if (option) return option.label
      if (typeof entry === 'string') {
        try {
          const snapshot: unknown = JSON.parse(entry)
          if (
            Array.isArray(snapshot) &&
            snapshot.length === 4 &&
            typeof snapshot[2] === 'string' &&
            typeof snapshot[3] === 'string'
          ) {
            return snapshot[2] + (snapshot[3] ? '（' + snapshot[3] + '）' : '')
          }
          if (
            snapshot &&
            typeof snapshot === 'object' &&
            'id' in snapshot &&
            'name' in snapshot &&
            'code' in snapshot &&
            typeof snapshot.name === 'string' &&
            typeof snapshot.code === 'string'
          ) {
            const number =
              'number' in snapshot && typeof snapshot.number === 'string'
                ? snapshot.number
                : snapshot.code
            return snapshot.name + (number ? '（' + number + '）' : '')
          }
        } catch {
          return entry
        }
      }
    }
    return String(entry)
  }
  if ('outputQuantity' in entry)
    return (
      '生产：' +
      entry.outputQuantity +
      '；损耗：' +
      entry.lossDetails
        .map((row) => (row.reasonName || String(row.reasonId)) + ':' + row.quantity)
        .join('、') +
      '；物料：' +
      entry.materials
        .map((row) => row.materialId + ' 产量' + row.outputQuantity + ' 损耗' + row.lossQuantity)
        .join('、')
    )
  if ('items' in entry)
    return (
      Object.entries(entry.items)
        .map(([code, values]) => `${code}：[${values.join('、')}]`)
        .join('；') + `；损耗：${entry.scrapQuantity}`
    )
  if (entry.attachmentVersionId) {
    const version = versions.value.find((row) => row.id === entry.attachmentVersionId)
    return version
      ? `${version.fileName}（版本${version.id}）`
      : `附件版本 ${entry.attachmentVersionId}`
  }
  return entry.fileName || '未记录附件'
}
const chooseFile = (event: Event) => {
  file.value = (event.target as HTMLInputElement).files?.[0]
}
const editable = computed(() => !props.readOnly && hasPermission(['mes:pro-edhr-release:approve']))
// 内部编号只用于区分和筛选记录，不展示在分组名称中。
const displayGroup = (name: string) => name.replace(/\s*\/\s*(?:任务|提交)\d+$/, '')
const groups = computed(() => [...new Set(fields.value.map((field) => field.group))])
const shown = computed(() =>
  fields.value.filter((field) => group.value === '全部' || field.group === group.value)
)
const allHistory = computed(() =>
  fields.value
    .flatMap((field) =>
      field.history.map((entry) => ({
        ...entry,
        beforeValue: displayValue(entry.beforeValue, field),
        afterValue: displayValue(entry.afterValue, field),
        label: field.label
      }))
    )
    .sort((a, b) => new Date(b.signedAt).getTime() - new Date(a.signedAt).getTime())
)
const message = (failure: unknown) => (failure instanceof Error ? failure.message : String(failure))
let generation = 0
const load = async () => {
  const requestGeneration = ++generation
  const batchId = props.batchId
  loading.value = true
  error.value = ''
  try {
    const [result, fileVersions] = await Promise.all([
      getReleasedCorrections(batchId),
      getReleasedAttachmentVersions(batchId)
    ])
    if (requestGeneration === generation && batchId === props.batchId) versions.value = fileVersions
    if (requestGeneration === generation && batchId === props.batchId) fields.value = result
  } catch (failure) {
    if (requestGeneration === generation) {
      fields.value = []
      versions.value = []
      visible.value = false
      error.value = message(failure)
    }
  } finally {
    if (requestGeneration === generation) loading.value = false
  }
}
const open = (field: ReleasedCorrectionField) => {
  file.value = undefined
  selected.value = field
  value.value = typeof field.currentValue === 'object' ? '' : String(field.currentValue ?? '')
  if (field.type === 'production_quantities')
    production.value = JSON.parse(JSON.stringify(field.currentValue)) as ReleasedProduction
  if (field.type === 'pqc_samples') {
    const current = field.currentValue as ReleasedSamples
    samples.value = {
      items: Object.fromEntries(
        field.options.map((option) => [
          String(option.value),
          [...current.items[String(option.value)]]
        ])
      ),
      scrapQuantity: current.scrapQuantity
    }
  }
  reason.value = ''
  password.value = ''
  saveError.value = ''
  visible.value = true
}
watch(visible, (shown) => {
  if (!shown) password.value = ''
})
const save = async () => {
  const field = selected.value
  if (!field || saving.value || !editable.value || field.blockedReason) return
  if (
    field.type === 'select' &&
    !field.options.some((option) => String(option.value) === String(value.value))
  ) {
    saveError.value = '请选择有效选项'
    return
  }
  if (
    field.type === 'number' &&
    (!String(value.value).trim() || !Number.isFinite(Number(value.value)))
  ) {
    saveError.value = '请输入有效数字'
    return
  }
  const batchId = props.batchId
  const requestGeneration = generation
  saving.value = true
  saveError.value = ''
  try {
    if (field.type === 'file') {
      if (!file.value || !props.activeOrderId) throw new Error('缺少附件或活跃订单编号')
      const identity = JSON.parse(field.identity)
      const data = new FormData()
      Object.entries({
        batchId,
        activeOrderId: props.activeOrderId,
        categoryKey: identity.category,
        sourceAttachmentId: identity.sourceAttachmentId,
        revision: field.revision,
        reason: reason.value.trim(),
        password: password.value
      }).forEach(([key, entry]) => data.append(key, String(entry)))
      data.append('file', file.value)
      await uploadReleasedAttachment(data, signatureFields.capture())
    } else
      await saveReleasedCorrection({
        batchId,
        fieldKey: field.fieldKey,
        revision: field.revision,
        value:
          field.type === 'production_quantities'
            ? production.value
            : field.type === 'pqc_samples'
              ? samples.value
              : field.type === 'number'
                ? Number(value.value)
                : field.type === 'boolean'
                  ? String(value.value) === 'true'
                  : field.type === 'select'
                    ? field.options.find((option) => String(option.value) === String(value.value))!
                        .value
                    : value.value,
        reason: reason.value.trim(),
        ...signatureFields.capture(), password: password.value
      })
    if (batchId !== props.batchId || requestGeneration !== generation) return
    visible.value = false
    await load()
    emit('saved')
    ElMessage.success('更正和电子签名已保存')
  } catch (failure) {
    if (batchId === props.batchId && requestGeneration === generation)
      saveError.value = message(failure) + '；如记录已被他人更正，请关闭窗口并刷新后重新核对。'
  } finally {
    saving.value = false
    password.value = ''
  }
}
watch(
  () => props.batchId,
  () => {
    fields.value = []
    versions.value = []
    previewVisible.value = false
    visible.value = false
    void load()
  },
  { immediate: true }
)
</script>

<style scoped>
.sample-editor-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 8px;
}
.sample-editor-row > span {
  flex: 0 0 76px;
}
.sample-editor-row :deep(.el-input) {
  flex: 1;
}
:deep(.el-table .cell) {
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}
</style>
