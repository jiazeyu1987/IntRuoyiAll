<template>
  <el-config-provider :locale="zhCn"><div class="creation-facts-fields">
    <div v-for="(group, groupIndex) in groups" :key="groupIndex" :class="{ 'certificate-fda-panel': group.title }">
      <div v-if="group.title" class="certificate-fda-panel-heading"><strong>{{ group.title }}</strong><span>{{ group.subtitle }}</span></div>
      <div v-for="(row, rowIndex) in group.rows" :key="rowIndex" class="certificate-field-grid" :class="`columns-${row.length}`">
        <div v-for="field in row" :key="field" class="field-wrap" :data-field="field">
          <label :for="`creation-${field}`"><span v-if="required(field)" class="required-mark">*</span>{{ modifying && model.certificateType === 'DOMESTIC' && field === 'approvalDate' && !filing ? '本版获批日期' : model.certificateType === 'FDA' && field === 'certificateHolder' ? '510(k) / PMA Holder（持证主体）' : filing && field === 'certificateNo' ? '备案编号' : field === 'projectCode' ? '实际项目代码' : model.certificateType === 'CE' && field === 'firstObtainedDate' ? 'Initial Issue Date（首次获证日期，可选）' : certificateFactLabel(model, field) }}</label>
          <div v-if="field === 'customerHeld'" class="certificate-pill-group" role="radiogroup" :aria-label="factLabels[field]">
            <button v-for="value in [true, false]" :key="String(value)" type="button" role="radio" :aria-checked="model[field] === value" :class="{ 'is-selected': model[field] === value }" :disabled="lockedFields?.includes(field)" @click="setCustomerHeld(value)"><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button>
          </div>
          <el-select v-else-if="field === 'certificateHolder'" id="creation-certificateHolder"
            :key="model.certificateType" v-model="model.certificateHolder" style="width: 100%"
            filterable allow-create default-first-option clearable remote :reserve-keyword="false"
            :disabled="lockedFields?.includes(field)" :aria-required="required(field)"
            :remote-method="searchHolders" @visible-change="onHolderVisibility"
            placeholder="搜索或输入持证主体全称，按回车添加">
            <el-option v-for="item in holders" :key="item.id" :label="item.name" :value="item.name" />
          </el-select>
          <template v-else-if="field === 'classification'">
            <select
