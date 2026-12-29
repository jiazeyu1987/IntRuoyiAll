<template>
  <div ref="credentialRoot" class="signature-credential-input" v-bind="$attrs">
    <span v-if="error" role="alert" class="signature-credential-error">{{ error }}</span>
    <template v-else-if="resolvedType">
      <div v-if="!credentialOnly" class="signature-business-time">
        <button
          v-if="defaultCompletionTimeNow"
          type="button"
          class="signature-time-toggle"
          :aria-expanded="timeExpanded"
          :disabled="disabled"
          @click="timeExpanded = !timeExpanded"
        >
          <span aria-hidden="true">{{ timeExpanded ? '▾' : '▸' }}</span>
          修改签名时间{{ selected.signatureBusinessOccurredAt ? '（已修改）' : '' }}
        </button>
        <div v-show="!defaultCompletionTimeNow || timeExpanded" class="signature-time-control">
          <span>{{ timeLabel }}</span>
          <input
            :key="generation"
            :aria-label="timeLabel"
            type="datetime-local"
            min="1000-01-01T00:00"
            step="1"
            :max="latest"
            :disabled="disabled"
            @focus="latest = beijingNow()"
            @input="selectTime"
            @keydown.enter.stop
            @keyup.enter.stop
          />
        </div>
        <span v-if="timeError" class="signature-credential-error" role="alert">{{ timeError }}</span>
        <span v-else-if="defaultCompletionTimeNow" v-show="timeExpanded">留空时使用提交时的北京时间。系统会另行记录实际签署时间。</span>
        <span v-else>补签时请先选完成时间，再输入 PIN 码或密码。系统会另行记录签署时间。</span>
      </div>
      <div class="signature-credential-method" :data-signature-method="resolvedType">{{ resolvedType === 'PIN' ? '签名PIN码（6位）' : (employeeScope ? '签名密码' : passwordLabel || '登录密码') }}</div>
      <span v-if="resolvedType === 'PIN' && modelValue && !/^[0-9]{6}$/.test(modelValue)" class="signature-credential-error" role="alert">请输入完整的六位数字 PIN 码</span>
      <div v-if="resolvedType === 'PIN'" class="signature-pin-row" :class="{ 'signature-pin-visible': allowPinVisibility && pinVisible }">
        <PinCodeInput complete-only :model-value="modelValue" :disabled="disabled || !!timeError" @update:model-value="update" />
        <el-button v-if="allowPinVisibility" text :disabled="disabled" :aria-pressed="pinVisible" :aria-label="pinVisible ? '隐藏 PIN 码' : '显示 PIN 码'" @click="pinVisible = !pinVisible">{{ pinVisible ? '隐藏' : '显示' }}</el-button>
      </div>
      <div v-else-if="assignmentPresentation" class="signature-password-row">
        <el-input
          :model-value="modelValue" :type="passwordVisible ? 'text' : 'password'" autocomplete="off"
          autocorrect="off" autocapitalize="off" :spellcheck="false" data-lpignore="true" data-1p-ignore data-bwignore="true"
          aria-label="签名凭据" placeholder="请输入本人当前登录密码" :disabled="disabled || !!timeError" @update:model-value="update" />
        <el-button text :disabled="disabled" :aria-pressed="passwordVisible" :aria-label="passwordVisible ? '隐藏登录密码' : '显示登录密码'" @click="passwordVisible = !passwordVisible">{{ passwordVisible ? '隐藏' : '显示' }}</el-button>
      </div>
      <el-input
        v-else :model-value="modelValue" :type="disableAutofill ? 'text' : 'password'" :show-password="!disableAutofill"
        :class="{ 'signature-manual-credential': disableAutofill }"
        :autocomplete="disableAutofill ? 'off' : 'current-password'"
        autocorrect="off" autocapitalize="off" :spellcheck="false"
        aria-label="签名凭据"
        :data-lpignore="disableAutofill ? 'true' : undefined" :data-1p-ignore="disableAutofill ? '' : undefined"
        :data-bwignore="disableAutofill ? 'true' : undefined"
        :placeholder="employeeScope ? '请输入本人签名密码' : `请输入本人${passwordLabel || '当前登录密码'}`" :disabled="disabled || !!timeError" @update:model-value="update" />
    </template>
    <span v-else>正在读取签名方式…</span>
  </div>
