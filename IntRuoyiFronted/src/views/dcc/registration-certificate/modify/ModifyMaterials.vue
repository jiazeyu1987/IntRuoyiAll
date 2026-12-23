<template>
  <section class="certificate-section">
    <div class="certificate-section-heading">
      <div><span class="certificate-section-mark"></span><h2>当前已批准材料</h2></div>
    </div>
    <el-alert
      :title="materialHint"
      type="info"
      :closable="false"
    />
    <el-table :data="files" empty-text="当前版本没有材料">
      <el-table-column label="材料类型">
        <template #default="{ row }">{{ certificateMaterialLabel(original, row.fileKind) }}</template>
      </el-table-column>
      <el-table-column prop="originalName" label="原文件" />
      <el-table-column label="查看"
        ><template #default="{ row }"
          ><el-button link type="primary" @click="preview(row.id)">在线查看</el-button></template
        ></el-table-column
      >
    </el-table>
  </section>
  <section class="certificate-section">
    <div class="certificate-section-heading">
      <div><span class="certificate-section-mark"></span><h2>上传材料</h2></div>
      <span v-if="canRenew" class="certificate-section-subtitle">变更和延续请分别提交</span>
    </div>
    <div class="upload-material-grid" :class="{ 'is-fda': facts.certificateType === 'FDA', 'is-domestic': facts.certificateType === 'DOMESTIC' }">
      <UploadMaterialSlot
        v-if="primary" :required="newKNumber || (versionChange && facts.certificateType === 'FDA' && !is510k(facts))" prototype :title="primary.label" hint="选择文件"
        :model-value="modelValue.file || []" @update:model-value="update('file', $event)"
      />
      <UploadMaterialSlot
        v-if="canRenew && !primary" title="延续新证原件" single prototype hint="选择新证原件"
        :model-value="modelValue.renewalFile || []" @update:model-value="update('renewalFile', $event)"
      />
      <div v-if="attachments.length" class="upload-category">
        <div class="upload-category__heading">
          {{ facts.certificateType === 'FDA' ? '产品描述文件' : modelValue.renewalFile?.length ? '延续附件' : '变更附件' }}
          <span class="upload-category__hint">支持多选或拖拽</span>
        </div>
        <div class="upload-category__rows">
          <UploadMaterialSlot
            v-for="slot in attachments" :key="slot.key" :title="slot.label" grouped prototype hint="选择文件"
            :required="isRequired(slot.key)"
            :model-value="modelValue[slot.key] || []" @update:model-value="update(slot.key, $event)"
          />
        </div>
      </div>
    </div>
    <UploadMaterialSlot
      v-if="canRenew && primary" title="延续新证原件" single class="mt-12px"
      :model-value="modelValue.renewalFile || []" @update:model-value="update('renewalFile', $event)"
    />
    <div v-for="slot in changed" :key="slot.key" class="my-8px">
      <template v-if="slot.key === 'file' && facts.certificateType === 'DOMESTIC'">
        新增变更批件（保留原证和已有批件） · {{ modelValue[slot.key].map((file) => file.name).join('、') }}
      </template>
      <template v-else>
        {{ slot.label }} · 修改前
        {{
          files
            .filter((f) => slot.key === 'renewalFile'
              ? f.fileKind === 'REGISTRATION_CERTIFICATE'
              : fileKeys[f.fileKind] === slot.key)
            .map((f) => f.originalName)
            .join('、') || '无'
        }}
        → 修改后 {{ modelValue[slot.key].map((file) => file.name).join('、') }}
      </template>
    </div>
    <el-dialog v-model="previewOpen" title="原材料" width="90%" append-to-body destroy-on-close
      ><ProtectedPdfViewer v-if="previewSource" :preview-source="previewSource"
    /></el-dialog>
  </section>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { certificateMaterialLabel, is510k, type CertificateFacts } from '../shared/facts'
