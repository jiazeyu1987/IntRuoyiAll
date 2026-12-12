<template>
  <el-form
    v-if="!passwordChangeRequired"
    v-show="getShow"
    ref="formLogin"
    :model="loginData.loginForm"
    :rules="LoginRules"
    class="login-form"
    label-position="top"
    label-width="120px"
    size="large"
  >
    <el-row class="mx-[-10px]">
      <el-col :span="24" class="px-10px">
        <el-form-item>
          <LoginFormTitle class="w-full" />
        </el-form-item>
      </el-col>
      <el-col v-if="displayLoginError" :span="24" class="px-10px">
        <el-alert
          :title="displayLoginError"
          type="error"
          :closable="false"
          show-icon
          class="login-error-alert"
        />
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-form-item v-if="loginData.tenantEnable === 'true'" prop="tenantName">
          <el-select
            v-model="loginData.loginForm.tenantName"
            :reserve-keyword="false"
            class="w-full"
            clearable
            default-first-option
            filterable
            :placeholder="t('login.tenantNamePlaceholder')"
            :loading="tenantListLoading"
            @change="handleTenantSelection"
          >
            <template #prefix>
              <component :is="iconHouse" />
            </template>
            <el-option
              v-for="item in tenantOptions"
              :key="item.id"
              :label="item.name"
              :value="item.name"
            >
              <div class="tenant-history-option">
                <span class="tenant-history-name">{{ item.name }}</span>
                <span class="tenant-history-username">{{ authUtil.getLoginFormByTenantName(item.name)?.username }}</span>
              </div>
            </el-option>
          </el-select>
        </el-form-item>
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-form-item prop="username">
          <el-input
            v-model="loginData.loginForm.username"
            :placeholder="t('login.usernamePlaceholder')"
            :prefix-icon="iconAvatar"
          />
        </el-form-item>
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-form-item prop="password">
          <el-input
            v-model="loginData.loginForm.password"
            :placeholder="t('login.passwordPlaceholder')"
            :prefix-icon="iconLock"
            show-password
            type="password"
            @keyup.enter="submitLogin()"
          />
        </el-form-item>
      </el-col>
      <el-col :span="24" class="px-10px mt-[-20px] mb-[-20px]">
        <el-form-item>
          <el-row justify="space-between" style="width: 100%">
            <el-col :span="6">
              <el-checkbox v-model="loginData.loginForm.rememberMe">
                {{ t('login.remember') }}
              </el-checkbox>
            </el-col>
            <el-col :offset="6" :span="12">
              <el-link
                class="float-right"
                type="primary"
                @click="setLoginState(LoginStateEnum.RESET_PASSWORD)"
              >
                {{ t('login.forgetPassword') }}
              </el-link>
            </el-col>
          </el-row>
        </el-form-item>
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-form-item>
          <XButton
            :loading="loginLoading"
            :title="t('login.login')"
            class="w-full"
            type="primary"
            @click="submitLogin()"
          />
        </el-form-item>
      </el-col>
    </el-row>
  </el-form>
  <el-form
    v-else-if="getShow && passwordChangeRequired"
    ref="formPasswordChange"
    :model="changePasswordForm"
    :rules="passwordChangeRules"
    class="login-form"
    label-position="top"
    label-width="120px"
    size="large"
    data-testid="required-password-change-form"
    @submit.prevent="submitRequiredPasswordChange"
  >
    <el-row class="mx-[-10px]">
      <el-col :span="24" class="px-10px">
        <el-form-item>
          <LoginFormTitle class="w-full" />
        </el-form-item>
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-alert
          :title="t('login.passwordChangeRequired')"
          type="warning"
          :closable="false"
          show-icon
        />
      </el-col>
      <el-col v-if="displayLoginError" :span="24" class="px-10px">
        <el-alert :title="displayLoginError" type="error" :closable="false" show-icon />
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-form-item :label="t('profile.password.oldPassword')" prop="oldPassword">
          <el-input
            v-model="changePasswordForm.oldPassword"
            type="password"
            show-password
            autocomplete="current-password"
            data-testid="required-password-change-current"
          />
        </el-form-item>
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-form-item :label="t('profile.password.newPassword')" prop="newPassword">
          <el-input
            v-model="changePasswordForm.newPassword"
            type="password"
            show-password
            autocomplete="new-password"
            data-testid="required-password-change-new"
          />
        </el-form-item>
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-form-item :label="t('profile.password.confirmPassword')" prop="confirmPassword">
          <el-input
            v-model="changePasswordForm.confirmPassword"
            type="password"
            show-password
            autocomplete="new-password"
            data-testid="required-password-change-confirm"
          />
        </el-form-item>
      </el-col>
      <el-col :span="24" class="px-10px">
        <el-form-item>
          <XButton
            :loading="loginLoading"
            :title="t('login.changePassword')"
            class="w-full"
            type="primary"
            native-type="submit"
          />
        </el-form-item>
      </el-col>
    </el-row>
  </el-form>
