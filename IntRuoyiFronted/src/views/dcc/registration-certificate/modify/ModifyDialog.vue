<template>
  <ChangeFormFrame
    :embedded="embedded"
    v-model="visible" data-testid="registration-certificate-modify-dialog"
    :title="requestId ? '修改驳回重提' : filing ? '修改备案凭证' : '修改注册证'"
    :certificate-type="certificateType" :ready="!!detail && !loading" :loading="loading" :saving="saving"
  >
    <el-form v-if="detail && !loading" label-position="top" :disabled="saving" novalidate @submit.prevent>
      <section class="certificate-section">
        <div class="certificate-section-heading">
          <div><span class="certificate-section-mark"></span><h2>产品与归属</h2></div>
          <div>
            <span v-if="catalogProductCode" class="current-code">当前行产品编码 · {{ catalogProductCode }}</span>
            <span class="certificate-ownership-badge">{{ productOwnershipLabel(factsChanges) }}</span>
          </div>
        </div>
        <div class="certificate-field-grid columns-3 assignment">
          <div class="field-wrap">
            <label for="modify-owner"><span class="required-mark">*</span>产品归属</label>
            <ProductCompanySelect id="modify-owner" :facts="factsChanges" :disabled="!canChange || saving"
              :load="getAttributeCompanies" @change="selectProductCompany" />
          </div>
          <el-form-item label="数据所属公司" required class="field-wrap">
            <el-select v-model="companyId" :disabled="!canChange" filterable remote :remote-method="searchCompanies">
              <el-option v-for="item in companies" :key="item.id" :value="String(item.id)" :label="item.name" />
            </el-select>
          </el-form-item>
          <el-form-item label="系统项目代码" :error="projectError" class="field-wrap">
            <span v-if="!canChange">{{ detail.projectCode || '未填写' }}</span>
            <el-select
              v-else id="modify-system-project" ref="projectSelect" v-model="projectIds"
              placeholder="选填，可清空" clearable multiple filterable remote :remote-method="searchProjects" :loading="resolving"
            >
              <el-option
                v-for="item in projects" :key="item.id" :value="String(item.id)"
                :label="[item.projectCode, item.projectName].filter(Boolean).join(' - ')"
              />
            </el-select>
          </el-form-item>
          <el-form-item v-if="!filing && !ownProduct" label="实际项目代码" class="field-wrap">
            <el-input v-model="projectCode" :readonly="!canChange" maxlength="128" />
          </el-form-item>
        </div>
        <div class="certificate-product-readout" :class="{ 'is-external': !ownProduct }">
          <div v-if="certificateType !== 'DOMESTIC'" class="certificate-product-name">
            <label for="modify-product-name-en"><span v-if="requiresEnglishName(factsChanges)" class="required-mark">*</span>产品英文名称</label>
            <input id="modify-product-name-en" v-model="factsChanges.productNameEn" class="form-control" maxlength="4096" placeholder="请输入产品英文名称" :readonly="!canChange" :aria-required="requiresEnglishName(factsChanges)" />
          </div>
          <div class="certificate-product-name">
            <label for="modify-product-name"><span v-if="certificateType === 'DOMESTIC'" class="required-mark">*</span>{{ snapshotFieldLabel('productName') }}</label>
            <input id="modify-product-name" v-model="snapshotChanges.productName" class="form-control" :placeholder="'请输入' + snapshotFieldLabel('productName')" maxlength="255" :readonly="!canChange" />
          </div>
        </div>
      </section>
      <section class="certificate-section">
        <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ filing ? '产品分类与生产方式' : '主体与产品属性' }}</h2></div></div>
        <CreationFactsFields v-model="factsChanges" section="attributes" approved modifying :locked-fields="lockedFields" />
        <div class="certificate-field-grid columns-2 certificate-production-row">
          <div v-for="key in ['entrustedProduction', 'selfProduction']" :key="key" class="field-wrap">
            <label><span v-if="certificateType !== 'FDA'" class="required-mark">*</span>{{ snapshotFieldLabel(key) }}</label>
            <div class="certificate-pill-group" role="radiogroup" :aria-label="snapshotFieldLabel(key)">
              <button
                v-for="value in [true, false]" :key="String(value)" type="button" role="radio"
                :aria-checked="snapshotChanges[key] === value" :class="{ 'is-selected': snapshotChanges[key] === value }"
                :disabled="!canChange || saving" @click="setProduction(key, value)"
              ><span class="radio-dot"></span>{{ value ? '是' : '否' }}</button>
            </div>
          </div>
        </div>
        <div v-if="snapshotChanges.entrustedProduction" class="field-wrap certificate-entrusted-enterprise">
          <label><span class="required-mark">*</span>受托企业名称</label>
          <el-select v-model="enterpriseIds" :disabled="!canChange" multiple filterable allow-create default-first-option :reserve-keyword="false" remote :remote-method="searchEnterprises" placeholder="搜索或输入企业全称，按回车添加" @change="updateEnterprises">
            <el-option v-for="e in enterprises" :key="e.id" :label="e.name" :value="String(e.id)" />
          </el-select>
        </div>
      </section>
      <section class="certificate-section">
        <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>{{ filing ? '备案凭证信息' : certificateType === 'FDA' ? 'FDA 法规审批与登记信息' : '证件核心信息' }}</h2></div></div>
        <CreationFactsFields v-model="factsChanges" section="certificate" approved modifying :locked-fields="lockedFields" />
        <p v-if="certificateType === 'DOMESTIC' && !filing && versionType" class="mt-10px text-gray-600">
          {{ versionType === 'RENEWAL_CERTIFICATE' ? '延续证有效期至按原证到期日加五个自然年计算。' : '首次注册的有效期至按生效日期加五个自然年减一天计算。' }}
        </p>
        <div v-if="certificateType === 'CE' && beforeFacts.effectiveDate" class="field-wrap mt-12px">
          <label for="modify-ce-effective">生效日期（原记录）</label>
          <input id="modify-ce-effective" class="form-control" type="date" v-model="factsChanges.effectiveDate" />
        </div>
      </section>
      <ModifyMaterials
        v-if="!filing"
        :facts="targetFacts" :original="beforeFacts" :version-change="fdaIdentityChanged" :new-k-number="newKNumber" :files="approvedFiles" v-model="materialChanges"
      />
      <section v-if="!filing" class="certificate-section">
        <div class="certificate-section-heading"><div><span class="certificate-section-mark"></span><h2>补充信息</h2></div></div>
        <div v-if="certificateType === 'DOMESTIC'" class="field-wrap mb-16px">
          <label for="modify-trade">商品名（原记录）</label>
          <input id="modify-trade" class="form-control" v-model="factsChanges.tradeName" />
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

          <template v-if="!filing">
            <div v-for="field in ['changeDescription','otherContentDescription']" :key="field" class="field-wrap">
              <label :for="'modify-' + field">{{ field === 'changeDescription' ? '变更描述' : '其他变更说明' }}</label>
              <textarea :id="'modify-' + field" v-model="factsChanges[field]" :readonly="!canChange" class="form-control" rows="3" maxlength="4096"></textarea>
            </div>
          </template>
        </div>

        <el-form-item label="修改原因" required class="field-wrap mt-12px">
          <el-input v-model="reason" type="textarea" maxlength="1024" show-word-limit />
        </el-form-item>
        <AttributeComparison :before="before" :after="after" :facts="beforeFacts" :submission="displayedComparison" />
      </section>
    </el-form>
    <template #footer>
      <el-alert v-if="error" :title="error" type="error" :closable="false" class="mb-12px" />
      <div class="certificate-footer">
        <span class="certificate-footer-hint">仅系统管理员可直接修正，保存后保留操作记录。{{ detail?.status === 'PENDING_EFFECTIVE' ? '仅更新待生效证，现行证不变。' : '' }}</span>
        <div class="certificate-footer-actions">
          <button type="button" class="certificate-button" :disabled="saving" @click="embedded ? emit('cancel') : visible = false">取消</button>
          <button type="button" class="certificate-button is-primary" :disabled="saving || loading || resolving || !detail" @click="submit">{{ saving ? '正在提交...' : '保存修改' }}</button>
        </div>
      </div>
    </template>
  </ChangeFormFrame>