</template>
<script setup lang="ts">
import { ref, watch, watchPostEffect, onMounted, onBeforeUnmount } from 'vue'
import { beijingNow, signatureTimeFields, type SignatureFields, type SignatureSession } from './signatureTime'
import PinCodeInput from './PinCodeInput.vue'
import { getSignatureSettings, type SignatureCredentialType } from '@/api/system/user/profile'
import { getEmployeeSignatureQualification, getFrontlineSignatureSettings, type EmployeeSignatureScope, type FrontlineSignatureScope } from '@/api/mes/pro/employeeSignatureCredential'
defineOptions({ inheritAttrs: false })
const props = defineProps<{ modelValue: string; disabled?: boolean; credentialType?: SignatureCredentialType; employeeScope?: EmployeeSignatureScope; frontlineScope?: FrontlineSignatureScope; passwordLabel?: string; disableAutofill?: boolean; allowPinVisibility?: boolean; assignmentPresentation?: boolean; autofocus?: boolean; credentialOnly?: boolean; defaultCompletionTimeNow?: boolean; signature?: SignatureSession }>()
const emit = defineEmits<{ 'update:modelValue': [value: string]; 'pin-complete': [] }>()
const timeLabel = '实际完成时间（北京时间，选填）'
const timeExpanded = ref(false)
const latest = ref(beijingNow())
const timeError = ref('')
const selected = ref<SignatureFields>({})
if (!props.credentialOnly && !props.signature) throw new Error('签名输入框未绑定本次电子签名')
const unbind = props.signature?.bind(() => {
  if (error.value || !resolvedType.value) throw new Error(error.value || '签名方式尚未就绪')
  if (timeError.value) throw new Error(timeError.value)
  if (props.defaultCompletionTimeNow && !selected.value.signatureBusinessOccurredAt) {
    return { signatureBusinessOccurredAt: beijingNow() }
  }
  return selected.value
})
const selectTime = (event: Event) => {
  const input = event.target as HTMLInputElement
  input.max = latest.value = beijingNow()
  timeError.value = ''
  try {
    selected.value = signatureTimeFields(input, latest.value)
  } catch (error) {
    timeError.value = error instanceof Error ? error.message : String(error)
    selected.value = {}
    emit('update:modelValue', '')
    return
  }
}
const resolvedType = ref<SignatureCredentialType>()
const error = ref('')
const pinVisible = ref(false)
const passwordVisible = ref(false)
const credentialRoot = ref<HTMLElement>()
watchPostEffect(() => {
  if (props.autofocus && resolvedType.value && !props.disabled) {
    credentialRoot.value?.querySelector<HTMLInputElement>('input:not([type="datetime-local"])')?.focus()
  }
})
let generation = 0
const update = (value: string) => {
  if (timeError.value && value) return
  emit('update:modelValue', value)
  if (resolvedType.value === 'PIN' && !props.disabled && /^[0-9]{6}$/.test(value)) {
    emit('pin-complete')
  }
}
const validate = () => {
  if (error.value || !resolvedType.value) throw new Error(error.value || '签名方式尚未就绪')
  if (timeError.value) throw new Error(timeError.value)
  if (resolvedType.value === 'PIN' && !/^[0-9]{6}$/.test(props.modelValue)) {
    throw new Error('请输入完整的六位数字 PIN 码')
  }
  if (!props.modelValue?.trim()) throw new Error('请输入签名密码')
}
defineExpose({ validate })
const load = async () => {
  const current = ++generation
  timeError.value = ''
  timeExpanded.value = false
  selected.value = {}
  resolvedType.value = undefined; error.value = ''; pinVisible.value = false; passwordVisible.value = false; update('')
  try {
    const type = props.credentialType || (props.frontlineScope
      ? (await getFrontlineSignatureSettings(props.frontlineScope)).credentialType
      : props.employeeScope
      ? (await getEmployeeSignatureQualification(props.employeeScope)).credentialType
      : (await getSignatureSettings()).credentialType)
    if (current !== generation) return
    if (type !== 'PIN' && type !== 'PASSWORD') throw new Error('签名方式缺失或无效，请核对个人签名设置')
    resolvedType.value = type
  } catch (cause) {
    if (current === generation) error.value = cause instanceof Error ? cause.message : String(cause)
  }
}
watch(() => [props.credentialType, props.employeeScope, props.frontlineScope], load, { immediate: true, deep: true })
onMounted(() => window.addEventListener('signature-settings-changed', load))
onBeforeUnmount(() => { unbind?.(); generation++; window.removeEventListener('signature-settings-changed', load) })
</script>
<style scoped>
.signature-business-time { display: grid; gap: 4px; margin-bottom: 12px; color: var(--el-text-color-secondary); font-size: 13px; line-height: 1.5; text-align: left; }
.signature-time-toggle { justify-self: start; padding: 4px 0; border: 0; background: none; color: var(--el-color-primary); font: inherit; cursor: pointer; }
.signature-time-control { display: grid; gap: 5px; min-width: 0; color: var(--el-text-color-regular); }
.signature-business-time input { box-sizing: border-box; width: 100%; min-width: 0; min-height: 36px; padding: 5px 10px; border: 1px solid var(--el-border-color); border-radius: 4px; background: var(--el-fill-color-blank); color: var(--el-text-color-primary); font-size: 15px; }
.signature-business-time input:focus { outline: 1px solid var(--el-color-primary); }
.signature-password-row { display: flex; align-items: center; gap: 10px; width: 420px; max-width: 100%; }
.signature-password-row .el-input { width: 360px; max-width: calc(100% - 60px); }
.signature-pin-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.signature-pin-visible :deep(.pin-code-input input) { -webkit-text-security: none; }
.signature-credential-input { width: 100%; }
.signature-credential-method { margin-bottom: 6px; font-size: 13px; color: var(--el-text-color-secondary); }
.signature-credential-error { color: var(--el-color-danger); }
/* 与 PIN 输入一致：手动签名使用遮蔽文本框，避免 Chrome 识别为已保存的登录密码。 */
.signature-manual-credential :deep(input) { -webkit-text-security: disc; }
</style>
