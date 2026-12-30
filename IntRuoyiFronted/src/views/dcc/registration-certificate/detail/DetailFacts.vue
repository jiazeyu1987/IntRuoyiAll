<template>
  <div class="detail-facts">
    <el-input v-model="query" clearable placeholder="搜索字段名称或内容" aria-label="搜索详情字段" class="facts-search" /><nav class="facts-nav"><button v-for="group in groups" :key="group.id" type="button" @click="jumpTo(group.id)">{{ group.title }}</button></nav>
    <section v-for="group in filteredGroups" :id="`certificate-facts-${group.id}`" :key="group.id" class="facts-card">
      <h3>{{ group.title }}</h3>
      <HistoricalApprovalDateSupplement v-if="group.id === 'certificate'" :detail="detail" @saved="emit('saved')" @preview="(id, name) => emit('preview', id, name)" />
      <dl class="facts-grid"><div v-for="field in group.fields" :key="field.key" :class="{ wide: field.wide }"><dt>{{ field.label }}</dt><dd><a v-if="field.key === 'registrationLink' && safeRegistrationLink" :href="safeRegistrationLink" target="_blank" rel="noopener noreferrer">{{ field.value }}</a><template v-else>{{ field.value }}</template></dd></div></dl>
      <template v-if="group.id === 'certificate' && facts.certificateType === 'CE'">
        <h4>证书 Rev. 记录</h4><el-table :data="facts.ceCertificates ?? []" border empty-text="未记录"><el-table-column v-if="facts.classification === 'Class III'" label="证书类别"><template #default="{ row }">{{ text(ceCertificateLabel(row.certificateType)) }}</template></el-table-column><el-table-column label="Rev."><template #default="{ row }">{{ text(row.revision) }}</template></el-table-column><el-table-column label="证书编号"><template #default="{ row }">{{ text(row.certificateNo) }}</template></el-table-column><el-table-column label="签发日期"><template #default="{ row }">{{ text(row.issueDate) }}</template></el-table-column></el-table>
      </template>
      <template v-if="group.id === 'products' && facts.ownProduct === true"><ProductBindings :products="facts.projectProducts ?? []" /><p v-if="!facts.projectProducts?.length" class="empty">关联产品：未记录</p></template>
    </section>
    <el-collapse v-if="facts.historicalValues"><el-collapse-item :title="`历史导入 · ${facts.historicalSheet ?? '未记录工作表'} · 第 ${facts.historicalRow ?? '未记录'} 行`"><dl class="facts-grid"><div v-for="(value, label) in facts.historicalValues" :key="label"><dt>{{ label }}</dt><dd>{{ text(value) }}</dd></div></dl></el-collapse-item></el-collapse>
  </div>
