<template>
  <el-form ref="formRef" :model="password" :rules="rules" :label-width="200">
    <el-form-item :label="t('profile.password.oldPassword')" prop="oldPassword">
      <InputPassword v-model="password.oldPassword" :disabled="submitting" />
    </el-form-item>
    <el-form-item :label="t('profile.password.newPassword')" prop="newPassword">
      <InputPassword v-model="password.newPassword" :disabled="submitting" strength />
    </el-form-item>
    <el-form-item :label="t('profile.password.confirmPassword')" prop="confirmPassword">
      <InputPassword v-model="password.confirmPassword" :disabled="submitting" strength />
    </el-form-item>
    <el-form-item>
      <XButton
        :title="t('common.save')"
        type="primary"
        :loading="submitting"
        :disabled="submitting"
        @click="submit(formRef)"
      />
      <XButton
        :title="t('common.reset')"
        type="danger"
        :disabled="submitting"
        @click="reset(formRef)"
      />
    </el-form-item>
  </el-form>
</template>
<script lang="ts" setup>
import type { FormInstance, FormRules } from 'element-plus'

import { InputPassword } from '@/components/InputPassword'
import { updateUserPassword } from '@/api/system/user/profile'
import { systemPasswordRule } from '@/views/system/user/systemPasswordPolicy'
import { isNavigationFailure } from 'vue-router'
import { useUserStore } from '@/store/modules/user'

defineOptions({ name: 'ResetPwd' })

const { t } = useI18n()
const message = useMessage()
const userStore = useUserStore()
const { push } = useRouter()
const formRef = ref<FormInstance>()
const submitting = ref(false)
const password = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})

// 表单校验
const equalToPassword = (_rule, value, callback) => {
  if (password.newPassword !== value) {
    callback(new Error(t('profile.password.diffPwd')))
  } else {
    callback()
  }
}

const rules = reactive<FormRules>({
  oldPassword: [{ required: true, message: t('profile.password.oldPwdMsg'), trigger: 'blur' }],
  newPassword: [
    { required: true, message: t('profile.password.newPwdMsg'), trigger: 'blur' },
    systemPasswordRule
  ],
  confirmPassword: [
    { required: true, message: t('profile.password.cfPwdMsg'), trigger: 'blur' },
    { required: true, validator: equalToPassword, trigger: 'blur' }
  ]
})

const isFieldValidationError = (error: unknown) => {
  if (!error || typeof error !== 'object' || error instanceof Error) return false
  const entries = Object.entries(error)
  return (
    entries.length > 0 &&
    entries.every(
      ([field, errors]) =>
        Object.prototype.hasOwnProperty.call(password, field) &&
        Array.isArray(errors) &&
        errors.length > 0 &&
        errors.every((item) => item?.field === field && typeof item?.message === 'string')
    )
  )
}

// 按错误码显示明确原因，不展示可能包含密码等请求信息的原始异常。
const passwordUpdateErrorMessage = (error: unknown) => {
  const failure = error as { code?: number | string; response?: { status?: number } } | null
  switch (failure?.code) {
    case 1002003005:
      return '旧密码不正确，请输入当前登录密码'
    case 1002003032:
      return '新密码不能与当前密码或最近 5 次历史密码重复，请使用未用过的密码'
    case 1002003021:
      return '新密码强度不足，至少 8 位且必须包含大写字母、小写字母、数字和特殊字符'
    case 401:
      return '登录已失效，请重新登录后修改密码'
    case 500:
      return '服务异常，暂时无法修改密码，请联系管理员'
    case 'ERR_NETWORK':
      return '网络连接失败，无法确认密码是否修改成功，请检查网络后重新登录确认'
    case 'ECONNABORTED':
    case 'ETIMEDOUT':
      return '修改密码请求超时，无法确认是否修改成功，请重新登录确认'
  }
  const status = failure?.response?.status
  if (typeof status === 'number') {
    return `修改密码请求失败（HTTP ${status}），请联系管理员`
  }
  if (typeof failure?.code === 'number') {
    return `密码修改失败（错误码：${failure.code}），请联系管理员`
  }
  return '密码修改请求异常，未能获取具体原因，请联系管理员'
}

const submit = async (formEl: FormInstance | undefined) => {
  if (!formEl || submitting.value) return
  submitting.value = true
  const snapshot = { ...password }
  try {
    try {
      if (!(await formEl.validate())) return
    } catch (error) {
      if (isFieldValidationError(error)) return
      throw new Error('密码表单校验程序异常，请联系管理员')
    }
    if (
      snapshot.oldPassword !== password.oldPassword ||
      snapshot.newPassword !== password.newPassword ||
      snapshot.confirmPassword !== password.confirmPassword
    ) {
      message.error('密码输入已变更，请重新提交验证')
      return
    }
    try {
      await updateUserPassword(snapshot.oldPassword, snapshot.newPassword)
    } catch (error) {
      message.error(passwordUpdateErrorMessage(error))
      return
    }
    password.oldPassword = ''
    password.newPassword = ''
    password.confirmPassword = ''
    try {
      userStore.clearSession()
    } catch {
      message.error('密码已修改，但本地会话清理失败，请重新登录')
      return
    }
    try {
      formEl.clearValidate()
    } catch {
      message.error('密码已修改，但表单校验状态清理失败，请重新登录')
      return
    }
    message.success('密码已修改，请重新登录')
    try {
      const failure = await push({ path: '/login' })
      if (isNavigationFailure(failure)) {
        message.error('密码已修改，请重新登录')
      }
    } catch {
      message.error('密码已修改，请重新登录')
    }
  } finally {
    submitting.value = false
  }
}

const reset = (formEl: FormInstance | undefined) => {
  if (!formEl || submitting.value) return
  formEl.resetFields()
}
</script>