</template>
<script setup lang="ts">
import ProductCompanySelect from '../shared/ProductCompanySelect.vue'
import { setProductCompany, productOwnershipLabel } from '../shared/facts'
import { trackDraft, type DraftState } from '../shared/draftState'
import { initialExpiryFromEffectiveDate } from '../shared/validityDates'
import { computed, ref, watch } from 'vue'
import request from '@/config/axios'
import { getApprovedMaterials } from '../shared/approvedMaterials'
import { getRegistrationArchive } from '@/api/dcc/registrationCertificate/archive'
import { checkRole } from '@/utils/permission'
import { approvedFdaFiles, clearInactiveFdaFields } from '../change/fdaChange'
import ChangeFormFrame from '../change/ChangeFormFrame.vue'
import CreationFactsFields from '../upload/CreationFactsFields.vue'
import ModifyMaterials from './ModifyMaterials.vue'
import type { MaterialChanges } from './modifyMaterials'
import { is510k } from '../shared/facts'
import {
  getUploadEntrustedEnterprises,
  getRegistrationCertificateDetail,
  getMyRegistrationCertificateUpload,
  getAttributeCompanies,
  getAttributeProjects,
  type DccRegistrationCertificateDetailVO
} from '@/api/dcc/registrationCertificate'
import {
  type CertificateFacts,
  emptyFacts,
  isDomesticRegistration,
  isFiling,
  createCeClassificationSwitch,
  validateCeFields,
  validateFacts,
  requiresEnglishName, hiddenFdaFields,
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
  embedded?: boolean
  modelValue: boolean
  certificateId?: number | string
  versionId?: number | string
  versionType?: 'INITIAL_CERTIFICATE' | 'RENEWAL_CERTIFICATE'
  catalogProductCode?: string
  requestId?: number | string
}>()
const emit = defineEmits<{ 'update:modelValue': [boolean]; saved: []; cancel: []; draftState: [DraftState] }>()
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
const sourceVersionType = ref<typeof props.versionType>()
const versionType = computed(() => props.versionType ?? sourceVersionType.value)
function syncInitialExpiry(draft: CertificateFacts) {
  if (!isDomesticRegistration(beforeFacts.value) || versionType.value !== 'INITIAL_CERTIFICATE') return
  draft.expiryDate = draft.effectiveDate === beforeFacts.value.effectiveDate
    ? beforeFacts.value.expiryDate
    : draft.effectiveDate ? initialExpiryFromEffectiveDate(draft.effectiveDate) : undefined
}
watch(() => [factsChanges.value, factsChanges.value.approvalDate, factsChanges.value.effectiveDate] as const,
  ([draft, approval, effective], [previous, oldApproval, oldEffective]) => {
    if (draft !== previous || loading.value) return
    if (draft.certificateType === 'CE' && approval && approval !== oldApproval) draft.effectiveDate = approval
    if (effective !== oldEffective) syncInitialExpiry(draft)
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
  { key: 'entrustedProduction', label: '是否委托生产', types: ['DOMESTIC', 'CE', 'FDA'] },
  { key: 'selfProduction', label: '是否自行生产', types: ['DOMESTIC', 'CE', 'FDA'] },
  { key: 'entrustedEnterprisesJson', label: '受托企业信息', types: ['DOMESTIC', 'CE', 'FDA'] }
]
const snapshotFieldLabel = (key: string) => {
  if (key === 'productName' && certificateType.value !== 'DOMESTIC') return '产品名称备注'
  if (key === 'registrantName' && certificateType.value === 'CE') return '持证人名称'
  if (key === 'residenceAddress') return certificateType.value === 'CE' ? '持证人地址' : '住所'
  if (key === 'intendedUse') return certificateType.value === 'CE' ? '预期用途' : '适用范围'
  return snapshotFieldOptions.find((item) => item.key === key)?.label ?? key
}
const filing = computed(() => isFiling(beforeFacts.value))
const supplementFields = computed(() => filing.value ? [] :
  snapshotFieldOptions.filter(({key, types}) => !types && key !== 'productName').map(({key}) => key))
const canChange = checkRole(['super_admin', 'tenant_admin'])
const materialChanges = ref<MaterialChanges>({})
const approvedFiles = ref<Array<{ id: string | number; originalName: string; fileKind: string }>>(
  []
)
const hasFiles = computed(() => Object.values(materialChanges.value).some((list) => list.length))
const enterprises = ref<Array<{ id: string | number; name: string }>>([]),
  enterpriseIds = ref<string[]>([])
let enterpriseSearchVersion = 0
const searchEnterprises = async (keyword = '') => {
  const current = generation
  const search = ++enterpriseSearchVersion
  const rows = await getUploadEntrustedEnterprises({ keyword, certificateType: certificateType.value })
  if (current !== generation || search !== enterpriseSearchVersion) return
  const selected = enterprises.value.filter(item => enterpriseIds.value.includes(String(item.id)))
  enterprises.value = [...selected, ...rows.filter(row => !selected.some(item => item.name === row.name))
    .map(row => ({ id: row.name, name: row.name }))]
}
const updateEnterprises = () => {
  const rows = enterpriseIds.value.map(id => ({
    enterpriseName: enterprises.value.find(row => String(row.id) === id)?.name ?? id.trim()
  }))
  snapshotChanges.value.entrustedEnterprisesJson = JSON.stringify(rows)
}
const setProduction = (key: string, value: boolean) => {
  snapshotChanges.value[key] = value
  if (key !== 'entrustedProduction') return
  if (value) return searchEnterprises()
  enterpriseIds.value = []
  updateEnterprises()
}
const selectedSnapshotFields = computed(() =>
  snapshotFieldOptions
    .filter(({ key, types }) => {
      if (!canChange) return false
      if (key === 'productName') return true
      if (key === 'entrustedEnterprisesJson' && !snapshotChanges.value.entrustedProduction)
        return false
      if (filing.value) return !!types
      return !types || types.includes(certificateType.value)
    })
    .map((x) => x.key)
)
const selectedFactFields = computed(() => {
  if (filing.value) return ['certificateNo', 'approvalDate']
  const fields = [...fieldsFor(certificateType.value), 'tradeName', 'changeDescription', 'otherContentDescription']
  if (certificateType.value === 'CE') fields.push('ceCertificates', 'modelSpecifications', 'effectiveDate')
  if (factsChanges.value.customerHeld && factsChanges.value.submissionType === 'PMA' && certificateType.value === 'FDA')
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
    return !hiddenFdaFields(factsChanges.value).includes(field)
  })
})
const lockedFields = computed(() =>
  fieldsFor(certificateType.value).filter((key) => !selectedFactFields.value.includes(key) ||
    key === 'certificateStatus' || (key === 'expiryDate' && certificateType.value === 'DOMESTIC'))
)
const factChanged = (key: string) =>
  !equalValue(
    factsChanges.value[key],
    beforeFacts.value[key] ?? (['ceCertificates', 'modelSpecifications'].includes(key) ? [] : null)
  )
