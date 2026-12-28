<template>
  <ContentWrap v-loading="loading">
    <el-page-header title="返回列表" content="注册证修改" @back="returnToList" />
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template v-if="certificate">
      <el-button v-if="certificate.currentVersionId && String(certificate.currentVersionId) !== String(certificate.versionId)" @click="selectVersion(certificate.currentVersionId)">查看现行证</el-button>
      <el-button v-if="isAdministrator && certificate.pendingVersionId && String(certificate.pendingVersionId) !== String(certificate.versionId)" @click="selectVersion(certificate.pendingVersionId)">办理待生效证</el-button>
      <section v-if="summary" class="registration-detail-prototype handling-summary">
        <div class="header"><h1>{{ summary.title }}</h1><p v-if="summary.subtitle">{{ summary.subtitle }}</p>
          <div class="row"><span v-if="summary.number">{{ summary.numberLabel }}：{{ summary.number }}</span><span class="chip">{{ summary.status }}</span><strong>{{ certificate.status === 'PENDING_EFFECTIVE' ? '待生效证' : '现行证' }} · 第 {{ certificate.versionNo }} 版</strong></div>
          <div v-for="(row,index) in summary.summaryRows" :key="index" class="facts"><div v-for="item in row" :key="item.key" class="fact"><span class="label">{{ item.label }}</span><strong><a v-if="item.link" :href="item.link" target="_blank" rel="noopener noreferrer">查看链接 ↗</a><template v-else>{{ item.text }}</template></strong></div></div>
        </div>
      </section>
      <el-alert v-if="notice" :title="notice" type="warning" :closable="false" class="my-16px"><el-button @click="reload">核对最新数据并重新载入</el-button></el-alert>
      <el-tabs :model-value="active" @update:model-value="selectAction" aria-label="注册证办理">
        <el-tab-pane v-for="item in options" :key="item.key" :name="item.key" :disabled="item.disabled">
          <template #label><span :title="item.hint">{{ item.label }}</span></template>
        </el-tab-pane>
      </el-tabs>
      <ChangeDialog v-if="mayChange && visited.has('change')" v-show="active === 'change'" v-model="changeOpen" embedded :certificate="certificate" @cancel="returnToList" @draft-state="setDraft('change', $event)" @saved="saved('change')" />
      <RenewalDialog v-if="mayRenew && visited.has('renewal')" v-show="active === 'renewal'" v-model="renewalOpen" embedded :certificate="certificate" @cancel="returnToList" @draft-state="setDraft('renewal', $event)" @saved="saved('renewal')" />
      <ModifyDialog v-if="mayModify && visited.has('modify')" v-show="active === 'modify'" v-model="modifyOpen" embedded :version-type="versionType" :certificate-id="certificate.certificateId" :version-id="certificate.versionId" :catalog-product-code="route.query.catalogProductCode ? String(route.query.catalogProductCode) : undefined" @cancel="returnToList" @draft-state="setDraft('modify', $event)" @saved="saved('modify')" />
      <el-form v-if="active === 'void' && mayVoid" :disabled="saving" label-position="top" @submit.prevent>
        <el-descriptions :column="1" border class="my-16px"><el-descriptions-item label="撤销证件">{{ summary?.title }} · {{ summary?.number || '未记录编号' }}</el-descriptions-item><el-descriptions-item label="受影响版本">现行版本 ID：{{ certificate.currentVersionId === undefined ? '未返回' : certificate.currentVersionId || '无' }}；待生效版本 ID：{{ certificate.pendingVersionId === undefined ? '未返回' : certificate.pendingVersionId || '无' }}；本次选择第 {{ certificate.versionNo }} 版（ID {{ certificate.versionId }}）</el-descriptions-item></el-descriptions>
        <el-alert title="撤销整张注册证后，现行证和待生效版本均失效，历史与材料仍保留。" type="warning" :closable="false" />
        <el-form-item label="撤销日期" required><el-date-picker v-model="voidDate" value-format="YYYY-MM-DD" /></el-form-item>
        <el-form-item label="撤销原因" required><el-input v-model="voidReason" type="textarea" :maxlength="512" show-word-limit /></el-form-item>
        <el-button type="danger" :loading="saving" @click="confirmVoid">撤销整张注册证</el-button>
        <el-dialog
          v-model="confirming" title="撤销确认" width="min(500px, 94vw)" append-to-body destroy-on-close
          :close-on-click-modal="false" :show-close="!saving" :close-on-press-escape="!saving" @closed="signaturePin = ''"
        >
          <p class="void-summary">{{ summary?.title }} · {{ summary?.number || '未记录编号' }}</p>
          <p>确认后，整张注册证及其待生效版本立即失效。历史和附件仍保留。</p>
          <p class="mt-16px mb-8px">请输入本人六位 PIN 码</p>
          <PinCodeInput :key="pinAttempt" v-model="signaturePin" complete-only :disabled="saving" />
          <el-alert v-if="voidError" class="mt-12px" type="error" :closable="false" :title="voidError" />
          <template #footer>
            <el-button :disabled="saving" @click="confirming = false">取消</el-button>
            <el-button type="danger" :disabled="signaturePin.length !== 6" :loading="saving" @click="revoke">确认撤销</el-button>
          </template>
        </el-dialog>
      </el-form>
    </template>
  </ContentWrap>
