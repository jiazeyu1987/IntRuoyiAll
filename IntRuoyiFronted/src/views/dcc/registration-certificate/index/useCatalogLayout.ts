import { computed, nextTick, onBeforeUnmount, onDeactivated, onMounted, reactive, ref, watch, type Ref } from 'vue'
import { ElMessage } from 'element-plus'
import { getTenantId, getVisitTenantId } from '@/utils/auth'
import { useUserStore } from '@/store/modules/user'
import type { DccRegistrationCertificatePageReqVO } from '@/api/dcc/registrationCertificate'
import { limitPanelWidth } from './directoryModel'
import type ProductDirectory from './ProductDirectory.vue'

interface Layout {
  width?: number
  hidden: boolean
  opened: number[]
  treeTop: number
  left: number
  top: number
  query?: DccRegistrationCertificatePageReqVO
}

export function useCatalogLayout(applied: Ref<DccRegistrationCertificatePageReqVO>) {
  const user = useUserStore()
  const key = ['dcc.registration-certificate', location.origin, import.meta.env.MODE, getTenantId(),
    getVisitTenantId(), user.getUser.id].join(':')
  const workspace = ref<HTMLElement>()
  const panel = ref<InstanceType<typeof ProductDirectory>>()
  const available = ref(0)
  const narrow = ref(window.innerWidth < 1500)
  const preferred = computed(() => narrow.value ? 283 : 312)
  const view = reactive<Layout>({ hidden: false, opened: [], treeTop: 0, left: 0, top: 0 })
  const width = computed(() => limitPanelWidth(view.width ?? preferred.value, available.value))
  let ready = false
  let timer: number | undefined
  let restored = false
  const dragging = ref(false)
  let originX = 0
  let originWidth = 0
  let restoring = 0
  const table = () => workspace.value?.querySelector<HTMLElement>('.el-table__body-wrapper .el-scrollbar__wrap')

  try {
    const stored = localStorage.getItem(key)
    if (stored) {
      const data: Layout = JSON.parse(stored)
      if (!Array.isArray(data.opened) || !data.query?.pageSize || !data.query.pageNo) {
        throw new Error('分页或展开记录不完整')
      }
      Object.assign(view, data)
      restored = true
    }
  } catch (error) {
    ElMessage.warning('无法恢复上次的列表位置，请重新选择。' + String(error))
  }

  function persist() {
    if (!ready) return
    window.clearTimeout(timer)
    const { directoryId, directoryAncestors, pageNo, pageSize, keyword, combinedFilters, sortField,
      sortOrder, projectCodeId, productMasterId } = applied.value
    try {
      localStorage.setItem(key, JSON.stringify({
        width: view.width, hidden: view.hidden, opened: view.opened, treeTop: view.treeTop,
        left: view.left, top: view.top,
        query: { directoryId, directoryAncestors, pageNo, pageSize, keyword, combinedFilters,
          sortField, sortOrder, projectCodeId, productMasterId }
      }))
    } catch (error) {
      ElMessage.error('列表位置未保存。' + String(error))
    }
  }
  watch(view, () => {
    if (!ready) return
    window.clearTimeout(timer)
    timer = window.setTimeout(persist, 120)
  })
  function scroll(event: Event) {
    if (!ready || event.target !== table()) return
    const element = event.target as HTMLElement
    view.left = element.scrollLeft
    view.top = element.scrollTop
  }
  function rememberTree(top: number) {
    if (ready && !view.hidden) view.treeTop = top
  }
  function suspend() {
    persist()
    ready = false
    restoring++
  }
  async function restore(reset = false, reveal?: number) {
    const ticket = ++restoring
    ready = false
    if (reset) view.left = view.top = 0
    await nextTick()
    await new Promise<void>(resolve => requestAnimationFrame(() => resolve()))
    if (ticket !== restoring) return
    const body = table()
    if (body) body.scrollTo(view.left, view.top)
    panel.value?.restore(view.treeTop)
    ready = true
    if (reveal != null) await panel.value?.locate(reveal)
    persist()
  }

  function measure() {
    if (!workspace.value?.clientWidth) return
    available.value = workspace.value.clientWidth
    narrow.value = window.innerWidth < 1500
  }
  const observer = new ResizeObserver(measure)
  function resize(value: number) {
    view.width = limitPanelWidth(value, available.value)
  }
  function startDrag(event: PointerEvent) {
    if (event.button !== 0) return
    originX = event.clientX
    originWidth = width.value
    dragging.value = true
    ;(event.currentTarget as HTMLElement).setPointerCapture(event.pointerId)
  }
  function move(event: PointerEvent) {
    if (dragging.value) resize(originWidth + event.clientX - originX)
  }
  function endDrag() {
    dragging.value = false
  }
  function doubleClick() {
    view.width = undefined
  }
  function toggle() {
    view.hidden = !view.hidden
    if (!view.hidden) void nextTick(() => panel.value?.restore(view.treeTop))
  }

  onMounted(() => {
    measure()
    if (workspace.value) observer.observe(workspace.value)
    window.addEventListener('pagehide', persist)
  })
  onDeactivated(() => {
    panel.value?.exitManagement()
    suspend()
  })
  onBeforeUnmount(() => {
    suspend()
    window.clearTimeout(timer)
    observer.disconnect()
    window.removeEventListener('pagehide', persist)
  })
  return {
    workspace, panel, view, width, available, dragging, startDrag, move, endDrag, resize,
    doubleClick, toggle, scroll, rememberTree, persist, restore, suspend, restored
  }
}