const snapshotChanged = (key: string) =>
  !equalValue(snapshotChanges.value[key], (detail.value as any)?.[key])
const selectProductCompany = (company: { id: string | number; name: string } | null) => {
  setProductCompany(factsChanges.value, company)
  ownProduct.value = factsChanges.value.ownProduct
}
const comparison = computed(() => ({
  snapshotBefore: detail.value,
  input: {
    factsChanges: {
      ...Object.fromEntries(selectedFactFields.value.filter(factChanged)
        .map((key) => [key, factsChanges.value[key] ?? null])),
      ...(String(beforeFacts.value.productCompanyId ?? '') !== String(factsChanges.value.productCompanyId ?? '')
        ? { productCompanyId: factsChanges.value.productCompanyId ?? null,
            productCompanyName: factsChanges.value.productCompanyName ?? null } : {})
    },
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
  const cleared = hiddenFdaFields(targetFacts.value)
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
const fdaIdentityChanged = computed(() => certificateType.value === 'FDA' &&
  (targetFacts.value.kpNumber !== beforeFacts.value.kpNumber ||
    targetFacts.value.submissionType !== beforeFacts.value.submissionType))
watch(
  () => [factsChanges.value.kpNumber, factsChanges.value.submissionType],
  () => {
    if (!loading.value && certificateType.value === 'FDA') materialChanges.value = {}
  }
)
watch(() => [factsChanges.value.customerHeld, factsChanges.value.approvalLetterStatus, factsChanges.value.submissionType,
  factsChanges.value.approvalLetterRevocationDate, factsChanges.value.customerTradeName, factsChanges.value.certificateHolder],
  () => { if (!loading.value && certificateType.value === 'FDA') error.value = '' })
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
      if (!canChange || !['CURRENT', 'PENDING_EFFECTIVE'].includes(current.status))
        throw new Error('仅系统管理员可修改现行或待生效版本')
      if (props.versionId != null && String(current.versionId) !== String(props.versionId))
        throw new Error('注册证版本已变化，请刷新列表')
      const facts = parseFacts(current.factsJson)
      certificateType.value = facts.certificateType
      beforeFacts.value = { ...facts }
      materialChanges.value = {}
      approvedFiles.value = []
      if (!isFiling(facts)) {
        const files = facts.certificateType === 'FDA'
          ? approvedFdaFiles(await getRegistrationArchive(id, current.versionId), current, facts, true)
          : await getApprovedMaterials(id, current.versionId, current.snapshotId)
        if (run !== generation) return
        approvedFiles.value = files
      }
      if (run !== generation) return
      sourceVersionType.value = undefined
      if (source && !props.versionType && isDomesticRegistration(facts)) {
        const archive = await getRegistrationArchive(id, current.versionId)
        if (run !== generation) return
        sourceVersionType.value = archive.version.versionType
      }
      const savedChanges = frozen?.input?.factsChanges ?? {}
      factsChanges.value = JSON.parse(JSON.stringify({ ...facts, ...savedChanges }))
      if ('effectiveDate' in savedChanges || 'expiryDate' in savedChanges)
        syncInitialExpiry(factsChanges.value)
      if (certificateType.value === 'CE') {
        factsChanges.value.ceCertificates ??= []
        factsChanges.value.modelSpecifications ??= []
      }
      snapshotChanges.value = { ...current, ...frozen?.input?.snapshotChanges }
      const names = JSON.parse(snapshotChanges.value.entrustedEnterprisesJson || '[]')
      enterprises.value = names
        .map((e: any) => ({ id: e.enterpriseId ?? e.enterpriseName, name: e.enterpriseName }))
      enterpriseIds.value = enterprises.value.map((e) => String(e.id))
      if (snapshotChanges.value.entrustedProduction) {
        await searchEnterprises()
        if (run !== generation) return
      }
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
      factsChanges.value.ownProduct = ownProduct.value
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
    if (projectIds.value.some(id => !id?.trim())) {
      projectError.value = '请选择系统项目代码'
    }
    if (projectError.value) {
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
    if (certificateType.value === 'DOMESTIC' && 'productName' in snapshotPayload && !snapshotPayload.productName.trim())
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
    saving.value = true
    {
      if (!canChange) throw new Error('没有修改权限')
      if (!reason.value.trim()) throw new Error('请填写修改原因')
      if (certificateType.value === 'FDA') {
        validateFacts(next)
        const requiredMaterials = newKNumber.value
          ? ['file', 'fdaSummaryFiles', 'fdaIndicationsFiles']
          : fdaIdentityChanged.value && next.submissionType === 'PMA'
            ? ['file', 'fdaSummaryFiles', 'fdaLabelingFiles'] : []
        if (requiredMaterials.some(key => !materialChanges.value[key]?.length))
          throw new Error(newKNumber.value
            ? '修正 K 号须重新提供 SE Letter、510(k) Summary 和 Indications for Use'
            : '修正 PMA 编号或切换到 PMA 须上传批准信函、Summary 和 Labeling')
      }
      validateCeFields(next, original)
      if (certificateType.value === 'CE' && ['approvalDate', 'effectiveDate', 'firstObtainedDate', 'expiryDate', 'classification']
        .some(key => key in factsPayload)) validateFacts(next)
      if (certificateType.value === 'DOMESTIC' || 'ceCertificates' in factsPayload || 'modelSpecifications' in factsPayload) {
        validateFacts(next)
        if ('modelSpecifications' in factsPayload) factsPayload.modelSpecifications = next.modelSpecifications
      }
      const payload = new FormData()
      payload.append('versionId', String(current.versionId))
      payload.append('snapshotId', String(current.snapshotId))
      payload.append('input', JSON.stringify({
        expectedRowVersion: current.rowVersion, ownerCompanyId: companyId.value,
        ownProduct: ownProduct.value, projectCodeIds: projectIds.value,
        projectCode: !filing.value && !ownProduct.value ? projectCode.value.trim() : before.value.projectCode,
        reason: reason.value.trim(), sourceRequestId: props.requestId, factsChanges: factsPayload, snapshotChanges: snapshotPayload
      }))
      for (const [key, files] of Object.entries(materialChanges.value)) {
        for (const [index, file] of files.entries()) {
          if (!file.raw) throw new Error('文件内容丢失，请重新选择')
          payload.append(key === 'file' && index > 0 ? 'additionalPrimaryFiles' : key, file.raw)
        }
      }
      const result = await request.post<{impact:string}>({ url: `/dcc/registration-certificates/attribute-modifications/${current.certificateId}/save`, data: payload,
        headersType: 'multipart/form-data', timeout: 120_000,
        headers: { 'Idempotency-Key': submissionKey.get() } })
      if (result.impact) await useMessage().alert(result.impact)
    }
    submissionKey.clear()
    useMessage().success('修改已保存')
    visible.value = false
    emit('saved')
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    saving.value = false
  }
}
trackDraft(() => visible.value && !loading.value && !!detail.value, () => saving.value || loading.value || resolving.value, () => ({facts:factsChanges.value,snapshot:snapshotChanges.value,company:companyId.value,ownProduct:ownProduct.value,projects:projectIds.value,projectCode:projectCode.value,materials:materialChanges.value,reason:reason.value,enterpriseIds:enterpriseIds.value}), state => emit('draftState', state))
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
