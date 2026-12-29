<template>
  <div data-employee-signature-settings>
  <el-button :disabled="!scope || disabled || loading || saving" @click="open">签名设置</el-button>
  <el-dialog
    v-model="visible" title="员工电子签名设置" width="min(520px, 94vw)" :append-to-body="appendToBody"
    :close-on-click-modal="false" :close-on-press-escape="!saving" :before-close="beforeClose">
    <p>{{ employeeName }}，请确认正在修改本人的签名设置。</p>
    <p>当前方式：{{ currentType === 'PIN' ? '六位 PIN 码' : currentType === 'PASSWORD' ? '签名密码' : '读取中' }}。修改设置须验证当前签名凭据。</p>
    <p v-if="qualification?.locked" role="alert">当前签名密码已锁定，请稍后重新打开设置。</p>
    <p v-else-if="qualification?.changeRequired || qualification?.expired" role="status">当前签名密码已过期或需要更换。请输入当前凭据，再设置新密码或切换为 PIN 码。</p>
    <el-form v-loading="loading" label-width="130px" @submit.prevent>
      <el-form-item label="签名方式"><el-radio-group v-model="credentialType" :disabled="loading || saving || !currentType"><el-radio value="PIN">六位 PIN 码</el-radio><el-radio value="PASSWORD">签名密码</el-radio></el-radio-group></el-form-item>
      <el-form-item label="当前签名凭据"><SignatureCredentialInput credential-only v-if="currentType" v-model="currentPassword" :credential-type="currentType" password-label="签名密码" :disabled="loading || saving" /></el-form-item>
      <el-form-item v-if="credentialType === 'PIN'" label="新 PIN 码"><PinCodeInput v-model="newPin" :disabled="loading || saving" /></el-form-item>
      <el-form-item v-if="credentialType === 'PIN'" label="确认新 PIN 码"><PinCodeInput v-model="confirmPin" :disabled="loading || saving" /></el-form-item>
      <el-form-item v-if="credentialType === 'PASSWORD'" label="新签名密码"><el-input v-model="newPassword" type="password" show-password autocomplete="new-password" placeholder="留空保留当前有效签名密码" :disabled="loading || saving" /></el-form-item>
      <el-form-item v-if="credentialType === 'PASSWORD'" label="确认新密码"><el-input v-model="confirmation" type="password" show-password autocomplete="new-password" :disabled="loading || saving" /></el-form-item>
    </el-form>
    <p>新密码沿用现有密码规则：至少八位，包含大小写字母、数字和特殊字符。</p>
    <p v-if="error" role="alert">{{ error }}</p>
    <template #footer>
      <el-button :disabled="saving" @click="visible = false">取消</el-button>
      <el-button type="primary" :disabled="loading || !currentType || disabled || qualification?.locked" :loading="saving" @click="save">保存签名设置</el-button>
    </template>
  </el-dialog>
  </div>
