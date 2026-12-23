<template>
  <ChangeFormFrame
    v-model="visible" data-testid="registration-certificate-modify-dialog"
    :title="requestId ? '修改驳回重提' : filing ? '修改备案凭证' : '修改注册证'"
    :certificate-type="certificateType" :ready="!!detail && !loading" :loading="loading" :saving="saving"
  >
    <template #version>
      <span v-if="detail" class="certificate-section-subtitle">第 {{ detail.versionNo }} 版 · 快照 {{ detail.snapshotRevision }}</span>
    </template>
    <el-form v-if="detail && !loading" label-position="top" :disabled="saving" novalidate @submit.prevent>
      <section class="certificate-section">
        <div class="certificate-section-heading">
          <div><span class="certificate-section-mark"></span><h2>产品与归属</h2></div>
          <div>
            <span v-if="catalogProductCode" class="current-code">当前行产品编码 · {{ catalogProductCode }}</span>
            <span class="certificate-ownership-badge">{{ ownProduct == null ? '待补全产品归属' : ownProduct ? '瑛泰产品' : '其他产品' }}</span>
          </div>
        </div>
        <div class="certificate-field-grid columns-3 assignment">
          <div class="field-wrap">
            <label for="modify-owner"><span class="required-mark">*</span>产品归属</label>
            <select id="modify-owner" v-model="ownProduct" class="form-control" aria-label="产品归属" :disabled="!canChange || saving">
              <option :value="true">瑛泰产品</option><option :value="false">其他产品</option>
            </select>
          </div>
          <el-form-item label="数据所属公司" required class="field-wrap">
            <el-select v-model="companyId" :disabled="!canChange" filterable remote :remote-method="searchCompanies">
              <el-option v-for="item in companies" :key="item.id" :value="String(item.id)" :label="item.name" />
            </el-select>
          </el-form-item>
          <el-form-item label="系统项目代码" required :error="projectError" class="field-wrap">
            <span v-if="!canChange">{{ detail.projectCode || '未填写，请联系有修改权限的人员补选' }}</span>
            <el-select
              v-else id="modify-system-project" ref="projectSelect" v-model="projectIds"
              clearable multiple filterable remote :remote-method="searchProjects" :loading="resolving"
            >
              <el-option
                v-for="item in projects" :key="item.id" :value="String(item.id)"
                :label="[item.projectCode, item.projectName].filter(Boolean).join(' - ')"
              />
            </el-select>
          </el-form-item>
          <el-form-item v-if="!filing && !ownProduct && before.projectCode" label="实际项目代码" class="field-wrap">
            <el-input v-model="projectCode" :readonly="!canChange" maxlength="128" />
          </el-form-item>
        </div>
        <div class="certificate-product-readout" :class="{ 'is-external': !ownProduct }">
          <div v-if="certificateType !== 'DOMESTIC'" class="certificate-product-name">
            <label for="modify-product-name-en"><span v-if="certificateType === 'CE'" class="required-mark">*</span>产品英文名称</label>
            <input id="modify-product-name-en" v-model="factsChanges.productNameEn" class="form-control" maxlength="4096" placeholder="请输入产品英文名称" :readonly="!canChange" :aria-required="certificateType === 'CE'" />
          </div>
          <div class="certificate-product-name">
            <label for="modify-product-name"><span class="required-mark">*</span>{{ snapshotFieldLabel('productName') }}</label>
            <input id="modify-product-name" v-model="snapshotChanges.productName" class="form-control" :placeholder="'请输入' + snapshotFieldLabel('productName')" maxlength="255" :readonly="!canChange" />
          </div>
        </div>
      </section>
      <section class="certificate-section">
        <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ filing ? '产品分类与生产方式' : '主体与产品属性' }}</h2></div></div>
        <CreationFactsFields v-model="factsChanges" section="attributes" approved modifying :locked-fields="lockedFields" />
        <div v-if="certificateType !== 'FDA'" class="certificate-field-grid columns-2 certificate-production-row">
          <div v-for="key in ['entrustedProduction', 'selfProduction']" :key="key" class="field-wrap">
            <label><span class="required-mark">*</span>{{ snapshotFieldLabel(key) }}</label>
            <div class="certificate-pill-group" role="radiogroup" :aria-label="snapshotFieldLabel(key)">
              <button
                v-for="value in [true, false]" :key="String(value)" type="button" role="radio"
                :aria-checked="snapshotChanges[key] === value" :class="{ 'is-selected': snapshotChanges[key] === value }"
                :disabled="!canChange || saving" @click="snapshotChanges[key] = value"
              ><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button>
            </div>
          </div>
        </div>
        <div v-if="certificateType !== 'FDA' && snapshotChanges.entrustedProduction" class="field-wrap certificate-entrusted-enterprise">
          <label><span class="required-mark">*</span>受托企业名称</label>
          <el-input v-if="certificateType === 'CE'" v-model="enterpriseNames" :readonly="!canChange" type="textarea" placeholder="每行一个受托企业" @input="updateEnterprises" />
          <el-select v-else v-model="enterpriseIds" :disabled="!canChange" multiple filterable remote :remote-method="searchEnterprises" @change="updateEnterprises">
            <el-option v-for="e in enterprises" :key="e.id" :label="e.name" :value="String(e.id)" />
          </el-select>
        </div>
      </section>
      <section class="certificate-section">
        <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ filing ? '备案凭证信息' : certificateType === 'FDA' ? 'FDA 法规审批与登记信息' : '证件核心信息' }}</h2></div></div>
        <CreationFactsFields v-model="factsChanges" section="certificate" approved modifying :locked-fields="lockedFields" />
        <div v-if="certificateType === 'CE' && beforeFacts.effectiveDate" class="field-wrap mt-12px">
          <label for="modify-ce-effective">生效日期（原记录）</label>
          <input id="modify-ce-effective" class="form-control" readonly :value="beforeFacts.effectiveDate" />
        </div>
      </section>
      <ModifyMaterials
        v-if="!filing" :can-renew="canRenew" :can-change="canChange"
        :facts="targetFacts" :original="beforeFacts" :version-change="versionChange" :new-k-number="newKNumber" :files="approvedFiles" v-model="materialChanges"
      />
      <section v-if="!filing" class="certificate-section">
        <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>补充信息</h2></div></div>
        <div v-if="certificateType === 'DOMESTIC' && beforeFacts.tradeName" class="field-wrap mb-16px">
          <label for="modify-trade">商品名（原记录）</label>
          <input id="modify-trade" class="form-control" readonly :value="beforeFacts.tradeName" />
        </div>
        <div v-if="certificateType === 'CE' && detail.modelSpecification" class="field-wrap mb-16px">
          <label for="modify-original-model">型号规格文字（原记录）</label>
          <textarea id="modify-original-model" class="form-control" readonly :value="detail.modelSpecification"></textarea>
        </div>
        <div v-if="certificateType === 'CE'" class="field-wrap mb-16px" data-testid="modify-ce-models">
          <label>型号规格</label>
          <div v-for="(_, index) in factsChanges.modelSpecifications" :key="index" class="flex gap-8px mb-8px">
            <el-input v-model="factsChanges.modelSpecifications![index]" aria-label="型号规格" :readonly="!canChange" placeholder="填写一种型号规格" />
            <el-button v-if="canChange" type="danger" text @click="factsChanges.modelSpecifications?.splice(index, 1)">删除</el-button>
          </div>
          <el-button v-if="canChange" @click="factsChanges.modelSpecifications?.push('')">添加型号规格</el-button>
          <span v-else-if="!factsChanges.modelSpecifications?.length">未填写</span>
        </div>
        <div class="certificate-field-grid columns-2">
          <div v-for="item in supplementFields" :key="item" class="field-wrap">
            <label :for="'modify-' + item">{{ snapshotFieldLabel(item) }}</label>
            <textarea
              :id="'modify-' + item" v-model="snapshotChanges[item]" class="form-control"
              :readonly="!canChange" rows="2" maxlength="4096"
            ></textarea>
          </div>
        </div>
        <CreationFactsFields v-model="factsChanges" class="mt-16px" section="supplement" approved modifying :locked-fields="lockedFields" />
      </section>
      <section class="certificate-section">
        <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>本次变更补充信息</h2></div></div>
        <div class="certificate-field-grid columns-2">
          <div v-if="!filing && certificateType !== 'FDA' && !renewing && hasFiles" class="field-wrap">
            <label for="modify-batch-approval"><span class="required-mark">*</span>本次批件批准日期</label>
            <el-date-picker id="modify-batch-approval" v-model="batchApproval" value-format="YYYY-MM-DD" />
          </div>
          <template v-if="!filing">
            <div v-for="field in ['changeDescription','otherContentDescription']" :key="field" class="field-wrap">
              <label :for="'modify-' + field">{{ field === 'changeDescription' ? '变更描述' : '其他变更说明' }}</label>
              <textarea :id="'modify-' + field" v-model="factsChanges[field]" :readonly="!canChange" class="form-control" rows="3" maxlength="4096"></textarea>
            </div>
          </template>
        </div>
        <template v-if="renewing && certificateType === 'DOMESTIC'">
          <el-alert title="未选作废的有效批件随新证沿用，原文件保留在历史版本中。" type="info" :closable="false" />
          <el-checkbox v-model="voidOriginal">作废原注册证</el-checkbox>
          <el-checkbox-group v-model="voidIds">
            <el-checkbox v-for="item in decisions" :key="item.id" :value="item.id">作废{{ item.label }}</el-checkbox>
          </el-checkbox-group>
        </template>
        <el-form-item v-if="!versionChange" label="修改原因" required class="field-wrap mt-12px">
          <el-input v-model="reason" type="textarea" maxlength="1024" show-word-limit />
        </el-form-item>
        <AttributeComparison :before="before" :after="after" :facts="beforeFacts" :submission="displayedComparison" />
      </section>
    </el-form>
    <template #footer>
      <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-12px" />
      <div class="certificate-footer">
        <span class="certificate-footer-hint">提交后由注册部经理审批，审批通过后生效。</span>
        <div class="certificate-footer-actions">
          <button type="button" class="certificate-button" :disabled="saving" @click="visible = false">取消</button>
          <button type="button" class="certificate-button is-primary" :disabled="saving || loading || resolving || !detail" @click="submit">{{ saving ? '正在提交...' : '提交经理审批' }}</button>
        </div>
      </div>
    </template>
  </ChangeFormFrame>
