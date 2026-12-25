<template>
  <div class="production-leader-workbench-page" data-production-leader-workbench-page>
    <TeamLeaderWorkbenchPage
      v-if="verified"
      leader-type="PRODUCTION"
      :show-leader-type-tabs="false"
      :show-production-module-tabs="true"
      :title="isPackagingLeader ? '包装组长' : '生产班长'"
      :subtitle="isPackagingLeader
        ? '查看本租户全部活跃工单，审核自己员工的报工，并办理整单完工'
        : '查看员工提交的订单与报工，处理复核、异常和修改记录'"
    />
    <el-card v-else-if="active" shadow="never" class="leader-entry">
      <p v-if="!policy && !entryError" role="status">正在读取工作台身份验证配置…</p>
      <template v-else-if="!policy">
        <p role="alert" class="leader-entry__error">{{ entryError }}</p>
        <el-button @click="loadPolicy">重新加载</el-button>
      </template>
      <form v-else @submit.prevent="verifyEntry">
        <h2>{{ isPackagingLeader ? '包装组长' : '生产班长' }}身份验证</h2>
        <p>请输入本人的电子签名凭据。</p>
        <SignatureCredentialInput credential-only
          :key="entryGeneration"
          v-model="credential"
          :disabled="verifying"
          assignment-presentation
          autofocus
          @pin-complete="verifyEntry"
        />
        <p v-if="entryError" role="alert" class="leader-entry__error">{{ entryError }}</p>
        <el-button
          type="primary"
          native-type="submit"
          :loading="verifying"
          :disabled="!credential.trim()"
        >
          验证并进入
        </el-button>
      </form>
    </el-card>
  </div>
</template>

<script setup lang="ts">
import {
  getLeaderEntryPolicy,
  verifyProductionLeaderEntry,
  type LeaderEntryPolicy
} from '@/api/mes/pro/processpool/teamLeader'
import SignatureCredentialInput from '@/components/SignatureCredentialInput/SignatureCredentialInput.vue'
import TeamLeaderWorkbenchPage from '@/views/mes/pro/processpool/TeamLeaderWorkbenchPage.vue'
import { useUserStore } from '@/store/modules/user'
import { authContextRevision } from '@/utils/auth'
import { toChineseErrorMessage } from '@/utils/errorMessage'

const userStore = useUserStore()
const policy = ref<LeaderEntryPolicy>()
const isPackagingLeader = computed(() => policy.value?.packagingLeader)
const active = ref(true)
const verified = ref(false)
const verifying = ref(false)
const credential = ref('')
const entryError = ref('')
const entryGeneration = ref(0)

const lockEntry = () => {
  entryGeneration.value++
  policy.value = undefined
  verified.value = false
  verifying.value = false
  credential.value = ''
  entryError.value = ''
}

const loadPolicy = async () => {
  lockEntry()
  if (!active.value) return
  const generation = entryGeneration.value
  try {
    const result = await getLeaderEntryPolicy()
    if (generation !== entryGeneration.value) return
    if (typeof result?.signatureRequired !== 'boolean' || typeof result.packagingLeader !== 'boolean') {
      throw new Error('工作台身份验证配置无效。')
    }
    policy.value = result
    verified.value = !result.signatureRequired
  } catch (error) {
    if (generation !== entryGeneration.value) return
    const reason = toChineseErrorMessage(error instanceof Error ? error.message : String(error))
    entryError.value = `无法读取工作台身份验证配置：${reason}`
  }
}

const verifyEntry = async () => {
  if (!policy.value?.signatureRequired || verified.value || verifying.value || !credential.value.trim()) return
  const generation = entryGeneration.value
  verifying.value = true
  entryError.value = ''
  try {
    const accepted = await verifyProductionLeaderEntry(credential.value)
    if (generation !== entryGeneration.value) return
    if (accepted !== true) throw new Error('电子签名验证未通过，请重新输入。')
    verified.value = true
  } catch (error) {
    if (generation !== entryGeneration.value) return
    entryError.value = toChineseErrorMessage(error instanceof Error ? error.message : String(error))
  } finally {
    if (generation === entryGeneration.value) {
      credential.value = ''
      verifying.value = false
    }
  }
}

watch([active, authContextRevision, () => userStore.getUser.id], loadPolicy, {
  immediate: true,
  flush: 'sync'
})
onActivated(() => {
  active.value = true
})
onDeactivated(() => {
  active.value = false
})
onBeforeUnmount(lockEntry)

defineOptions({ name: 'MesProProcessPoolProductionLeaderWorkbench' })
</script>

<style scoped>
.production-leader-workbench-page {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.leader-entry {
  width: min(100%, 420px);
  margin: 8vh auto 0;
}

.leader-entry h2 {
  margin: 0;
  font-size: 18px;
}

.leader-entry__error {
  color: var(--el-color-danger);
}

.leader-entry form > .el-button {
  width: 100%;
  margin-top: 20px;
}
</style>
