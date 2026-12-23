<template>
  <section>
    <el-alert
      title="未替换的原件继续保留。移除本次选择的文件不会删除历史材料。"
      type="info"
      :closable="false"
    />
    <el-table :data="files" empty-text="当前版本没有材料">
      <el-table-column label="材料类型">
        <template #default="{ row }">{{ certificateMaterialLabel(facts, row.fileKind) }}</template>
      </el-table-column>
      <el-table-column prop="originalName" label="原文件" />
      <el-table-column label="查看"
        ><template #default="{ row }"
          ><el-button link type="primary" @click="preview(row.id)">在线查看</el-button></template
        ></el-table-column
      >
    </el-table>
    <UploadMaterialSlot
      v-if="canRenew"
      title="延续新证原件"
      single
      :model-value="modelValue.renewalFile || []"
      @update:model-value="update('renewalFile', $event)"
    />
    <UploadMaterialSlot
      v-for="slot in slots"
      :key="slot.key"
      :title="slot.label"
      :model-value="modelValue[slot.key] || []"
      @update:model-value="update(slot.key, $event)"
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
import { certificateMaterialLabel, type CertificateFacts } from '../shared/facts'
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