</template>
<script setup lang="ts">
import { productOwnershipLabel } from '../shared/facts'
import { computed, ref, nextTick } from 'vue'
import type { DccRegistrationCertificateDetailVO } from '@/api/dcc/registrationCertificate'
import { ceCertificateLabel, certificateFactLabel, displayFactFields, parseFacts, factLabels, fieldsFor, factOptions, systemProjectText } from '../shared/facts'
import { formatEntrustedEnterpriseNames } from '../shared/state'
import { formatRegistrationCertificateDateTime } from '../shared/dateTimeDisplay'
import ProductBindings from '../components/ProductBindings.vue'
import HistoricalApprovalDateSupplement from './HistoricalApprovalDateSupplement.vue'
const props = defineProps<{ detail: DccRegistrationCertificateDetailVO }>()
const emit = defineEmits<{ saved: []; preview: [number | string, string] }>()
const query = ref('')
const jumpTo = async (id: string) => { query.value = ''; await nextTick(); document.getElementById('certificate-facts-' + id)?.scrollIntoView({ behavior: 'smooth', block: 'start' }) }
const safeRegistrationLink = computed(() => { const value = facts.value.registrationLink; return typeof value === 'string' && /^https?:\/\//i.test(value) ? value : '' })
const facts = computed(() => parseFacts(props.detail.factsJson))
const text = (value: unknown): string => value == null || (typeof value === 'string' && !value.trim()) || (Array.isArray(value) && !value.length) ? '未填写' : Array.isArray(value) ? value.map(text).join('；') : typeof value === 'boolean' ? value ? '是' : '否' : String(value)
interface Field { key: string; label: string; value: string; wide?: boolean }
const groups = computed(() => {
  const f = facts.value
  const d = props.detail
  const fact = (key: string): Field => ({ key, label: key === 'expiryDate' && d.status === 'OLD' ? '原有效期至' : key === 'certificateStatus' ? d.status === 'OLD' ? '证载状态（历史记录）' : '证载状态（原记录）' : certificateFactLabel(f, key), value: factOptions(key, f.certificateType).find(option => option.value === f[key])?.label ?? text(f[key]), wide: ['remark','changeDescription','otherContentDescription','registrationLink'].includes(key) })
  const detail = (key: keyof DccRegistrationCertificateDetailVO, label = factLabels[key] ?? key): Field => ({ key, label, value: text(key === 'projectCode' ? systemProjectText(f, d.projectCode) : d[key]), wide: ['structureComposition','intendedUse','technicalRequirements','modelSpecification','productionAddress','residenceAddress'].includes(key) })
  const productKeys = ['tradeName','customerTradeName','productCode','customerHeld','customerName']
  const notes = ['remark','changeDescription','otherContentDescription']
  const ceModels = Array.isArray(f.modelSpecifications) ? f.modelSpecifications.join('；') : ''
  const sameCeModel = f.certificateType === 'CE' && ceModels && (ceModels === d.modelSpecification || f.modelSpecifications?.join('\n') === d.modelSpecification)
  const productionFields = ['registrantName','modelSpecification','structureComposition','intendedUse','technicalRequirements','residenceAddress','productionAddress','selfProduction','entrustedProduction']
    .filter(key => !(key === 'modelSpecification' && sameCeModel))
    .map(key => detail(key as keyof DccRegistrationCertificateDetailVO,
      key === 'modelSpecification' && f.certificateType === 'CE' ? '型号规格（证件字段）' : undefined))
  const all = displayFactFields(f, fieldsFor(f.certificateType)).filter(key => key !== 'productNameEn')
  return [
    { id: 'certificate', title: '证件信息', fields: all.filter(key => !productKeys.includes(key) && !notes.includes(key) && key !== 'registrationLink').map(fact).concat(all.includes('registrationLink') ? [fact('registrationLink')] : []) },
    { id: 'products', title: '产品归属与关联', fields: [...(f.certificateType === 'DOMESTIC' ? [detail('productName','产品中文名称')] : [fact('productNameEn'), ...(d.productName?.trim() && d.productName.trim() !== f.productNameEn?.trim() ? [detail('productName','产品名称备注')] : [])]), { key: 'ownProduct', label: '产品归属', value: productOwnershipLabel(f) }, detail('ownerCompanyName','数据所属公司'), detail('projectCode','项目代码'), ...all.filter(key => productKeys.includes(key)).map(fact), ...(f.certificateType === 'CE' ? [fact('modelSpecifications')].map(field => ({ ...field, label: sameCeModel ? '型号规格' : '型号规格（产品信息）', wide: true })) : [])] },
    { id: 'production', title: '生产信息', fields: productionFields.concat([{ key: 'enterprises', label: '受托生产企业', value: formatEntrustedEnterpriseNames(d.entrustedEnterprisesJson, '未记录'), wide: true }]) },
    { id: 'notes', title: '补充说明', fields: [{ key: 'remark', label: '备注', value: text(d.remark), wide: true }, ...notes.filter(key => key !== 'remark').map(fact)] },
    { id: 'filing', title: '建档信息', fields: [detail('uploadOperatorName','上传人'), { key: 'uploadedAt', label: '上传时间（北京时间）', value: formatRegistrationCertificateDateTime(d.uploadedAt) }, detail('uploadApproverName','审核人'), { key: 'uploadApprovedAt', label: '首次正式建档时间（北京时间）', value: formatRegistrationCertificateDateTime(d.uploadApprovedAt) }] }
  ]
})
const filteredGroups = computed(() => { const q = query.value.trim().toLowerCase(); return q ? groups.value.map(group => ({ ...group, fields: group.fields.filter(field => (field.label + ' ' + field.value).toLowerCase().includes(q)) })).filter(group => group.fields.length || (group.id === 'certificate' && facts.value.certificateType === 'CE' && JSON.stringify(facts.value.ceCertificates ?? []).toLowerCase().includes(q))) : groups.value })
</script>
<style scoped>
.detail-facts { color: var(--el-text-color-primary); }
.facts-search { margin: 0 0 8px; }
.facts-nav { display: flex; flex-wrap: wrap; gap: 6px; margin-bottom: 10px; }
.facts-nav button { border: 0; cursor: pointer; color: var(--el-text-color-regular); background: var(--el-fill-color-light); font-size: 12px; text-decoration: none; padding: 5px 9px; border-radius: 3px; }
.facts-nav button:hover,a { color: var(--el-color-primary); }
.facts-card { border: 1px solid var(--el-border-color-lighter); border-radius: 4px; margin-bottom: 10px; scroll-margin-top: 20px; background: var(--el-bg-color); overflow: hidden; }
h3 { margin: 0; padding: 10px 12px; font-size: 13px; background: var(--el-fill-color-light); border-bottom: 1px solid var(--el-border-color-lighter); }
h3::before { content: ''; display: inline-block; width: 3px; height: 13px; background: var(--el-color-primary); margin-right: 8px; vertical-align: -2px; }
h4 { font-size: 13px; padding: 0 12px; }
.facts-grid { display: grid; grid-template-columns: repeat(2,minmax(0,1fr)); margin: 0; }
.facts-grid > div { display: grid; grid-template-columns: minmax(100px,36%) minmax(0,1fr); gap: 10px; padding: 10px 12px; border-bottom: 1px solid var(--el-border-color-lighter); min-width: 0; }
.facts-grid .wide { grid-column: 1 / -1; grid-template-columns: minmax(100px,18%) minmax(0,1fr); }
dt { color: var(--el-text-color-secondary); font-size: 12px; line-height: 1.6; }
dd { margin: 0; font-size: 13px; line-height: 1.6; white-space: pre-wrap; overflow-wrap: anywhere; }
.empty { color: var(--el-text-color-secondary); font-size: 13px; padding: 0 12px; }
@media(max-width: 1050px) { .facts-grid { grid-template-columns: 1fr; } .facts-grid .wide { grid-template-columns: minmax(100px,36%) minmax(0,1fr); } }
</style>
