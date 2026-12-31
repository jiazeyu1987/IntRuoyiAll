<template>
  <section class="document-dashboard" :class="{ present }">
    <header class="tools">
      <nav
        ><strong><i></i>文控看板</strong>
        <button v-for="p in pages" :key="p" :aria-pressed="page === p" @click="switchPage(p)">
          {{ tabs[p] }}
        </button>
      </nav>
      <div class="actions">
        <button :disabled="loading" @click="refresh()"
          ><ToolIcon name="refresh" />{{ loading ? '更新中…' : '刷新' }}</button
        >
        <button @click="rotate = !rotate"
          ><ToolIcon :name="rotate ? 'pause' : 'play-arrow'" />{{
            rotate ? '暂停轮播' : '自动轮播'
          }}</button
        >
        <a v-if="designer" :href="goView" target="_blank" rel="noopener"
          ><ToolIcon name="edit" />GoView 设计</a
        >
        <button @click="presentation"
          ><ToolIcon :name="present ? 'fullscreen-exit' : 'fullscreen'" />{{
            present ? '退出大屏' : '大屏展示'
          }}</button
        >
      </div>
    </header>
    <div v-if="error" role="alert" class="issue">{{ error }}</div>
    <div v-else-if="!report" class="issue">正在读取目录及受控文件…</div>
    <template v-else>
      <div v-if="!report.canArchive || !report.canQms" class="issue">
        以下统计仅含已授权记录，未授权的目录或归档历史不计入。
      </div>
      <Screen
        class="view"
        :report="report"
        :updated="updated"
        :page="page"
        :present="present"
        :design="projects[page]?.blocks"
        @open="group = $event"
      />
      <Detail v-if="group" :group="group" :report="report" @close="group = undefined" />
    </template>
  </section>
</template>
<script setup lang="ts">
import { computed, ref, shallowRef, onMounted, onUnmounted } from 'vue'
import request from '@/config/axios'
import { hasPermission } from '@/directives/permission/hasPermi'
import ToolIcon from './ToolIcon.vue'
import Screen from './Screen.vue'
import Detail from './Detail.vue'
import {
  pages,
  tabs,
  titles,
  endpoint,
  hierarchy,
  type Page,
  type Report,
  type Group
} from './model'
import { projectLayout, type Project, type Design } from './design'

defineOptions({ name: 'DccDocumentDashboard' })
const report = shallowRef<Report>()
const group = shallowRef<Group>()
const page = ref<Page>('qms')
const updated = ref(''),
  error = ref('')
const rotate = ref(false),
  present = ref(false),
  loading = ref(false)