id="creation-classification" v-model="model.classification" :disabled="lockedFields?.includes('classification')" class="form-control" required
              data-testid="registration-certificate-upload-classification">
              <option value="" disabled>请选择产品分类</option>
              <option v-if="modifying && model.classification && !classifications.includes(model.classification)" :value="model.classification" disabled>{{ model.classification }}</option>
              <option v-for="value in classifications" :key="value" :value="value">{{ value }}</option>
            </select>
            <span v-if="!modifying && model.classification && !isStandardClassification(model.certificateType, model.classification)">
              原分类为“{{ model.classification }}”，请重新选择产品分类
            </span>
          </template>
          <select v-else-if="field === 'certificateStatus'" id="creation-certificateStatus" v-model="displayedStatus" :disabled="lockedFields?.includes(field)" class="form-control">
            <option :value="undefined">按有效期自动判断</option>
            <option value="VALID" disabled>有效（由有效期自动判断）</option>
            <option value="EXPIRED" disabled>失效（由有效期自动判断）</option>
            <option v-for="option in specialStatuses" :key="option.value" :value="option.value">{{ option.label }}</option>
          </select>
          <select v-else-if="factOptions(field, model.certificateType).length" :id="`creation-${field}`" v-model="model[field]" class="form-control" :disabled="lockedFields?.includes(field)" :aria-required="required(field)">
            <option :value="undefined">请选择</option>
            <option v-if="model[field] && !factOptions(field, model.certificateType).some(option => option.value === model[field])" :value="model[field]" disabled>{{ model[field] }}（历史值）</option>
            <option v-for="option in factOptions(field, model.certificateType)" :key="String(option.value)" :value="option.value">{{ option.label }}</option>
          </select>
          <div v-else-if="field === 'registrationLink'" class="certificate-link-input">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" aria-hidden="true"><path stroke-linecap="round" stroke-linejoin="round" stroke-width="2" d="M13.828 10.172a4 4 0 00-5.656 0l-4 4a4 4 0 105.656 5.656l1.102-1.101m-.758-4.899a4 4 0 005.656 0l4-4a4 4 0 00-5.656-5.656l-1.1 1.1"/></svg>
            <input :id="`creation-${field}`" v-model="model[field]" class="form-control" :readonly="lockedFields?.includes(field)" :placeholder="placeholders[field]" maxlength="4096"/>
          </div>
          <textarea v-else-if="field === 'remark'" :id="`creation-${field}`" v-model="model[field]" class="form-control" rows="3" maxlength="1024" :readonly="lockedFields?.includes(field)" :placeholder="placeholders[field]"></textarea>
          <el-date-picker v-else-if="field.endsWith('Date')" :id="`creation-${field}`" v-model="model[field]" type="date" :disabled="lockedFields?.includes(field) || (!approved && model.certificateType === 'DOMESTIC' && field === 'expiryDate')" value-format="YYYY-MM-DD" format="YYYY-MM-DD" placeholder="请选择日期" :aria-required="required(field)"/>
          <input v-else :id="`creation-${field}`" v-model="model[field]" class="form-control" :class="{ 'font-mono': ['certificateNo', 'productCode', 'notifiedBodyCode', 'kpNumber', 'regulationCode', 'listingNumber'].includes(field) }" type="text" :readonly="lockedFields?.includes(field)" :placeholder="placeholders[field] || '请输入' + factLabels[field]" :maxlength="field === 'projectCode' || ((filing || modifying) && field === 'certificateNo') ? 128 : 4096" :aria-required="required(field)"/>
        </div>
      </div>
    </div>
    <div v-if="section === 'certificate' && model.certificateType === 'CE'" class="certificate-revisions" :data-testid="modifying ? 'modify-ce-certificates' : undefined">
      <div class="certificate-revision-heading">
        <label><span class="required-mark">*</span>证书Rev.记录</label>
        <div v-if="!revisionsLocked" class="certificate-revision-actions">
          <template v-if="dualCe">
            <button
              v-for="type in ceDualTypes" :key="type" type="button" class="certificate-add-revision"
              @click="addRevision(type)"><span aria-hidden="true">＋</span>添加 {{ ceCertificateLabel(type) }} 记录</button>
          </template>
          <button v-else type="button" class="certificate-add-revision" @click="addRevision()">
            <span aria-hidden="true">＋</span>添加Rev.记录
          </button>
        </div>
      </div>
      <div v-if="!revisionsLocked && (model.ceCertificates?.length ?? 0) > (dualCe ? 2 : 1)" class="certificate-revision-note">
        {{ dualCe ? 'EU QMS 和 EU TD 可以使用相同版本。同一类别的 Rev. 请勿重复。' : '同一张证书的 Rev. 请勿重复。' }}
      </div>
      <div ref="revisionTable" class="certificate-revision-table">
        <table>
          <thead><tr><th>证书类别</th><th>Rev.（必填）</th><th>证书编号（必填）</th><th>签发日期（可留空）</th><th v-if="canRemoveAny" class="revision-operation">操作</th></tr></thead>
          <tbody>
            <tr v-for="(row, index) in model.ceCertificates" :key="index" class="ce-certificate-row">
              <td>
                <select v-if="historicalCeRows && dualCe && !revisionsLocked" v-model="row.certificateType" class="form-control" aria-label="证书类别">
                  <option :value="undefined">请选择类别</option><option value="EU_QMS">EU QMS</option><option value="EU_TD">EU TD</option>
                </select>
                <span v-else>{{ ceCertificateLabel(row.certificateType) || 'CE 证书' }}</span>
              </td>
              <td><input v-model="row.revision" :readonly="revisionsLocked" class="form-control" placeholder="Rev.00" required :aria-label="`第${index + 1}条Rev.`"/></td>
              <td><input v-model="row.certificateNo" :readonly="revisionsLocked" class="form-control" placeholder="请输入证书编号" required maxlength="128" :aria-label="`第${index + 1}条证书编号`"/></td>
              <td><el-date-picker v-model="row.issueDate" :disabled="revisionsLocked" type="date" value-format="YYYY-MM-DD" format="YYYY-MM-DD" placeholder="请选择日期" :aria-label="`第${index + 1}条签发日期`"/></td>
              <td v-if="canRemoveAny" class="revision-operation">
                <button
                  v-if="canRemoveRevision(row)" type="button" class="certificate-delete-revision"
                  :aria-label="`删除第${index + 1}条Rev.记录`" @click="model.ceCertificates?.splice(index, 1)">删除</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>
    </div>
  </div></el-config-provider>
