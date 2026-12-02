<template>
  <ContentWrap>
    <div class="signature-governance">
      <el-alert
        v-if="routeTabError"
        :closable="false"
        show-icon
        type="error"
        :title="routeTabError"
      />

      <SignatureGovernanceRecordsPane
        v-if="activeTab === 'signature-records' && canAccessCurrentTab"
      />
      <DccSignatureAuthorizationsPane
        v-if="activeTab === 'authorizations' && canAccessCurrentTab"
      />
      <RetentionGovernanceListPane v-if="activeTab === 'retention' && canAccessCurrentTab" />
      <PeriodicReviewGovernanceListPane
        v-if="activeTab === 'periodic-review' && canAccessCurrentTab"
      />
      <CsvPackageGovernanceListPane v-if="activeTab === 'csv-package' && canAccessCurrentTab" />
      <PolicyGovernanceListPane v-if="activeTab === 'policy' && canAccessCurrentTab" />
    </div>
  </ContentWrap>
</template>

<script lang="ts" setup>
import DccSignatureAuthorizationsPane from './components/DccSignatureAuthorizationsPane.vue'
import CsvPackageGovernanceListPane from './components/CsvPackageGovernanceListPane.vue'
import PeriodicReviewGovernanceListPane from './components/PeriodicReviewGovernanceListPane.vue'
import PolicyGovernanceListPane from './components/PolicyGovernanceListPane.vue'
import RetentionGovernanceListPane from './components/RetentionGovernanceListPane.vue'
import SignatureGovernanceRecordsPane from './components/SignatureGovernanceRecordsPane.vue'
import { useUserStore } from '@/store/modules/user'
import { canAccessSignaturePath } from '@/utils/signatureAccess'

defineOptions({ name: 'SignatureGovernanceWorkbench' })

type ActiveTab =
  | 'signature-records'
  | 'authorizations'
  | 'retention'
  | 'periodic-review'
  | 'csv-package'
  | 'policy'

const route = useRoute()
const userStore = useUserStore()
const signatureTabRoutes: Record<ActiveTab, string> = {
  'signature-records': '/signature-governance/signature-records',
  authorizations: '/signature-governance/authorizations',
  retention: '/signature-governance/retention',
  'periodic-review': '/signature-governance/periodic-review',
  'csv-package': '/signature-governance/csv-package',
  policy: '/signature-governance/policy'
}

const activeTab = computed(() =>
  (Object.keys(signatureTabRoutes) as ActiveTab[]).find(
    (tab) => signatureTabRoutes[tab] === route.path.replace(/\/+$/, '')
  )
)
const canAccessCurrentTab = computed(() =>
  canAccessSignaturePath(route.path, userStore.getRoles, userStore.getPermissions)
)

const routeTabError = computed(() => {
  if (!canAccessCurrentTab.value) {
    return '当前账号无权访问此电子签名页面，请联系管理员核对专用角色及查询权限'
  }
  return activeTab.value ? '' : '未识别的电子签名治理入口'
})
</script>

<style scoped>
.signature-governance {
  display: flex;
  flex-direction: column;
  gap: 12px;
}
</style>