const projects = shallowRef<Partial<Record<Page, Design>>>({})
const designer = computed(
  () =>
    import.meta.env.MODE === 'branch-qms' &&
    hasPermission(['report:go-view-project:query']) &&
    hasPermission(['report:go-view-project:update'])
)
const goView = computed(() => {
  const project = projects.value[page.value]
  return (
    '/goview/index.html#/' +
    (project ? 'chart/home/' + project.id : 'project/template-market?section=dcc')
  )
})
async function loadDesigns() {
  const found: Partial<Record<Page, Design>> = {}
  for (let pageNo = 1; ; pageNo++) {
    const { list, total } = await request.get<{ list: Project[]; total: number }>({
      url: '/report/go-view/project/my-page',
      params: { pageNo, pageSize: 20 }
    })
    for (const item of list) {
      const key = pages.find((p) => item.name === '文控看板 · ' + titles[p])
      if (key && !found[key]) found[key] = projectLayout(item, key)
    }
    if (pages.every((p) => found[p]) || pageNo * 20 >= total || !list.length) break
  }
  projects.value = found
}
async function refresh(includeDesigns = true) {
  if (loading.value || group.value) return
  loading.value = true
  try {
    const data = await request.get<Report>({ url: endpoint })
    pages.forEach((p) => hierarchy(data, p))
    if (designer.value && (includeDesigns || !report.value)) await loadDesigns()
    report.value = data
    updated.value = new Date().toLocaleTimeString('zh-CN')
    error.value = ''
  } catch (e) {
    report.value = undefined
    error.value = '文控看板加载失败，' + (e instanceof Error ? e.message : String(e))
  } finally {
    loading.value = false
  }
}
function switchPage(p: Page) {
  page.value = p
  rotate.value = false
}
let wasRotating = false
function presentation() {
  if (!present.value) {
    wasRotating = rotate.value
    rotate.value = true
  } else rotate.value = wasRotating
  present.value = !present.value
}
function onKey(e: KeyboardEvent) {
  if (group.value) return
  if (e.key === 'Escape' && present.value) presentation()
  if (e.key === 'ArrowLeft' || e.key === 'ArrowRight')
    switchPage(page.value === 'qms' ? 'archive' : 'qms')
}
function visibleRefresh() {
  if (!document.hidden) refresh()
}
let poll: number, cycle: number
onMounted(() => {
  refresh()
  window.addEventListener('keydown', onKey)
  document.addEventListener('visibilitychange', visibleRefresh)
  poll = window.setInterval(() => {
    if (!document.hidden) refresh(false)
  }, 60000)
  cycle = window.setInterval(() => {
    if (!document.hidden && rotate.value && !group.value)
      page.value = page.value === 'qms' ? 'archive' : 'qms'
  }, 20000)
})
onUnmounted(() => {
  clearInterval(poll)
  clearInterval(cycle)
  window.removeEventListener('keydown', onKey)
  document.removeEventListener('visibilitychange', visibleRefresh)
})
</script>
<style scoped>
.document-dashboard {
  background: #f4f7fb;
  border-radius: 14px;
  overflow: hidden;
  font:
    14px 'Microsoft YaHei',
    sans-serif;
}
.tools,
.actions,
nav {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-wrap: wrap;
}
.tools {
  background: white;
  padding: 0 20px;
  border-bottom: 1px solid #dfe7f1;
  justify-content: space-between;
}
.tools button,
.tools a {
  font: inherit;
  color: #335678;
  cursor: pointer;
  padding: 9px 14px;
  border-radius: 8px;
  background: #f0f5fb;
  text-decoration: none;
  border: 0;
}
.tools .actions button:hover,
.tools a:hover {
  background: #165bba;
  color: white;
}
nav strong {
  display: flex;
  align-items: center;
  gap: 18px;
  color: #132948;
  font-size: 20px;
  padding: 0 24px 0 11px;
  border-right: 1px solid #dfe7f1;
}
nav i {
  height: 26px;
  width: 6px;
  border-radius: 4px;
  background: #82abff;
  box-shadow:
    -9px 3px #295ede,
    9px 6px #16aa9b;
}
.actions button,
.actions a {
  display: inline-flex;
  gap: 6px;
  align-items: center;
  background: white;
  border: 1px solid #dfe7f1;
  border-radius: 6px;
  padding: 7px 11px;
}
.actions button:last-child {
  background: #295ede;
  color: #fff;
  border-color: #295ede;
}
.actions button:disabled {
  opacity: 0.65;
  cursor: progress;
}
.tools nav button {
  height: 64px;
  border-radius: 0;
  background: none;
  color: #60738c;
  font-size: 16px;
  font-weight: 600;
  border-bottom: 3px solid transparent;
}
.tools nav button[aria-pressed='true'],
.tools nav button:hover {
  background: transparent;
  border-color: #295ede;
  color: #295ede;
}
.issue {
  padding: 18px;
  color: #8e4015;
  background: #fff5e7;
}
.present {
  position: fixed;
  inset: 0;
  border-radius: 0;
  z-index: 3000;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
}
.present .issue {
  width: 100%;
  text-align: center;
  padding: 6px;
}
.present:has(.issue) .view {
  width: min(100vw, calc(177.7778vh - 72px));
}
.present .view {
  width: min(100vw, 177.7778vh);
}
.present .tools {
  position: absolute;
  top: 0;
  left: 0;
  right: 0;
  z-index: 2;
  opacity: 0;
  transition: opacity 0.2s;
}
.present .tools:hover,
.present .tools:has(:focus-visible) {
  opacity: 1;
}
</style>