</template>
<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { getCertificateHolders } from '@/api/dcc/registrationCertificate'
import { initialExpiryFromEffectiveDate } from '../shared/validityDates'
import { formatBusinessDateTime } from '@/utils/businessTime'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import { ceCertificateLabel, ceDualTypes, hasCeCertificateRows, createCeClassificationSwitch, initializeCeCertificates, isDomesticRegistration, isFiling, classificationOptions, isStandardClassification, factLabels, factOptions, requiredFields, isFdaExempt, isCustomer510k, hasRevokedLetter, certificateFactLabel, clearInactiveFdaFields, type CertificateFacts } from '../shared/facts'
const model = defineModel<CertificateFacts>({ required: true })
const holders = ref<Array<{ id: number | string; name: string }>>([])
let holderSearch = 0
const searchHolders = async (keyword: string) => {
  const search = ++holderSearch
  const type = model.value.certificateType
  const rows = await getCertificateHolders(type, keyword)
  if (search === holderSearch && type === model.value.certificateType) holders.value = rows
}
const onHolderVisibility = (open: boolean) => {
  if (open) return searchHolders('')
  holderSearch++
  holders.value = []
}
watch(() => model.value.certificateType, () => onHolderVisibility(false))
const props = defineProps<{ section: 'attributes' | 'certificate' | 'supplement'; lockedFields?: string[]; approved?: boolean; modifying?: boolean; ceTableOnly?: boolean }>()
watch(() => [model.value, model.value.certificateType, model.value.classification, model.value.effectiveDate] as const,
  ([draft, , , effective]) => {
    if (props.section !== 'certificate' || props.modifying || props.approved ||
        !isDomesticRegistration(draft)) return
    draft.expiryDate = effective ? initialExpiryFromEffectiveDate(effective) : undefined
  }, { immediate: true })
type CeRow = NonNullable<CertificateFacts['ceCertificates']>[number]
const dualCe = computed(() => model.value.classification === 'Class III')
const revisionsLocked = computed(() => props.lockedFields?.includes('ceCertificates'))
const historicalCeRows = computed(() => !hasCeCertificateRows(model.value))
const revisionTable = ref<HTMLElement>()
const addRevision = async (certificateType?: CeRow['certificateType']) => {
  model.value.ceCertificates ??= []
  model.value.ceCertificates.push(certificateType ? { certificateType, revision: 'Rev.00' } : { revision: 'Rev.00' })
  await nextTick()
  const input = revisionTable.value?.querySelector<HTMLInputElement>('tbody tr:last-child input[placeholder="Rev.00"]')
  input?.focus()
  input?.select()
}
const canRemoveRevision = (row: CeRow) => {
  if (revisionsLocked.value) return false
  if (dualCe.value ? !row.certificateType : !!row.certificateType) return true
  return model.value.ceCertificates?.some(other => other !== row && (other.certificateType ?? '') === (row.certificateType ?? ''))
}
const canRemoveAny = computed(() => model.value.ceCertificates?.some(canRemoveRevision))
const filing = computed(() => isFiling(model.value))
const classifications = computed(() => classificationOptions(model.value.certificateType)
  .filter(value => !props.approved || filing.value || value !== '第一类'))
