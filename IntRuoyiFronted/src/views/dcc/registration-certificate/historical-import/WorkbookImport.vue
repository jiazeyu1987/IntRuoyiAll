<template>
  <el-button v-if="canImport" v-hasPermi="['dcc:registration-certificate:historical-import:workbook']" @click="open">批量导入 Excel</el-button>
  <CompanyDocuments v-if="canImport" />
  <el-dialog v-model="visible" title="批量导入注册证" width="540px" append-to-body destroy-on-close
    :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy">
    <p>选择注册证信息表（.xlsx）。国内注册证、CE 证书和 FDA 证书导入注册证列表；公司证件保存到“公司证件原文”。“/”、换行和原始日期文字均保留。</p>
    <p>重复导入同一文件不会重复新增，并会补齐尚未发生业务变更的历史记录原文。</p>
    <p>项目代码可留空；填写时须与已启用的系统项目代码一致，无需预先绑定产品。CE、FDA 可在原表最后追加“项目代码”列。</p>
    <input v-if="!result" type="file" accept=".xlsx" :disabled="busy" @change="selectFile" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" class="mt-12px" />
    <template v-if="result">
      <p v-for="(count, sheet) in result.sheetCounts" :key="sheet">{{ sheet }}：{{ count }} 条</p>
      <strong>新增 {{ result.inserted }} 条，已导入 {{ result.existing }} 条。</strong>
      <p>原文补齐 {{ result.restored }} 条；公司证件新增 {{ result.companyInserted }} 条，已导入 {{ result.companyExisting }} 条。</p>
    </template>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">{{ result ? '关闭' : '取消' }}</el-button>
      <el-button v-if="!result" type="primary" :disabled="!file" :loading="busy" @click="submit">确认导入</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { importRegistrationWorkbook, type WorkbookImportResult } from '@/api/dcc/registrationCertificate/historicalImport'
import { checkPermi } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import CompanyDocuments from './CompanyDocuments.vue'

const emit = defineEmits<{ imported: [] }>()
const userStore = useUserStore()
const canImport = computed(() => userStore.getRoles.includes('dcc_registration_certificate_approver') &&
  checkPermi(['dcc:registration-certificate:historical-import:workbook']))
const visible = ref(false)
const busy = ref(false)
const file = ref<File>()
const result = ref<WorkbookImportResult>()
const error = ref('')

function open() {
  if (!canImport.value) return
  file.value = undefined
  result.value = undefined
  error.value = ''
  visible.value = true
}

function selectFile(event: Event) {
  file.value = (event.target as HTMLInputElement).files?.[0]
  error.value = ''
}

async function submit() {
  if (!canImport.value || !file.value || busy.value) return
  busy.value = true
  error.value = ''
  try {
    result.value = await importRegistrationWorkbook(file.value)
    emit('imported')
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    busy.value = false
  }
}
</script>
