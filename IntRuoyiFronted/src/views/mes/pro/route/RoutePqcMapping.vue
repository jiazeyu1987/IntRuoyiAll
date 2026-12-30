<template>
  <el-dialog v-model="visible" title="检验工序关联" width="min(1180px, 96vw)" append-to-body
             :close-on-click-modal="false" :show-close="!busy" :close-on-press-escape="!busy">
    <section v-loading="busy" class="mapping">
      <template v-if="config && current">
        <strong>{{ routeName }} · {{ config.routeVersion }}</strong>
        <template v-if="byOrder">
          <p>当前显示工单锁定的版本。补齐后，使用相同工艺和规程版本的工单共用该关联。工单版本和已签名记录保持不变。</p>
          <p role="status">{{ remaining ? '还有 ' + remaining + ' 份规程待补齐。' : '本单所有规程均已配置。' }}{{ readOnly ? '当前规程已配置，仅供查看。' : '请勾选关联工序，并指定一道作为当天产量来源。' }}</p>
        </template>
        <p v-else>勾选关联的生产工序，再指定一道工序作为当日产量来源。修改后只影响未签名的检验。</p>
        <el-select v-model="selected" aria-label="检验规程版本" :disabled="dirty || busy" style="width: 340px">
          <el-option v-for="g in config.groups" :key="g.versionId" :value="g.versionId"
                     :label="byOrder ? g.label + (g.revision ? ' · 已配置' : ' · 待补齐') : g.label" />
        </el-select>
        <span class="progress">{{ complete }} / {{ rows.length }} 道已指定产量来源</span>
        <div class="matrix">
          <table>
            <thead><tr>
              <th>检验工序</th><th>产量来源</th>
              <th v-for="(step, i) in config.production" :key="step.id">{{ i + 1 }}<br />{{ step.name }}</th>
            </tr></thead>
            <tbody>
              <tr v-for="(row, index) in rows" :key="row.qaId">
                <th>{{ current.inspections[index].name }}</th>
                <td>
                  <el-select v-model="row.source" :disabled="busy || readOnly || !row.related.length"
                             :aria-label="current.inspections[index].name + '产量来源'" placeholder="选择工序">
                    <el-option v-for="(step, i) in config.production" :key="step.id"
                      :value="step.id" :label="(i + 1) + ' ' + step.name" :disabled="!row.related.includes(step.id)" />
                  </el-select>
                </td>
                <td v-for="(step, i) in config.production" :key="step.id" :class="{ picked: row.related.includes(step.id) }">
                  <label>
                    <input type="checkbox" v-model="row.related" :value="step.id" :disabled="busy || readOnly"
                      :aria-label="current.inspections[index].name + '关联第' + (i + 1) + '道' + step.name"
                      @change="reconcile(row)" />
                  </label>
                </td>
              </tr>
            </tbody>
          </table>
        </div>
      </template>
      <p v-if="error" role="alert">{{ error }}</p>
    </section>
    <template #footer>
      <el-button :disabled="busy" @click="visible = false">关闭</el-button>
      <el-button type="primary" :loading="busy" :disabled="readOnly || !dirty || !rows.length || complete !== rows.length"
                 @click="save">保存当前规程</el-button>
    </template>
  </el-dialog>
</template>

<script setup lang="ts">
import request from '@/config/axios'
import { computed, ref, watch } from 'vue'

type Step = { id: string; name: string }
type Binding = { qaId: string; related: string[]; source: string }
type Group = { versionId: string; label: string; revision: number; inspections: Step[]; bindings: Binding[] }
type Config = { routeVersionId: string; routeVersion: string; production: Step[]; groups: Group[] }
const message = useMessage()
const visible = ref(false)
const busy = ref(false)
const error = ref('')
const routeName = ref('')
const byOrder = ref(false)
const selected = ref('')
const config = ref<Config>()
const current = computed(() => config.value?.groups.find(g => g.versionId === selected.value))
const remaining = computed(() => config.value?.groups.filter(g => g.revision === 0).length)
const readOnly = computed(() => byOrder.value && current.value?.revision !== 0)
const rows = ref<Binding[]>([])
const initial = ref('[]')
const dirty = computed(() => initial.value !== JSON.stringify(rows.value))
const complete = computed(() => rows.value.filter(r => r.related.includes(r.source)).length)
let url: string

watch(current, group => {
  rows.value = group ? group.inspections.map(step => {
    const saved = group.bindings.find(r => r.qaId === step.id)
    return { qaId: step.id, related: saved ? [...saved.related] : [], source: saved?.source ?? '' }
  }) : []
  initial.value = JSON.stringify(rows.value)
}, { flush: 'sync' })

function reconcile(row: Binding) {
  row.source = row.related.length === 1 ? row.related[0] : ''
}

function open(id: string | number, name: string) {
  return load('/mes/pro/route/pqc-mapping?routeId=' + id, name, false)
}

function openOrder(id: string, code: string, name: string) {
  return load('/mes/pro/route/pqc-mapping/in-process?activeOrderId=' + id, '工单 ' + code + ' · ' + name, true)
}

async function load(endpoint: string, name: string, forOrder: boolean) {
  if (busy.value) return
  url = endpoint
  byOrder.value = forOrder
  visible.value = true
  busy.value = true
  config.value = undefined
  error.value = ''
  routeName.value = name
  try {
    const data = await request.get<Config>({ url, ignoreErrorMessage: true })
    if (!data.groups.length) throw new Error('未找到该版本的检验规程，请核对工艺和检验版本。')
    const pending = forOrder && data.groups.find(g => g.revision === 0)
    selected.value = pending ? pending.versionId : data.groups[0].versionId
    config.value = data
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    busy.value = false
  }
}

async function save() {
  const group = current.value
  if (busy.value || readOnly.value || !group || !config.value || !dirty.value || !rows.value.length || complete.value !== rows.value.length) return
  busy.value = true
  error.value = ''
  try {
    const bindings = rows.value.map(row => ({ ...row, related: [...row.related] }))
    await request.post({ url, data: { routeVersionId: config.value.routeVersionId,
      versionId: group.versionId, revision: group.revision, bindings }, ignoreErrorMessage: true })
    group.revision++
    group.bindings = bindings
    initial.value = JSON.stringify(bindings)
    message.success('当前规程的工序关联已保存')
  } catch (e) {
    error.value = e instanceof Error ? e.message : String(e)
  } finally {
    busy.value = false
  }
}
defineExpose({ open, openOrder })
</script>

<style scoped>
.mapping { min-height: 84px; }
.progress { margin-left: 16px; color: var(--el-text-color-secondary); }
.matrix { margin-top: 14px; overflow: auto; max-height: 52vh; }
table { border-spacing: 0; width: 100%; text-align: center; }
th, td { border-right: 1px solid var(--el-border-color); border-bottom: 1px solid var(--el-border-color); min-width: 72px; }
th { background: var(--el-fill-color-light); padding: 8px; }
thead th { position: sticky; top: 0; z-index: 2; }
tr > :first-child { position: sticky; left: 0; min-width: 110px; z-index: 1; }
tr > :nth-child(2) { position: sticky; left: 127px; min-width: 162px; background: var(--el-bg-color); z-index: 1; }
thead tr > :nth-child(-n+2) { z-index: 3; }
label { cursor: pointer; display: grid; place-items: center; min-height: 42px; }
input { accent-color: var(--el-color-primary); width: 16px; height: 16px; }
.picked { background: var(--el-color-primary-light-9); }
[role=alert] { color: var(--el-color-danger); }
</style>