</template>
<script setup lang="ts">
import { ref, watch, onBeforeUnmount, onDeactivated } from 'vue'
import SignatureCredentialInput from '@/components/SignatureCredentialInput/SignatureCredentialInput.vue'
import PinCodeInput from '@/components/SignatureCredentialInput/PinCodeInput.vue'
import { useApprovalCenterInvalidationStore } from '@/store/modules/approvalCenterInvalidation'
import { changeEmployeeSignaturePassword, getEmployeeSignatureQualification, type EmployeeSignatureScope, type EmployeeSignatureQualification } from '@/api/mes/pro/employeeSignatureCredential'
const props = withDefaults(defineProps<{ scope?: EmployeeSignatureScope; employeeName: string; disabled: boolean; appendToBody?: boolean }>(), { appendToBody: true })
const message = useMessage()
const approvalInvalidation = useApprovalCenterInvalidationStore()
const visible = ref(false)
const loading = ref(false)
const saving = ref(false)
const currentType = ref<'PIN' | 'PASSWORD'>()
const credentialType = ref<'PIN' | 'PASSWORD'>()
const currentPassword = ref('')
const newPassword = ref('')
const confirmation = ref('')
const newPin = ref('')
const confirmPin = ref('')
const error = ref('')
const qualification = ref<EmployeeSignatureQualification>()
let generation = 0
let sessionKey = ''
const clear = () => {
  currentPassword.value = ''; newPassword.value = ''; confirmation.value = ''; newPin.value = ''; confirmPin.value = ''; error.value = ''
  currentType.value = undefined; credentialType.value = undefined
  qualification.value = undefined
}
const invalidate = () => {
  generation++
  loading.value = false; saving.value = false
  clear()
}
const beforeClose = (done: () => void) => { if (!saving.value) done() }
watch(visible, value => { if (!value) invalidate() }, { flush: 'sync' })
watch(() => [JSON.stringify(props.scope), props.disabled, approvalInvalidation.contextKey], () => {
  visible.value = false
  invalidate()
}, { flush: 'sync' })
watch(credentialType, () => {
  newPassword.value = ''; confirmation.value = ''; newPin.value = ''; confirmPin.value = ''; error.value = ''
}, { flush: 'sync' })
onBeforeUnmount(invalidate)
onDeactivated(() => { visible.value = false; invalidate() })
const open = async () => {
  if (!props.scope || props.disabled || loading.value || saving.value || visible.value) return
  sessionKey = approvalInvalidation.syncSession().key
  clear(); visible.value = true; loading.value = true
  const current = ++generation
  const scope = { ...props.scope }
  const isCurrent = () => current === generation && visible.value && !props.disabled && approvalInvalidation.isCurrent(sessionKey) && JSON.stringify(scope) === JSON.stringify(props.scope)
  try {
    const result = await getEmployeeSignatureQualification(scope)
    if (!isCurrent()) return
    if (!['PIN', 'PASSWORD'].includes(result.credentialType)) throw new Error('签名方式缺失或无效')
    if (result.identityDomain !== scope.identityDomain) throw new Error('员工签名身份不一致，请重新选择员工')
    qualification.value = result
    currentType.value = result.credentialType; credentialType.value = result.credentialType
  } catch (cause) { if (isCurrent()) error.value = cause instanceof Error ? cause.message : String(cause) }
  finally { if (isCurrent()) loading.value = false }
}
const save = async () => {
  if (!visible.value || props.disabled || !props.scope || !currentType.value || !credentialType.value || loading.value || saving.value || qualification.value?.locked) return
  if (!approvalInvalidation.isCurrent(sessionKey)) { visible.value = false; return }
  if (!currentPassword.value || (credentialType.value === 'PASSWORD' && newPassword.value !== confirmation.value)) {
    error.value = '请填写当前签名凭据，并确保两次新密码一致。'; return
  }
  if (currentType.value === 'PIN' && !/^[0-9]{6}$/.test(currentPassword.value)) {
    error.value = '请输入完整的六位数字 PIN 码。'; return
  }
  if (credentialType.value === 'PIN' && (newPin.value || confirmPin.value) && (!/^[0-9]{6}$/.test(newPin.value) || newPin.value !== confirmPin.value)) {
    error.value = 'PIN 码必须为六位数字，且两次输入一致。'; return
  }
  if (credentialType.value === 'PASSWORD' && (qualification.value?.changeRequired || qualification.value?.expired) && !newPassword.value) {
    error.value = '请设置新的有效签名密码，或切换为 PIN 码。'; return
  }
  const current = generation
  const submittedSession = sessionKey
  const scope = { ...props.scope }
  const isCurrent = () => current === generation && visible.value && !props.disabled && approvalInvalidation.isCurrent(submittedSession) && JSON.stringify(scope) === JSON.stringify(props.scope)
  saving.value = true; error.value = ''
  try {
    await changeEmployeeSignaturePassword({ ...scope, currentPassword: currentPassword.value, credentialType: credentialType.value,
      ...(credentialType.value === 'PASSWORD' && newPassword.value ? { newPassword: newPassword.value } : {}),
      ...(credentialType.value === 'PIN' && newPin.value ? { newPin: newPin.value } : {}) })
    if (!isCurrent()) return
    window.dispatchEvent(new Event('signature-settings-changed'))
    visible.value = false; message.success('签名设置已更新，请按所选方式提交。')
  } catch (cause) { if (isCurrent()) error.value = cause instanceof Error ? cause.message : String(cause) }
  finally {
    if (isCurrent()) {
      currentPassword.value = ''; newPassword.value = ''; confirmation.value = ''; newPin.value = ''; confirmPin.value = ''; saving.value = false
    }
  }
}
</script>
