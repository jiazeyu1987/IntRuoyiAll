<template>
  <el-button
    v-hasPermi="[permission]"
    link
    type="danger"
    :loading="pending"
    @click.stop="confirmDelete"
  >
    删除
  </el-button>
</template>

<script setup lang="ts">
const props = defineProps<{
  permission: string
  label: string
  description?: string
  remove: () => Promise<boolean>
}>()
const emit = defineEmits<{ success: [] }>()
const message = useMessage()
const pending = ref(false)

const confirmDelete = async () => {
  if (pending.value) return
  // 表格刷新时可能复用行组件。让确认文案和删除动作始终指向点击时的同一条记录。
  const { label, description, remove } = props
  const question = `确定删除${label}？`
  pending.value = true
  try {
    try {
      await message.delConfirm(description ? question + '\n' + description : question, '确认删除')
    } catch (action) {
      if (action === 'cancel' || action === 'close') return
      throw action
    }
    if ((await remove()) !== true) {
      message.error('删除未成功，请刷新列表后重试')
      return
    }
    message.success('删除成功')
    emit('success')
  } finally {
    pending.value = false
  }
}
</script>