</template>
<script lang="ts" setup>
import { ElLoading } from 'element-plus'
import LoginFormTitle from './LoginFormTitle.vue'
import type { RouteLocationNormalizedLoaded } from 'vue-router'

import { useIcon } from '@/hooks/web/useIcon'

import * as authUtil from '@/utils/auth'
import { usePermissionStore } from '@/store/modules/permission'
import * as LoginApi from '@/api/login'
import { getTenantList } from '@/api/system/tenant'
import { LoginStateEnum, resolveLoginErrorMessage, useFormValid, useLoginState, useLoginTenant } from './useLogin'
import { systemPasswordRule } from '@/views/system/user/systemPasswordPolicy'

defineOptions({ name: 'LoginForm' })

const { t } = useI18n()
const iconHouse = useIcon({ icon: 'ep:house' })
const iconAvatar = useIcon({ icon: 'ep:avatar' })
const iconLock = useIcon({ icon: 'ep:lock' })
const formLogin = ref()
const formPasswordChange = ref()
const { validForm } = useFormValid(formLogin)
const { validForm: validPasswordChangeForm } = useFormValid(formPasswordChange)
const { resolveTenantId } = useLoginTenant()
const { setLoginState, getLoginState } = useLoginState()
const { currentRoute, push } = useRouter()
const permissionStore = usePermissionStore()
const redirect = ref<string>('')
const loginLoading = ref(false)
const loginErrorMessage = ref('')
const displayLoginError = computed(() => loginErrorMessage.value || permissionStore.initializationError)
const passwordChangeRequired = ref(false)
const passwordChangeSubmitting = ref(false)
const changePasswordForm = reactive({
  oldPassword: '',
  newPassword: '',
  confirmPassword: ''
})
const loading = ref() // ElLoading.service 返回的实例

const getShow = computed(() => unref(getLoginState) === LoginStateEnum.LOGIN)

const LoginRules = {
  tenantName: [required],
  username: [required],
  password: [required]
}
const validatePasswordConfirmation = (_rule: unknown, value: string, callback: (error?: Error) => void) => {
  if (value !== changePasswordForm.newPassword) {
    callback(new Error(t('profile.password.diffPwd')))
    return
  }
  callback()
}
const passwordChangeRules = {
  oldPassword: [required],
  newPassword: [required, systemPasswordRule],
  confirmPassword: [required, { validator: validatePasswordConfirmation, trigger: 'blur' }]
}
const tenantOptions = ref<{ id: number; name: string; defaultLogin: boolean }[]>([])
const tenantListLoading = ref(false)
const loginData = reactive({
  isShowPassword: false,
  tenantEnable: import.meta.env.VITE_APP_TENANT_ENABLE,
  loginForm: {
    tenantName: '',
    username: '',
    password: '',
    rememberMe: false
  }
})

// 账号密码登录不再触发图形验证码，直接进入正式登录接口。
const submitLogin = async () => {
  await handleLogin()
}
// 获取租户 ID
const getTenantId = async () => {
  return await resolveTenantId(loginData.tenantEnable, loginData.loginForm.tenantName)
}
// 记住我
const loadTenantOptions = async () => {
  if (loginData.tenantEnable !== 'true') return
  tenantListLoading.value = true
  try {
    tenantOptions.value = await getTenantList()
    if (!loginData.loginForm.tenantName) {
      const defaultTenant = tenantOptions.value.find((item) => item.defaultLogin)
      if (!defaultTenant) throw new Error('未配置登录默认租户，请联系管理员设置。')
      loginData.loginForm.tenantName = defaultTenant.name
    }
  } catch (error) {
    loginErrorMessage.value = resolveLoginErrorMessage(error)
  } finally {
    tenantListLoading.value = false
  }
}

const applyLoginFormCache = (loginForm?: authUtil.LoginFormType) => {
  if (!loginForm) {
    return
  }
  loginData.loginForm = {
    ...loginData.loginForm,
    username: loginForm.username,
    password: '',
    rememberMe: loginForm.rememberMe,
    tenantName: loginForm.tenantName
  }
}

const handleTenantSelection = () => {
  loginData.loginForm.password = ''
}

const getLoginFormCache = () => {
  applyLoginFormCache(authUtil.getLoginForm())
}
const isPasswordChangeRequiredError = (error: unknown) => {
  const errorLike = error as any
  const code = Number(errorLike?.response?.data?.code ?? errorLike?.code ?? 0)
  return code === 1002000011 || code === 1002000009
}