</template>
<script setup lang="ts">
import { sessionExit } from '@/utils/sessionExit'
import { computed, ref, reactive, watch, nextTick, onBeforeUnmount } from 'vue'
import { useRoute, useRouter, onBeforeRouteLeave, onBeforeRouteUpdate } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { checkRole } from '@/utils/permission'
import { useUserStore } from '@/store/modules/user'
import PinCodeInput from '@/components/SignatureCredentialInput/PinCodeInput.vue'
import { handlingOptions, type Action } from './options'
import { getRegistrationCertificateDetail, voidRegistrationCertificate, type DccRegistrationCertificateDetailVO } from '@/api/dcc/registrationCertificate'
import { getRegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { buildFields } from '../detail/fields'
import { snapshotFor } from '../detail/materials'
import type { DraftState } from '../shared/draftState'
import ChangeDialog from '../change/ChangeDialog.vue'
import RenewalDialog from '../renewal/RenewalDialog.vue'
import ModifyDialog from '../modify/ModifyDialog.vue'
const route=useRoute(), router=useRouter()
const userStore = useUserStore()
const confirming = ref(false)
const signaturePin = ref('')
const pinAttempt = ref(0)
const voidError = ref('')
const versionType = ref<'INITIAL_CERTIFICATE' | 'RENEWAL_CERTIFICATE'>()
const certificate=ref<DccRegistrationCertificateDetailVO & {currentVersionId?:number|string;pendingVersionId?:number|string}>(), summary=ref<ReturnType<typeof buildFields>>()
const loading=ref(false), error=ref(''), notice=ref(''), active=ref(''), visited=ref(new Set<string>())
const changeOpen=ref(false), renewalOpen=ref(false), modifyOpen=ref(false), saving=ref(false), voidDate=ref(''), voidReason=ref('')
const drafts=reactive<Record<Action,DraftState>>({change:{dirty:false,busy:false},renewal:{dirty:false,busy:false},modify:{dirty:false,busy:false},void:{dirty:false,busy:false}})
const setDraft=(action:Action,state:DraftState)=>{drafts[action]=state}
const dirty=computed(()=>Object.values(drafts).some(state=>state.dirty))
const busy=computed(()=>saving.value||Object.values(drafts).some(state=>state.busy))
const options = computed(() => certificate.value ? handlingOptions(certificate.value, userStore.getRoles) : [])
const canOpen = (key: Action) => options.value.some(item => item.key === key && !item.disabled)
const mayChange = computed(() => canOpen('change'))
const mayRenew = computed(() => canOpen('renewal'))
const mayModify = computed(() => canOpen('modify'))
const mayVoid = computed(() => canOpen('void'))
const isAdministrator = computed(() => checkRole(['super_admin','tenant_admin']))
watch([voidDate,voidReason],()=>setDraft('void',{dirty:!!(voidDate.value||voidReason.value),busy:saving.value}))
watch(active,async value=>{if(!value)return;visited.value.add(value);await nextTick();if(value==='change')changeOpen.value=true;if(value==='renewal')renewalOpen.value=true;if(value==='modify')modifyOpen.value=true})
let generation=0
const load=async()=>{
 confirming.value = false
 signaturePin.value = ''
 const token=++generation;loading.value=true;error.value='';notice.value='';certificate.value=undefined;summary.value=undefined;visited.value=new Set();active.value='';changeOpen.value=false;renewalOpen.value=false;modifyOpen.value=false;voidDate.value='';voidReason.value=''
 for(const action of Object.keys(drafts) as Action[])drafts[action]={dirty:false,busy:false}
 try{
  const data=await getRegistrationCertificateDetail(String(route.params.id),route.query.versionId?String(route.query.versionId):undefined)
  if(route.query.versionId && String(data.versionId)!==String(route.query.versionId))throw new Error('选中的证件版本与返回数据不一致，请返回列表重新选择')
  const archive=await getRegistrationArchive(data.certificateId,data.versionId)
  if(token!==generation)return
  if(String(archive.version.id)!==String(data.versionId)||String(archive.snapshotId)!==String(data.snapshotId))throw new Error('证件版本已变化，请刷新后重新办理')
  versionType.value = archive.version.versionType
  summary.value=buildFields(data,archive,snapshotFor(archive,data.snapshotId),false)
  certificate.value = data
  const requested = route.query.action
  const selected = options.value.find(item => requested ? item.key === requested : !item.disabled)
  if (!selected || selected.disabled) throw new Error(selected?.hint || '该版本没有可办理业务，请返回列表刷新权限与状态')
  active.value = selected.key
 }catch(e){if(token===generation)error.value=e instanceof Error?e.message:String(e)}finally{if(token===generation)loading.value=false}
}
watch([() => route.params.id, () => route.query.versionId], load, { immediate: true })
const selectAction = (key: string | number) => {
  if (key === active.value || !options.value.some(item => item.key === key && !item.disabled)) return
  void router.replace({ query: { ...route.query, action: String(key) } })
}
watch(() => route.query.action, key => {
  if (!certificate.value || loading.value) return
  const selected = options.value.find(item => key ? item.key === key : !item.disabled)
  active.value = selected && !selected.disabled ? selected.key : ''
  error.value = active.value ? '' : selected?.hint || '该版本没有可办理业务，请返回列表刷新权限与状态'
})
const mayDiscard=async()=>{
  if(saving.value || busy.value){error.value='正在读取或提交业务，请完成后再离开';return false}if(!dirty.value)return true;try{await ElMessageBox.confirm('有未保存的输入或附件选择，离开将丢弃这些内容。是否继续？','未保存提醒');return true}catch{return false}}
onBeforeRouteLeave(to => to.path === '/login' && sessionExit.pending ? true : mayDiscard())
onBeforeRouteUpdate(async to=>String(to.params.id)===String(route.params.id)&&String(to.query.versionId)===String(route.query.versionId)?true:mayDiscard())
const beforeUnload=(event:BeforeUnloadEvent)=>{if(dirty.value||busy.value){event.preventDefault();event.returnValue=''}}
window.addEventListener('beforeunload',beforeUnload)
onBeforeUnmount(()=>{generation++;window.removeEventListener('beforeunload',beforeUnload)})
const returnToList=()=>{const back=router.options.history.state.back;if(typeof back==='string' && back.startsWith('/mdm/registration-certificate') && !back.includes('/handling/'))router.back();else void router.push('/mdm/registration-certificate')}
const selectVersion=async(versionId:number|string)=>{await router.replace({query:{...route.query,versionId:String(versionId),action:undefined}})}
const reload=async()=>{if(await mayDiscard())await load()}
const saved=(action:Action)=>{
 setDraft(action,{dirty:false,busy:false});visited.value.delete(action)
 const others=(Object.keys(drafts) as Action[]).filter(key=>key!==action&&drafts[key].dirty)
 if(others.length){notice.value='本页签已保存；其他页签的未保存内容仍保留。来源版本可能变化，请先核对最新数据，再继续提交。';active.value=others[0];return}
 for(const key of Object.keys(drafts) as Action[])drafts[key]={dirty:false,busy:false}
 returnToList()
}
const confirmVoid = () => {
  if (!certificate.value || !mayVoid.value || saving.value) return
  if (!voidDate.value || !voidReason.value.trim()) {
    error.value = '请填写撤销日期和原因'
    return
  }
  if ((Object.keys(drafts) as Action[]).some(key => key !== 'void' && drafts[key].dirty)) {
    error.value = '其他页签有未保存内容，请先处理。整证撤销后这些业务将不可继续'
    return
  }
  error.value = ''
  voidError.value = ''
  signaturePin.value = ''
  confirming.value = true
}
const revoke = async () => {
  const target = certificate.value
  if (!target || !confirming.value || !mayVoid.value || saving.value || !/^[0-9]{6}$/.test(signaturePin.value)) return
  saving.value = true
  voidError.value = ''
  try {
    const latest = await getRegistrationCertificateDetail(target.certificateId, target.versionId)
    if (latest.rowVersion !== target.rowVersion || latest.status !== target.status ||
      String(latest.versionId) !== String(target.versionId) || !mayVoid.value) {
      throw new Error('证件状态已变化，请核对最新数据后再撤销')
    }
    await voidRegistrationCertificate(target.certificateId, {
      expectedRowVersion: latest.rowVersion, approvalDate: voidDate.value,
      voidReason: voidReason.value.trim(), signaturePin: signaturePin.value
    }, crypto.randomUUID())
    confirming.value = false
    saving.value = false
    saved('void')
  } catch (e) {
    voidError.value = e instanceof Error ? e.message : String(e)
  } finally {
    saving.value = false
    signaturePin.value = ''
    pinAttempt.value++
  }
}
</script>
<style src="../detail/registration-prototype.css"></style>
<style scoped>.void-summary{font-weight:600;overflow-wrap:anywhere;margin-bottom:10px}.handling-summary{margin:16px 0}.handling-summary .header{position:static}.handling-summary h1{font-size:24px}.handling-summary .facts{flex-wrap:wrap}</style>
