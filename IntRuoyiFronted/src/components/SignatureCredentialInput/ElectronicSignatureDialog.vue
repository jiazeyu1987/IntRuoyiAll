<template>
  <el-dialog
    :model-value="modelValue"
    title="电子签名"
    width="min(500px, 94vw)"
    destroy-on-close
    :close-on-click-modal="false"
    v-bind="$attrs"
    :append-to="dialogTarget"
    :append-to-body="true"
    :before-close="beforeClose"
    class="electronic-signature-dialog"
    @update:model-value="changeVisibility"
  >
    <template v-if="$slots.header" #header><slot name="header"></slot></template>
    <slot></slot>
    <section v-if="modelValue && signing" class="signature-panel" aria-label="电子签名">
      <h3>{{ credentialLabel }}</h3>
      <SignatureCredentialInput
        :key="contextKey"
        ref="input"
        :signature="signature"
        :model-value="credential"
        :disabled="pending || inputDisabled"
        v-bind="inputAttrs"
        @update:model-value="updateCredential"
        @pin-complete="autoConfirmPin && confirm()"
        @keyup.enter.stop="confirm"
      />
      <span v-if="error || fieldError" role="alert" class="signature-problem">{{ error || fieldError }}</span>
    </section>
    <template #footer>
      <slot name="footer" :confirm="confirm" :cancel="cancel" :pending="pending">
        <el-button :disabled="pending" @click="cancel">取消</el-button>
        <el-button type="primary" :disabled="blocked || inputDisabled" :loading="pending" @click="confirm">
          {{ confirmLabel }}
        </el-button>
      </slot>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, shallowRef, watch } from 'vue'
import SignatureCredentialInput from './SignatureCredentialInput.vue'
import type { SignatureSession } from './signatureTime'

defineOptions({ inheritAttrs: false })
const props = withDefaults(defineProps<{
  modelValue: boolean
  credential?: string
  signature: SignatureSession
  confirmAction: () => unknown
  confirmLabel?: string
  credentialLabel?: string
  contextKey?: string | number
  inputAttrs?: Record<string, unknown>
  fieldError?: string
  loading?: boolean
  blocked?: boolean
  inputDisabled?: boolean
  signing?: boolean
  autoConfirmPin?: boolean
  beforeClose?: (done: (cancel?: boolean) => void) => unknown
}>(), {
  credential: '',
  signing: true,
  confirmLabel: '确认签名',
  credentialLabel: '电子签名'
})
const emit = defineEmits<{
  'update:modelValue': [visible: boolean]
  'update:credential': [credential: string]
}>()
const input = ref<InstanceType<typeof SignatureCredentialInput>>()
// Keep the same Teleport while switching targets so entered time and credentials survive fullscreen changes.
const dialogTarget = shallowRef<HTMLElement | string>('body')
const syncDialogTarget = () => {
  dialogTarget.value = (document.fullscreenElement as HTMLElement | null) || 'body'
}
onMounted(() => {
  syncDialogTarget()
  document.addEventListener('fullscreenchange', syncDialogTarget)
})
onBeforeUnmount(() => document.removeEventListener('fullscreenchange', syncDialogTarget))
const submitting = ref(false)
const pending = computed(() => props.loading || submitting.value)
const error = ref('')
let generation = 0

const updateCredential = (value: string) => {
  error.value = ''
  emit('update:credential', value)
}
watch(() => [props.modelValue, props.signing, props.contextKey] as const, () => {
  generation++
  submitting.value = false
  updateCredential('')
})
const changeVisibility = (value: boolean) => {
  if (!pending.value) emit('update:modelValue', value)
}
const beforeClose = (done: (cancel?: boolean) => void) => {
  if (pending.value) return
  if (props.beforeClose) props.beforeClose(done)
  else done()
}
const cancel = () => beforeClose(() => changeVisibility(false))
const confirm = async () => {
  if (!props.modelValue || pending.value || props.blocked || props.inputDisabled) return
  const current = generation
  error.value = ''
  submitting.value = true
  try {
    await nextTick()
    if (current !== generation || !props.modelValue) return
    if (props.signing) {
      if (!input.value) throw new Error('电子签名尚未就绪')
      input.value.validate()
    }
    await props.confirmAction()
  } catch (cause) {
    if (current === generation) error.value = cause instanceof Error ? cause.message : String(cause)
  } finally {
    if (current === generation) submitting.value = false
  }
}
</script>

<style scoped>
.signature-panel {
  display: grid;
  gap: 10px;
  margin-top: 16px;
  padding-top: 16px;
  border-top: 1px solid var(--el-border-color-lighter);
  text-align: left;
}
.signature-panel:first-child { margin-top: 0; padding-top: 0; border: none; }
.signature-panel h3 { margin: 0; color: var(--el-text-color-primary); font-size: 15px; font-weight: 600; }
.signature-problem { font-size: 13px; line-height: 1.5; color: var(--el-color-danger); }
</style>
