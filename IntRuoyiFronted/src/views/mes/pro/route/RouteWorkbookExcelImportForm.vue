<template>
  <Dialog v-model="dialogVisible" title="导入路线 Excel" width="560">
    <div
      class="mb-16px rounded-6px border border-[#dbe3ef] bg-[#fafcff] px-12px py-10px text-13px leading-22px text-[#4b5563]"
    >
      <div>仅支持由“导出”生成的多 Sheet .xlsx 文件。</div>
      <div>导入流程及关联工序、工艺、工作台、设备、项目和产品资源。</div>
      <div>不迁移用户及人员配置；导入后请重新分配生产组长、表单填写人等人员。</div>
      <div>新建设备及参数的维护人设为当前导入人。</div>
      <div>同编码资源内容不一致时整包导入失败，不覆盖目标租户已有数据。</div>
    </div>

    <el-alert class="mb-16px" type="info" :closable="false" title="请使用最新全量导出文件；同一项目只能导入一条流程，目标租户已有同编码流程时禁止重复导入。" />
    <el-upload
      ref="uploadRef"
      v-model:file-list="fileList"
      action="#"
      :auto-upload="false"
      :disabled="formLoading"
      :limit="1"
      :on-remove="handleFileRemove"
      :on-change="handleFileChange"
      :on-exceed="handleExceed"
      accept=".xlsx,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
      drag
    >
      <Icon icon="ep:upload" />
      <div class="el-upload__text">将 Excel 文件拖到此处，或<em>点击选择</em></div>
      <template #tip>
        <div class="el-upload__tip text-center">
          <span>仅允许导入 .xlsx 格式文件。</span>
        </div>
      </template>
    </el-upload>

    <template #footer>
      <el-button :disabled="formLoading" type="primary" @click="submitForm">确 定</el-button>
      <el-button :disabled="formLoading" @click="dialogVisible = false">取 消</el-button>
    </template>
  </Dialog>
</template>

<script setup lang="ts">
import { toChineseErrorMessage } from '@/utils/errorMessage'

import { showImportResult } from '@/utils/importResult'
import { ProRouteApi } from '@/api/mes/pro/route'
import type { UploadFile, UploadFiles, UploadUserFile } from 'element-plus'

defineOptions({ name: 'RouteWorkbookExcelImportForm' })

const message = useMessage()

const dialogVisible = ref(false)
const formLoading = ref(false)
const uploadRef = ref()
const fileList = ref<UploadUserFile[]>([])
const selectedFile = ref<File | null>(null)

const open = () => {
  dialogVisible.value = true
  resetForm()
}
defineExpose({ open })

const emits = defineEmits(['success'])

const submitForm = async () => {
  if (!selectedFile.value) {
    message.error('请上传 Excel 文件')
    return
  }
  try {
    formLoading.value = true
    const uploadFormData = new FormData()
    uploadFormData.append('file', selectedFile.value)

    const result = await ProRouteApi.importRouteWorkbookExcel(uploadFormData)
    showImportResult({
      title: '工艺路线导入完成',
      summary: `已导入 ${result.routeCount} 条工艺路线。请在目标租户重新配置生产组长、表单填写人等人员后再使用。`,
      stats: [
        { label: '工艺路线', value: result.routeCount },
        { label: '路线工序', value: result.routeProcessCount },
      { label: '绑定产品', value: result.routeProductCount },
      { label: '工序物料清单', value: result.routeProductBomCount },
      ],
      sections: [{ title: '路线明细', columns: ['路线编码'], rows: (result.routeCodes ?? []).map((code: string) => [code]) }]
    })
    dialogVisible.value = false
    emits('success')
  } catch (error) {
    message.error(getErrorMessage(error, '导入失败，请根据错误提示检查并修改 Excel 文件'))
  } finally {
    formLoading.value = false
  }
}

const handleFileChange = (file: UploadFile, files: UploadFiles) => {
  if (file.name && !/\.xlsx$/i.test(file.name)) {
    message.error('仅允许上传 .xlsx 文件')
    selectedFile.value = null
    fileList.value = []
    nextTick(() => uploadRef.value?.clearFiles())
    return
  }
  fileList.value = files.slice(-1) as UploadUserFile[]
  selectedFile.value = (file.raw as File) || null
}

const handleFileRemove = () => {
  selectedFile.value = null
}

const handleExceed = () => {
  message.error('最多只能上传一个文件！')
}

const resetForm = async () => {
  formLoading.value = false
  selectedFile.value = null
  fileList.value = []
  await nextTick()
  uploadRef.value?.clearFiles()
}

const getErrorMessage = (error: unknown, defaultMessage: string) => {
  if (error instanceof Error && error.message) {
    return toChineseErrorMessage(error.message)
  }
  if (typeof error === 'string' && error) {
    return toChineseErrorMessage(error)
  }
  return defaultMessage
}
</script>