const setCustomerHeld = (value: boolean) => {
  model.value.customerHeld = value
  clearInactiveFdaFields(model.value)
}
const required = (field: string) => requiredFields(model.value).includes(field)
// 有效期当天仍有效。自动值只用于展示，不能写回原证或申请快照。
const specialStatuses = computed(() =>
  factOptions('certificateStatus', model.value.certificateType).filter(option => !['VALID', 'EXPIRED'].includes(option.value))
)
const displayedStatus = computed({
  get: () => {
    const { certificateStatus, expiryDate } = model.value
    if (certificateStatus && !['VALID', 'EXPIRED'].includes(certificateStatus)) return certificateStatus
    if (!expiryDate) return undefined
    return expiryDate < formatBusinessDateTime(Date.now()).slice(0, 10) ? 'EXPIRED' : 'VALID'
  },
  set: (value: string | undefined) => {
    if (value === undefined || specialStatuses.value.some(option => option.value === value)) {
      model.value.certificateStatus = value
    }
  }
})
const groups = computed<Array<{ title?: string; subtitle?: string; rows: string[][] }>>(() => {
  if (props.ceTableOnly) return []
  const type = model.value.certificateType
  if (filing.value) {
    if (props.section === 'attributes') return [{ rows: [['classification']] }]
    return props.section === 'certificate' ? [{ rows: [['certificateNo', 'approvalDate']] }] : []
  }
  if (props.section === 'supplement') return [{ rows: [['remark']] }]
  if (props.section === 'attributes') {
    if (type === 'DOMESTIC') return [{ rows: [['certificateHolder', 'classification']] }]
    if (type === 'CE') return [{ rows: [['tradeName'], ['classification', 'certificateHolder']] }]
    if (isFdaExempt(model.value)) return [{ rows: [['tradeName', 'classification']] }]
    const rows = [['classification', 'customerHeld']]
    if (isCustomer510k(model.value)) rows.push(['tradeName', 'customerTradeName'], ['certificateHolder'])
    else {
      rows.unshift(['tradeName'])
      if (model.value.customerHeld === true) rows.push(model.value.submissionType === 'PMA' ? ['customerName', 'certificateHolder'] : ['certificateHolder'])
    }
    return [{ rows }]
  }
  if (type === 'DOMESTIC') return [{ rows: [['certificateNo', 'approvalDate'], ['firstObtainedDate', 'effectiveDate', 'expiryDate'], ['registrationLink', 'certificateStatus']] }]
  if (type === 'CE') return [{ rows: [['notifiedBodyCode', 'approvalDate', 'expiryDate'], ['firstObtainedDate', 'registrationLink', 'certificateStatus']] }]
  const exempt = model.value.submissionType === 'EXEMPT'
  return [
    { title: '审批信息', subtitle: 'Premarket Clearance / Approval', rows: exempt ? [['submissionType', 'productCode', 'regulationCode']] : [['submissionType', 'kpNumber'], ['productCode', 'regulationCode'], ['approvalDate', 'approvalLetterStatus', ...(hasRevokedLetter(model.value) ? ['approvalLetterRevocationDate'] : [])]] },
    { title: '列名与工厂登记', subtitle: 'Device Listing & Establishment Registration', rows: [['listingNumber', 'listingDate', 'factoryRegistrationStatus']] },
    { rows: [['registrationLink']] }
  ]
})
const placeholders = computed<Record<string, string>>(() => ({
  certificateNo: filing.value ? '请输入备案编号' : '例如：国械注准2026XXXXXXX', productNameEn: model.value.certificateType === 'FDA' ? '请输入 Device Name (English)' : '请输入产品英文名称', productCode: model.value.certificateType === 'FDA' ? '例如：DQX / LOX' : '请输入产品代码', tradeName: isCustomer510k(model.value) ? '请输入内部商品名（选填）' : '请输入 Trade Name / 商品名',
  kpNumber: '例如：K253418 / P240012', regulationCode: '例如：21 CFR 870.1330', listingNumber: '例如：D498215',
  registrationLink: model.value.certificateType === 'CE' ? 'https:// 请输入 EUDAMED 或公告机构验证链接' : model.value.certificateType === 'FDA' ? 'https:// 请输入 FDA CDRH 数据库检索链接' : 'https:// 请输入官方数据库查询链接',
  remark: model.value.certificateType === 'CE' ? '可填写 MDD 转 MDR 过渡期说明、欧代信息或其他备注...' : model.value.certificateType === 'FDA' ? '可填写美代信息、UDI-DI 登记说明或其他备注...' : '可填写变更说明、适用规格补充或其他备注信息...'
}))
if (props.section === 'certificate') {
  watch(() => [model.value, model.value.submissionType, model.value.approvalLetterStatus] as const,
    ([facts, type], [previous, previousType]) => {
      // Replacing the model hydrates a saved form. Only a user changing this instance clears inactive fields.
      if (facts !== previous || facts.certificateType !== 'FDA') return
      if (type !== previousType && previousType && type !== 'EXEMPT') {
        delete facts.kpNumber
        delete facts.approvalDate
        delete facts.approvalLetterStatus
      }
      clearInactiveFdaFields(facts)
    })
}
if (props.section === 'certificate' && !props.modifying) {
  let switchCategory = createCeClassificationSwitch()
  watch(() => [model.value, model.value.classification] as const, ([facts], previous) => {
    if (!previous || facts !== previous[0]) {
      switchCategory = createCeClassificationSwitch()
      if (facts.certificateType === 'CE' && !facts.ceCertificates?.length) initializeCeCertificates(facts)
    } else if (facts.certificateType === 'CE') {
      switchCategory(facts, previous[1])
    }
  }, { immediate: true })
}
</script>