const completeLogin = async (loginForm: authUtil.LoginFormType, tenantId: number | boolean) => {
  const res = await LoginApi.login(loginForm, tenantId)
  if (!res) {
    return
  }
  loading.value = ElLoading.service({
    lock: true,
    text: '正在加载系统中...',
    background: 'rgba(0, 0, 0, 0.7)'
  })
  authUtil.setLoginForm(loginForm)
  authUtil.setToken(res)
  if (!redirect.value || redirect.value === '/' || redirect.value === '/index') {
    redirect.value = '/user/profile'
  }
  if (redirect.value.indexOf('sso') !== -1) {
    window.location.href = window.location.href.replace('/login?redirect=', '')
  } else {
    try {
      await push({ path: redirect.value })
    } catch (error) {
      loginErrorMessage.value = resolveLoginErrorMessage(error, 'permission')
      throw error
    }
  }
}

// 登录
const handleLogin = async () => {
  loginLoading.value = true
  loginErrorMessage.value = ''
  permissionStore.initializationError = ''
  try {
    const tenantId = await getTenantId()
    if (!tenantId) {
      loginErrorMessage.value = resolveLoginErrorMessage(new Error('TENANT_NOT_FOUND'), 'tenant')
      return
    }
    const data = await validForm()
    if (!data) {
      return
    }
    const loginDataLoginForm = { ...loginData.loginForm }
    await completeLogin(loginDataLoginForm, tenantId)
  } catch (error) {
    if (isPasswordChangeRequiredError(error)) {
      passwordChangeRequired.value = true
      changePasswordForm.oldPassword = loginData.loginForm.password
      loginData.loginForm.password = ''
      loginErrorMessage.value = ''
    } else {
      loginErrorMessage.value = resolveLoginErrorMessage(error, 'auth')
    }
  } finally {
    loginLoading.value = false
    loading.value?.close()
  }
}

const submitRequiredPasswordChange = async () => {
  if (passwordChangeSubmitting.value) return
  passwordChangeSubmitting.value = true
  loginLoading.value = true
  loginErrorMessage.value = ''
  permissionStore.initializationError = ''
  let passwordChangeAttempted = false
  try {
    const tenantId = await getTenantId()
    if (!tenantId) {
      loginErrorMessage.value = resolveLoginErrorMessage(new Error('TENANT_NOT_FOUND'), 'tenant')
      return
    }
    const valid = await validPasswordChangeForm()
    if (!valid) {
      return
    }
    const newPassword = changePasswordForm.newPassword
    passwordChangeAttempted = true
    await LoginApi.changePasswordBeforeLogin(
      {
        username: loginData.loginForm.username,
        oldPassword: changePasswordForm.oldPassword,
        newPassword
      },
      tenantId
    )
    passwordChangeRequired.value = false
    const changedLoginForm = { ...loginData.loginForm, password: newPassword, rememberMe: false }
    await completeLogin(changedLoginForm, tenantId)
  } catch (error) {
    loginErrorMessage.value = resolveLoginErrorMessage(error, 'auth')
  } finally {
    if (passwordChangeAttempted) {
      changePasswordForm.oldPassword = ''
      changePasswordForm.newPassword = ''
      changePasswordForm.confirmPassword = ''
      loginData.loginForm.password = ''
    }
    loginLoading.value = false
    passwordChangeSubmitting.value = false
    loading.value?.close()
  }
}

watch(
  () => currentRoute.value,
  (route: RouteLocationNormalizedLoaded) => {
    redirect.value = route?.query?.redirect as string
  },
  {
    immediate: true
  }
)
onMounted(() => {
  getLoginFormCache()
  loadTenantOptions()
  // 租户和用户名独立于“记住我”保存，密码不进入缓存。
  watch(
    () => [loginData.loginForm.tenantName, loginData.loginForm.username, loginData.loginForm.rememberMe],
    () => authUtil.setLoginForm({ ...loginData.loginForm }),
    { flush: 'sync' }
  )
})
</script>

<style lang="scss" scoped>
:deep(.anticon) {
  &:hover {
    color: var(--el-color-primary) !important;
  }
}

.login-code {
  float: right;
  width: 100%;
  height: 38px;

  img {
    width: 100%;
    height: auto;
    max-width: 100px;
    vertical-align: middle;
    cursor: pointer;
  }
}

.tenant-history-option {
  display: flex;
  justify-content: space-between;
  gap: 12px;
  width: 100%;
}

.tenant-history-name {
  color: #172033;
}

.tenant-history-username {
  color: #6b7280;
  font-size: 12px;
}

.login-error-alert {
  margin-bottom: 8px;
  line-height: 20px;
}
</style>
