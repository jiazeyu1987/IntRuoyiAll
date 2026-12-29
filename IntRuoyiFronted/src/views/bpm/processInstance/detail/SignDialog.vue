<template>
  <el-dialog :model-value="signDialogVisible" :before-close="close" title="手写签名" width="935" destroy-on-close>
    <div class="position-relative" v-loading="uploading">
      <Vue3Signature class="b b-solid b-gray" ref="signature" w="900px" h="400px" />
      <el-button
        class="pos-absolute bottom-20px right-10px"
        type="primary"
        text
        size="small"
        @click="signature.clear()"
      >
        <Icon icon="ep:delete" class="mr-5px" />
        清除
      </el-button>
    </div>
    <template #footer>
      <div class="dialog-footer">
        <el-button @click="close">取消</el-button>
        <el-button type="primary" :loading="uploading" @click="submit"> 提交 </el-button>
      </div>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import Vue3Signature from 'vue3-signature'
import * as FileApi from '@/api/infra/file'
import download from '@/utils/download'

const message = useMessage() // 消息弹窗
const signDialogVisible = ref(false)
const signature = ref()

const uploading = ref(false)
let generation = 0
const open = () => {
  signDialogVisible.value = true
}
const close = () => {
  generation++
  uploading.value = false
  signature.value?.clear()
  signDialogVisible.value = false
}
onBeforeUnmount(close)
defineExpose({ open, close })

const emits = defineEmits(['success'])
const submit = async () => {
  if (!signDialogVisible.value || uploading.value) return
  if (signature.value.isEmpty()) {
    message.warning('请先手写签名')
    return
  }
  const current = generation
  uploading.value = true
  try {
    const res = await FileApi.updateFile({
      file: download.base64ToFile(signature.value.save('image/png'), '签名')
    })
    if (current !== generation) return
    if (!res.data) throw new Error('手写签名上传后未取得文件地址')
    emits('success', res.data)
    close()
  } finally {
    if (current === generation) uploading.value = false
  }
}
</script>

<style scoped></style>
