<template>
  <el-dialog
    v-model="confirming"
    title="未保存提醒"
    width="min(460px, 94vw)"
    append-to-body
    align-center
    :show-close="false"
    :close-on-click-modal="false"
    :close-on-press-escape="!busy"
    @close="finish(false)"
  >
    当前填写的内容尚未保存，是否暂存后退出？
    <template #footer>
      <el-button :disabled="busy" @click="finish(false)">继续编辑</el-button>
      <el-button :disabled="busy" @click="finish(true)">放弃修改</el-button>
      <el-button type="primary" :disabled="saveDisabled" :loading="busy" @click="saveAndLeave">
        暂存并退出
      </el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { sessionExit } from '@/utils/sessionExit'
import { onBeforeUnmount, ref } from 'vue'
import { onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'

const props = defineProps<{
  dirty: boolean
  busy: boolean
  saveDisabled: boolean
  save: () => Promise<boolean>
}>()
const emit = defineEmits<{ leave: [] }>()
const confirming = ref(false)
let resolveLeave: ((allow: boolean) => void) | undefined

const finish = (allow: boolean) => {
  const resolve = resolveLeave
  resolveLeave = undefined
  confirming.value = false
  resolve?.(allow)
}

const saveAndLeave = async () => {
  if (props.busy || props.saveDisabled) return
  finish(await props.save())
}

// 弹窗关闭和路由跳转共用一次决策。确认中不能让第二次返回绕开第一次。
const requestLeave = async () => {
  if (props.busy || resolveLeave) return false
  if (props.dirty) {
    const allow = await new Promise<boolean>(resolve => {
      resolveLeave = resolve
      confirming.value = true
    })
    if (!allow) return false
  }
  emit('leave')
  return true
}
defineExpose({ requestLeave })
onBeforeRouteLeave(to => to.path === '/login' && sessionExit.pending ? true : requestLeave())
onBeforeRouteUpdate(requestLeave)

// 刷新、关闭标签页等整页卸载只能由浏览器提供原生提醒。
const beforeUnload = (event: BeforeUnloadEvent) => {
  if (!props.dirty && !props.busy) return
  event.preventDefault()
  event.returnValue = ''
}
window.addEventListener('beforeunload', beforeUnload)
onBeforeUnmount(() => {
  finish(false)
  window.removeEventListener('beforeunload', beforeUnload)
})
</script>