</template>
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { getRegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { checkPermi, checkRole } from '@/utils/permission'
import { approvedFdaFiles, clearInactiveFdaFields } from '../change/fdaChange'
import ChangeFormFrame from '../change/ChangeFormFrame.vue'
import CreationFactsFields from '../upload/CreationFactsFields.vue'
import ModifyMaterials from './ModifyMaterials.vue'
import { changePayload, type MaterialChanges } from './modifyMaterials'
import { buildRenewalPayload, loadRenewalDecisions } from './renewalPayload'
import { is510k, validateChangeFacts } from '../shared/facts'
import {
  getUploadEntrustedEnterprises,
  getRegistrationCertificateEvidence,
  submitRegistrationCertificateChange,
  submitRegistrationCertificateRenewal,
  getRegistrationCertificateDetail,
  getMyRegistrationCertificateUpload,
  getAttributeCompanies,
  getAttributeProjects,
  submitCertificateAttributes,
  type DccRegistrationCertificateDetailVO
} from '@/api/dcc/registrationCertificate'
import {
  type CertificateFacts,
  emptyFacts,
  isFiling,
  createCeClassificationSwitch,
  validateCeFields,
  validateFacts,
  validateCustomerHolder,
  fieldsFor,
  parseFacts
} from '../shared/facts'
import { systemProjectIds } from '../shared/systemProjects'
import { createSubmissionKey } from '../shared/submissionKey'
import AttributeComparison from './AttributeComparison.vue'
const projectSelect = ref<{ focus: () => void }>()
const projectError = ref('')
const equalValue = (a: unknown, b: unknown) =>
  JSON.stringify(a ?? null) === JSON.stringify(b ?? null)
const props = defineProps<{
  modelValue: boolean
  certificateId?: number | string
  versionId?: number | string
  catalogProductCode?: string
  requestId?: number | string
}>()
const emit = defineEmits<{ 'update:modelValue': [boolean]; saved: [] }>()
const visible = computed({
  get: () => props.modelValue,
  set: (value) => emit('update:modelValue', value)
})
const loading = ref(false),
  saving = ref(false),
  resolving = ref(false),
  error = ref('')
const detail = ref<DccRegistrationCertificateDetailVO>(),
  companyId = ref(''),
  ownProduct = ref(true),
  projectIds = ref<string[]>([]),
  projectCode = ref(''),
  reason = ref('')
const companies = ref<any[]>([]),
  projects = ref<any[]>([]),
  before = ref<any>()
const certificateType = ref<'DOMESTIC' | 'CE' | 'FDA'>('DOMESTIC'),
  beforeFacts = ref<CertificateFacts>(emptyFacts()),
  factsChanges = ref<CertificateFacts>(emptyFacts())
let switchCeCategory = createCeClassificationSwitch()
watch(() => [factsChanges.value, factsChanges.value.classification] as const, ([draft], [previous, category]) => {
  if (draft !== previous) switchCeCategory = createCeClassificationSwitch()
  else if (draft.certificateType === 'CE') switchCeCategory(draft as CertificateFacts, category)
})
const snapshotChanges = ref<Record<string, any>>({})
const snapshotFieldOptions = [
  { key: 'productName', label: '产品中文名称' },
  { key: 'registrantName', label: '注册人名称' },
  { key: 'modelSpecification', label: '型号规格' },
  { key: 'structureComposition', label: '结构组成' },
  { key: 'intendedUse', label: '适用范围 / 预期用途' },
  { key: 'technicalRequirements', label: '产品技术要求' },
  { key: 'residenceAddress', label: '住所 / 持证人地址' },
  { key: 'productionAddress', label: '生产地址' },
  { key: 'entrustedProduction', label: '是否委托生产', types: ['DOMESTIC', 'CE'] },
  { key: 'selfProduction', label: '是否自行生产', types: ['DOMESTIC', 'CE'] },
  { key: 'entrustedEnterprisesJson', label: '受托企业信息', types: ['DOMESTIC', 'CE'] }
]
const snapshotFieldLabel = (key: string) => {
  if (key === 'productName' && certificateType.value !== 'DOMESTIC') return '产品名称备注'
  if (key === 'registrantName' && certificateType.value === 'CE') return '持证人名称'
  if (key === 'residenceAddress') return certificateType.value === 'CE' ? '持证人地址' : '住所'
  if (key === 'intendedUse') return certificateType.value === 'CE' ? '预期用途' : '适用范围'
  return snapshotFieldOptions.find((item) => item.key === key)?.label ?? key
}
const filing = computed(() => isFiling(beforeFacts.value))
const supplementFields = computed(() => certificateType.value === 'FDA' || filing.value ? [] :
  snapshotFieldOptions.filter(({key, types}) => !types && key !== 'productName' &&
    !(key === 'modelSpecification' && certificateType.value === 'CE')).map(({key}) => key))
const canChange =
  checkPermi(['dcc:registration-certificate:change:submit']) ||
  checkRole(['dcc_registration_certificate_upload'])
const canRenew = computed(
  () =>
    !filing.value &&
    certificateType.value !== 'FDA' &&
    (checkPermi(['dcc:registration-certificate:renewal:upload']) ||
      checkRole(['dcc_registration_certificate_upload']))
)
const materialChanges = ref<MaterialChanges>({})
const approvedFiles = ref<Array<{ id: string | number; originalName: string; fileKind: string }>>(
  []
)
const batchApproval = ref(''),
  voidOriginal = ref(false),
  voidIds = ref<string[]>([])
const decisions = ref<Array<{ id: string; label: string }>>([])
const renewing = computed(() => !!materialChanges.value.renewalFile?.length)
const hasFiles = computed(() => Object.values(materialChanges.value).some((list) => list.length))
const enterprises = ref<Array<{ id: string | number; name: string }>>([]),
  enterpriseNames = ref(''),
  enterpriseIds = ref<string[]>([])
const searchEnterprises = async (keyword = '') => {
  const rows = await getUploadEntrustedEnterprises({ keyword })
  enterprises.value = [
    ...new Map([...enterprises.value, ...rows].map((row) => [String(row.id), row])).values()
  ]
}
const updateEnterprises = () => {
  const rows =
    certificateType.value === 'CE'
      ? enterpriseNames.value
          .split(/\r?\n/)
          .map((s) => s.trim())
          .filter(Boolean)
          .map((enterpriseName) => ({ enterpriseName }))
      : enterpriseIds.value.map((id) => ({
          enterpriseId: id,
          enterpriseName: enterprises.value.find((row) => String(row.id) === id)?.name
        }))
  snapshotChanges.value.entrustedEnterprisesJson = JSON.stringify(rows)
}
const selectedSnapshotFields = computed(() =>
  snapshotFieldOptions
    .filter(({ key, types }) => {
      if (!canChange) return false
      if (key === 'productName') return true
      if (certificateType.value === 'FDA') return false
      if (key === 'entrustedEnterprisesJson' && !snapshotChanges.value.entrustedProduction)
        return false
      if (filing.value) return !!types
      if (certificateType.value === 'CE' && key === 'modelSpecification') return false
      return !types || types.includes(certificateType.value)
    })
    .map((x) => x.key)
)
const selectedFactFields = computed(() => {
  if (filing.value) return ['certificateNo', 'approvalDate']
  const fields = fieldsFor(certificateType.value)
  if (certificateType.value === 'CE') fields.push('ceCertificates', 'modelSpecifications')
  if (factsChanges.value.customerHeld && certificateType.value === 'FDA')
    fields.push('customerName')
  return fields.filter((field) => {
    if (
      !canChange &&
      ![
        'classification',
        'certificateNo',
        'ceCertificates',
        'approvalDate',
        'effectiveDate',
        'expiryDate'
      ].includes(field)
    )
      return false
    if (certificateType.value !== 'FDA') return true
    if (field === 'certificateHolder') return factsChanges.value.customerHeld === true
    return (
      factsChanges.value.submissionType !== 'EXEMPT' ||
      !['kpNumber', 'approvalDate', 'approvalLetterStatus'].includes(field)
    )
  })
})
const lockedFields = computed(() =>
  fieldsFor(certificateType.value).filter((key) => !selectedFactFields.value.includes(key) ||
    (key === 'certificateStatus' && ['VALID', 'EXPIRED'].includes(beforeFacts.value.certificateStatus ?? '')))
)
const factChanged = (key: string) =>
  !equalValue(
    factsChanges.value[key],
    beforeFacts.value[key] ?? (['ceCertificates', 'modelSpecifications'].includes(key) ? [] : null)
  )
const snapshotChanged = (key: string) =>
  !equalValue(snapshotChanges.value[key], (detail.value as any)?.[key])
const comparison = computed(() => ({
  snapshotBefore: detail.value,
  input: {
    factsChanges: Object.fromEntries(selectedFactFields.value.filter(factChanged)
      .map((key) => [key, factsChanges.value[key] ?? null])),
    snapshotChanges: Object.fromEntries(selectedSnapshotFields.value.filter(snapshotChanged)
      .map((key) => [key, snapshotChanges.value[key] ?? '']))
  }
}))
const targetFacts = computed<CertificateFacts>(() => {
  const target = {
    ...beforeFacts.value,
    ownProduct: ownProduct.value,
    ...Object.fromEntries(selectedFactFields.value.filter(factChanged)
      .map((key) => [key, factsChanges.value[key]]))
  }
  if (target.certificateType === 'FDA') clearInactiveFdaFields(target)
  return target
})
const displayedComparison = computed(() => {
  const draft = comparison.value
  if (certificateType.value !== 'FDA') return draft
  const changes = { ...draft.input.factsChanges }
  const cleared = [
    ...(factChanged('submissionType') && targetFacts.value.submissionType === 'EXEMPT'
      ? ['kpNumber', 'approvalDate', 'approvalLetterStatus'] : []),
    ...(factChanged('customerHeld') && targetFacts.value.customerHeld === false
      ? ['customerName', 'certificateHolder'] : [])
  ]
  for (const key of cleared) if (beforeFacts.value[key] != null) changes[key] = null
  return { ...draft, input: { ...draft.input, factsChanges: changes } }
})
const newKNumber = computed(() => is510k(targetFacts.value) &&
  (!is510k(beforeFacts.value) || targetFacts.value.kpNumber !== beforeFacts.value.kpNumber))
const sameIds = (a: Array<string | number>, b: Array<string | number>) =>
  equalValue(a.map(String).sort(), b.map(String).sort())
const productionChanged = computed(() =>
  ['entrustedProduction', 'selfProduction', 'entrustedEnterprisesJson'].some(
    (key) => selectedSnapshotFields.value.includes(key) && snapshotChanged(key)
  )
)
const versionChange = computed(
  () =>
    hasFiles.value ||
    productionChanged.value ||
    (certificateType.value === 'FDA' && ['kpNumber', 'submissionType'].some(key => selectedFactFields.value.includes(key) && factChanged(key)))
)
watch(
  () => [factsChanges.value.kpNumber, factsChanges.value.submissionType],
  () => {
    if (!loading.value && certificateType.value === 'FDA') materialChanges.value = {}
  }
)
const submissionKey = createSubmissionKey('DCC-REG-CERT-MODIFY')
const after = computed(() => ({
  ownerCompanyName: companies.value.find((c) => String(c.id) === companyId.value)?.name,
  ownProduct: ownProduct.value,
  projectCodeIds: projectIds.value,
  projectCode: filing.value || ownProduct.value ? before.value?.projectCode : projectCode.value,
  products: before.value?.products,
  projectLabels: projects.value
    .filter((p) => projectIds.value.includes(String(p.id)))
    .map((p) => p.projectCode)
    .join('、')
}))
const searchCompanies = async (keyword = '') => {
  try {
    const rows = await getAttributeCompanies(keyword)
    companies.value = [
      ...new Map(
        [...companies.value.filter((c) => String(c.id) === companyId.value), ...rows].map((c) => [
          String(c.id),
          c
        ])
      ).values()
    ]
  } catch (e) {
    error.value = String(e)
  }
}
let generation = 0
let projectSearch = 0
const searchProjects = async (keyword = '', revalidate = false) => {
  const run = ++projectSearch
  resolving.value = true
  try {
    const rows = await getAttributeProjects({ keyword })
    if (run !== projectSearch) return
    const selected = projects.value.filter(row => projectIds.value.includes(String(row.id)))
    projects.value = [...new Map([...(revalidate ? [] : selected), ...rows].map(p => [String(p.id),p])).values()]
    if (revalidate) {
      const valid = new Set(rows.map(row => String(row.id)))
      const keep = projectIds.value.filter(id => valid.has(id))
      if (keep.length !== projectIds.value.length) {
        projectIds.value = keep
        projectError.value = '原项目已失效或无权选择，请重新选择系统项目代码'
      }
    }
  } catch (e) {
    if (run === projectSearch) {
      error.value = e instanceof Error ? e.message : String(e)
      if (revalidate) projectError.value = '系统项目代码核验失败，请重新选择'
    }
  } finally {
    if (run === projectSearch) resolving.value = false
  }
}
watch(projectIds, () => {
  projectError.value = ''
  if(error.value === '请选择系统项目代码') error.value = ''
}, { flush: 'sync' })
watch(companyId, () => {
  if (!loading.value && canChange && visible.value) void searchProjects('', true)
})
watch(
  () => props.modelValue,
  async (show) => {
    const run = ++generation
    ++projectSearch
    resolving.value = false
    projectError.value = ''
    if (!show) return
    loading.value = true
    error.value = ''
    detail.value = undefined
    submissionKey.clear()
    reason.value = ''
    try {
      const source = props.requestId
        ? await getMyRegistrationCertificateUpload(props.requestId)
        : undefined
      const frozen = source ? JSON.parse(source.request.detailJson) : undefined
      if (
        source &&
        (source.request.status !== 'REJECTED' ||
          frozen.operation !== 'MODIFY_CERTIFICATE_ATTRIBUTES')
      )
        throw new Error('该申请不能重提')
      const id = source?.request.certificateId ?? props.certificateId
      if (!id) throw new Error('未选择注册证')
      const current = await getRegistrationCertificateDetail(id, props.versionId)
      if (run !== generation) return
      if (current.status !== 'CURRENT' || current.hasPendingChange || current.hasPendingRenewal)
        throw new Error('仅可修改没有待审批或待生效事项的现行注册证')
      if (props.versionId != null && String(current.versionId) !== String(props.versionId))
        throw new Error('注册证版本已变化，请刷新列表')
      const facts = parseFacts(current.factsJson)
      certificateType.value = facts.certificateType
      beforeFacts.value = { ...facts }
      materialChanges.value = {}
      approvedFiles.value = []
      batchApproval.value = ''
      voidOriginal.value = false
      voidIds.value = []
      decisions.value = []
      if (!isFiling(facts)) {
        const files = facts.certificateType === 'FDA'
          ? approvedFdaFiles(await getRegistrationArchive(id, current.versionId), current, facts)
          : (await getRegistrationCertificateEvidence(id, current.versionId)).files
        if (run !== generation) return
        approvedFiles.value = files
        if (facts.certificateType === 'DOMESTIC' && canRenew.value)
          decisions.value = await loadRenewalDecisions(current)
      }
      if (run !== generation) return
      const savedChanges = frozen?.input?.factsChanges ?? {}
      factsChanges.value = JSON.parse(JSON.stringify({ ...facts, ...savedChanges }))
      if (certificateType.value === 'CE') {
        factsChanges.value.ceCertificates ??= []
        factsChanges.value.modelSpecifications ??= []
      }
      snapshotChanges.value = { ...current, ...frozen?.input?.snapshotChanges }
      const names = JSON.parse(snapshotChanges.value.entrustedEnterprisesJson || '[]')
      enterprises.value = names
        .filter((e: any) => e.enterpriseId != null)
        .map((e: any) => ({ id: e.enterpriseId, name: e.enterpriseName }))
      enterpriseIds.value = enterprises.value.map((e) => String(e.id))
      enterpriseNames.value = names.map((e: any) => e.enterpriseName).join('\n')
      const originalProducts = facts.projectProducts ?? (facts.projectProduct ? [facts.projectProduct] : [])
      const originalProjects = systemProjectIds(facts, current.projectCodeId)
      before.value = {
        ownerCompanyName: current.ownerCompanyName,
        ownProduct: facts.ownProduct,
        projectCodeIds: originalProjects,
        projectCode: facts.projectCode,
        products: originalProducts
      }
      companyId.value = String(frozen?.input.ownerCompanyId ?? current.ownerCompanyId)
      ownProduct.value = frozen?.input.ownProduct ?? facts.ownProduct
      projectIds.value = (frozen?.input.projectCodeIds ?? originalProjects).map(String)
      projectCode.value = frozen?.input.projectCode ?? facts.projectCode ?? ''
      reason.value = frozen?.input.reason ?? ''
      companies.value = [{ id: current.ownerCompanyId, name: current.ownerCompanyName }]
      projects.value = []
      if (canChange) {
        await searchCompanies()
        if (run !== generation) return
        await searchProjects('', true)
        if (run !== generation) return
        before.value.projectLabels = current.projectCode || projects.value
          .filter(p => originalProjects.includes(String(p.id)))
          .map(p => p.projectCode)
          .join('、')
      }
      if (run === generation) detail.value = current
    } catch (e) {
      if (run === generation) error.value = e instanceof Error ? e.message : String(e)
    } finally {
      if (run === generation) loading.value = false
    }
  }
)
const submit = async () => {
  if (!detail.value || saving.value || loading.value || resolving.value) return
  error.value = ''
  try {
    if (!companyId.value) throw new Error('请选择数据所属公司')
    if (!projectIds.value.length || projectIds.value.some(id => !id?.trim()) || projectError.value) {
      if (!projectIds.value.length || projectIds.value.some(id => !id?.trim())) projectError.value = '请选择系统项目代码'
      document.getElementById('modify-system-project')?.scrollIntoView({block:'center'})
      projectSelect.value?.focus()
      throw new Error(projectError.value)
    }
    const current = detail.value
    const original = beforeFacts.value as CertificateFacts
    const next = targetFacts.value
    const assignmentChanged =
      String(current.ownerCompanyId) !== companyId.value ||
      ownProduct.value !== before.value.ownProduct ||
      !sameIds(before.value.projectCodeIds, projectIds.value) ||
      (!filing.value && !ownProduct.value && (before.value.projectCode ?? '') !== projectCode.value.trim())
    const factsPayload = { ...comparison.value.input.factsChanges }
    const snapshotPayload = comparison.value.input.snapshotChanges
    if ('productName' in snapshotPayload && !snapshotPayload.productName.trim())
      throw new Error('请填写' + snapshotFieldLabel('productName'))
    if (
      !assignmentChanged &&
      !Object.keys(factsPayload).length &&
      !Object.keys(snapshotPayload).length &&
      !hasFiles.value
    )
      throw new Error('没有实际变化，无需提交')
    if (
      productionChanged.value &&
      snapshotChanges.value.entrustedProduction &&
      !JSON.parse(snapshotChanges.value.entrustedEnterprisesJson || '[]').length
    )
      throw new Error('委托生产为是时必须填写受托企业')
    if (versionChange.value && (assignmentChanged || props.requestId))
      throw new Error('归属或项目变动、驳回重提与本次材料使用不同审批单，请先单独提交并完成审批')
    saving.value = true
    if (renewing.value) {
      if (!canRenew.value || Object.keys(snapshotPayload).length)
        throw new Error('新证审批无法同时更改原录入信息，未提交')
      const data = buildRenewalPayload(
        current,
        original,
        next,
        materialChanges.value,
        voidOriginal.value,
        voidIds.value
      )
      await submitRegistrationCertificateRenewal(current.certificateId, data, submissionKey.get())
    } else if (versionChange.value) {
      if (!canChange) throw new Error('没有变更权限')
      const changes = materialChanges.value
      validateChangeFacts(
        next,
        original,
        ['fdaSummaryFiles', 'fdaIndicationsFiles', 'fdaLabelingFiles', 'fdaOtherFiles'].some(
          (key) => !!changes[key]?.length
        )
      )
      const data = changePayload(
        original,
        next,
        !!Object.keys(factsPayload).length,
        snapshotPayload,
        current,
        changes,
        batchApproval.value
      )
      await submitRegistrationCertificateChange(current.certificateId, data, submissionKey.get())
    } else {
      if (!canChange) throw new Error('没有修改权限')
      if (!reason.value.trim()) throw new Error('请填写修改原因')
      if (!filing.value && ['effectiveDate', 'expiryDate'].some(factChanged))
        throw new Error('仅凭有效期变化无法区分日期纠错和延续，缺少新证原件或批件，未提交')
      if (certificateType.value === 'FDA') validateCustomerHolder(next)
      validateCeFields(next, original)
      if (filing.value || 'ceCertificates' in factsPayload || 'modelSpecifications' in factsPayload) {
        validateFacts(next)
        if ('modelSpecifications' in factsPayload) factsPayload.modelSpecifications = next.modelSpecifications
      }
      await submitCertificateAttributes(
        current.certificateId,
        {
          expectedRowVersion: current.rowVersion,
          ownerCompanyId: companyId.value,
          ownProduct: ownProduct.value,
          projectCodeIds: projectIds.value,
          projectCode: !filing.value && !ownProduct.value ? projectCode.value.trim() : before.value.projectCode,
          reason: reason.value.trim(),
          sourceRequestId: props.requestId,
          factsChanges: factsPayload,
          snapshotChanges: snapshotPayload
        },
        submissionKey.get()
      )
    }
    submissionKey.clear()
    useMessage().success('已提交注册部经理审批')
    visible.value = false
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    saving.value = false
  }
}
</script>
<style scoped>
.current-code {
  font-size: 12px;
  color: #475569;
  overflow-wrap: anywhere;
}
.assignment :deep(.el-form-item) {
  margin-bottom: 0;
}
.assignment :deep(.el-form-item.is-error) {
  margin-bottom: 16px;
}
</style>