import UploadMaterialSlot from '../shared/UploadMaterialSlot.vue'
import ProtectedPdfViewer from '@/views/dcc/controlled-file/view/index.vue'
import {
  buildDccRegistrationCertificatePreviewSource,
  type OnlineFilePreviewSource
} from '@/api/common/filePreview'
import { materialSlots, type MaterialChanges, type MaterialUpload } from './modifyMaterials'
const props = defineProps<{
  canRenew: boolean
  canChange: boolean
  original: CertificateFacts
  versionChange: boolean
  newKNumber: boolean
  facts: CertificateFacts
  files: Array<{ id: number | string; fileKind: string; originalName: string }>
  modelValue: MaterialChanges
}>()
const emit = defineEmits<{ 'update:modelValue': [MaterialChanges] }>()
const fileKeys: Record<string, string> = {
  REGISTRATION_CERTIFICATE: 'file',
  CHANGE_APPROVAL: 'file',
  FDA_SE_LETTER: 'file',
  FDA_PRODUCT_DESCRIPTION_SUMMARY: 'fdaSummaryFiles',
  FDA_INDICATIONS_FOR_USE: 'fdaIndicationsFiles',
  FDA_PRODUCT_DESCRIPTION_LABELING: 'fdaLabelingFiles',
  FDA_PRODUCT_DESCRIPTION_OTHER: 'fdaOtherFiles',
  CE_DOC: 'ceDocFiles',
  CE_IFU: 'ceIfuFiles',
  CE_OTHER_FILE: 'ceOtherFiles',
  DOMESTIC_MODEL_SPECIFICATION: 'domesticModelFiles',
  DOMESTIC_TECHNICAL_REQUIREMENTS: 'domesticTechnicalFiles',
  DOMESTIC_OTHER_FILE: 'domesticOtherFiles',
  CHANGE_MODEL_SPECIFICATION: 'modelSpecificationFiles',
  CHANGE_TECHNICAL_REQUIREMENTS: 'technicalRequirementFiles',
  CHANGE_OTHER_FILE: 'otherChangeFiles'
}
const slots = computed(() => {
  if (!props.modelValue.renewalFile?.length)
    return props.canChange ? materialSlots(props.facts) : []
  if (props.facts.certificateType === 'CE')
    return materialSlots(props.facts).filter((slot) => slot.key !== 'file')
  return [
    { key: 'domesticModelFiles', label: '型号规格' },
    { key: 'domesticTechnicalFiles', label: '技术要求' },
    { key: 'domesticOtherFiles', label: '其他' }
  ]
})
const primary = computed(() => slots.value.find(slot => slot.key === 'file'))
const attachments = computed(() => slots.value.filter(slot => slot.key !== 'file'))
const materialHint = computed(() => {
  if (props.newKNumber) return '更换 K 号须重新上传 SE Letter、510(k) Summary 和 Indications for Use。原件保留在历史记录中。'
  if (props.versionChange && props.facts.certificateType === 'FDA' && !is510k(props.facts)) {
    return props.facts.submissionType === 'PMA'
      ? 'PMA 本次须上传批准信函、Summary 和 Labeling。'
      : '本次须上传批准信函，并补齐当前版本缺少的 Summary 和 Labeling。'
  }
  return '未替换的原件继续保留。移除本次选择的文件不会删除历史材料。'
})
const isRequired = (key: string) => {
  if (props.newKNumber) return ['fdaSummaryFiles', 'fdaIndicationsFiles'].includes(key)
  if (!props.versionChange || props.facts.certificateType !== 'FDA' || is510k(props.facts)) return false
  if (!['fdaSummaryFiles', 'fdaLabelingFiles'].includes(key)) return false
  return props.facts.submissionType === 'PMA' || !props.files.some(file => fileKeys[file.fileKind] === key)
}
const changed = computed(() =>
  [...slots.value, { key: 'renewalFile', label: '延续新证原件' }].filter(
    (s) => props.modelValue[s.key]?.length
  )
)
const update = (key: string, files: MaterialUpload[]) => {
  // 保留另一条办理链路的已选文件，提交构造器会明确拒绝混合材料，避免静默丢失。
  emit('update:modelValue', { ...props.modelValue, [key]: files })
}
const previewOpen = ref(false),
  previewSource = ref<OnlineFilePreviewSource>()
const preview = (id: number | string) => {
  previewSource.value = buildDccRegistrationCertificatePreviewSource(id)
  previewOpen.value = true
}
</script>
