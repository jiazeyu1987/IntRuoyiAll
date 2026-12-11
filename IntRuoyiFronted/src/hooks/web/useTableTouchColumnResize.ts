import { onBeforeUnmount, onMounted, type Ref } from 'vue'
import '@/styles/table-touch-column-resize.css'

const HANDLE_CLASS = 'table-touch-column-resize'
const HEADER_CLASS = 'table-touch-column-resize-header'
const MIN_COLUMN_WIDTH = 30 // Same minimum as Element Plus's mouse resize.

/** Add touch handles only to the tables owned by this standard list. */
export function useTableTouchColumnResize(root: Ref<HTMLElement | undefined>) {
  let observer: MutationObserver | undefined
  let frame = 0
  let active: {
    pointerId: number
    handle: HTMLElement
    header: HTMLElement
    table: HTMLElement
    startX: number
    edgeX: number
    y: number
    delta: number
    width: number
    bodyCursor: string
    headerCursor: string
    guide: HTMLElement
  } | undefined

  const mouse = (target: EventTarget, type: string, x: number, y: number) => {
    target.dispatchEvent(new MouseEvent(type, {
      bubbles: true, cancelable: true, view: window,
      clientX: x, clientY: y, button: 0, buttons: type === 'mouseup' ? 0 : 1
    }))
  }

  const cancel = () => {
    const gesture = active
    active = undefined
    if (!gesture) return
    gesture.guide.remove()
    document.body.style.cursor = gesture.bodyCursor
    gesture.header.style.cursor = gesture.headerCursor
    if (gesture.handle.hasPointerCapture(gesture.pointerId)) {
      gesture.handle.releasePointerCapture(gesture.pointerId)
    }
  }

  const onDown = (event: PointerEvent) => {
    if (event.pointerType !== 'touch' && event.pointerType !== 'pen') return
    if (active) {
      cancel()
      return
    }
    const handle = event.target instanceof HTMLElement
      ? event.target.closest<HTMLElement>(`.${HANDLE_CLASS}`) : null
    const header = handle?.closest<HTMLElement>('th')
    const table = header?.closest<HTMLElement>('.el-table')
    if (!handle || !header || !table || !event.isPrimary) return
    if (header.closest('.unified-list-template') !== root.value) return
    // A touch on a grip must not also synthesize a native mouse drag or sort click.
    event.preventDefault()
    event.stopPropagation()
    const rect = header.getBoundingClientRect()
    const bodyCursor = document.body.style.cursor
    const headerCursor = header.style.cursor
    // Let Element Plus check resizable, grouped headers, border and last-column rules.
    document.body.style.cursor = ''
    mouse(header, 'mousemove', rect.right - 1, event.clientY)
    const canResize = document.body.style.cursor === 'col-resize'
    if (canResize) mouse(header, 'mousemove', rect.left + rect.width / 2, event.clientY)
    document.body.style.cursor = bodyCursor
    header.style.cursor = headerCursor
    if (!canResize) return

    const guide = document.createElement('div')
    guide.className = 'table-touch-column-resize-guide'
    guide.style.left = `${rect.right - table.getBoundingClientRect().left + table.scrollLeft}px`
    table.appendChild(guide)
    active = {
      pointerId: event.pointerId, handle, header, table,
      startX: event.clientX, edgeX: rect.right - 1, y: event.clientY,
      delta: 0, width: rect.width, bodyCursor, headerCursor, guide
    }
    handle.setPointerCapture(event.pointerId)
  }

  const onMove = (event: PointerEvent) => {
    if (!active || active.pointerId !== event.pointerId) return
    if (!active.header.isConnected) {
      cancel()
      return
    }
    event.preventDefault()
    active.delta = Math.max(MIN_COLUMN_WIDTH - active.width, event.clientX - active.startX)
    active.guide.style.left = `${active.edgeX + 1 + active.delta - active.table.getBoundingClientRect().left + active.table.scrollLeft}px`
  }

  const onUp = (event: PointerEvent) => {
    const gesture = active
    if (!gesture || gesture.pointerId !== event.pointerId) return
    onMove(event)
    if (!active) return
    event.preventDefault()
    // Commit through the existing resize path: layout, header-dragend and saved widths.
    // Until release only the guide moves, so cancellation never saves a partial drag.
    if (Math.abs(gesture.delta) >= 3 && gesture.header.isConnected) {
      mouse(gesture.header, 'mousemove', gesture.edgeX, gesture.y)
      mouse(gesture.header, 'mousedown', gesture.edgeX, gesture.y)
      mouse(document, 'mousemove', gesture.edgeX + gesture.delta, gesture.y)
      mouse(document, 'mouseup', gesture.edgeX + gesture.delta, gesture.y)
    }
    cancel()
  }

  const onCancel = (event: PointerEvent) => {
    if (active?.pointerId === event.pointerId) cancel()
  }

  const onClick = (event: MouseEvent) => {
    if (event.target instanceof Element && event.target.closest(`.${HANDLE_CLASS}`)) {
      event.preventDefault()
      event.stopPropagation()
    }
  }

  const scan = () => {
    frame = 0
    if (active && !active.header.isConnected) cancel()
    root.value?.querySelectorAll<HTMLElement>('.unified-list-template__table-shell .el-table--border .el-table__header-wrapper th.is-leaf:not(.gutter)').forEach(header => {
      if (header.closest('.unified-list-template') !== root.value) return
      if (!header.closest('.el-table')?.classList.contains('el-table--border')) return
      if (header.querySelector(`:scope > .${HANDLE_CLASS}`)) return
      const handle = document.createElement('span')
      handle.className = HANDLE_CLASS
      handle.setAttribute('aria-hidden', 'true')
      handle.title = '左右拖动调整列宽'
      header.classList.add(HEADER_CLASS)
      header.appendChild(handle)
    })
  }

  onMounted(() => {
    if (!root.value) return
    scan()
    observer = new MutationObserver(() => {
      if (!frame) frame = requestAnimationFrame(scan)
    })
    observer.observe(root.value, { childList: true, subtree: true })
    root.value.addEventListener('pointerdown', onDown, true)
    root.value.addEventListener('click', onClick, true)
    document.addEventListener('pointermove', onMove, { passive: false })
    document.addEventListener('pointerup', onUp)
    document.addEventListener('pointercancel', onCancel)
    root.value.addEventListener('lostpointercapture', onCancel)
    window.addEventListener('blur', cancel)
  })

  onBeforeUnmount(() => {
    observer?.disconnect()
    cancelAnimationFrame(frame)
    cancel()
    root.value?.removeEventListener('pointerdown', onDown, true)
    root.value?.removeEventListener('click', onClick, true)
    root.value?.removeEventListener('lostpointercapture', onCancel)
    document.removeEventListener('pointermove', onMove)
    document.removeEventListener('pointerup', onUp)
    document.removeEventListener('pointercancel', onCancel)
    root.value?.querySelectorAll(`.${HANDLE_CLASS}`).forEach(handle => handle.remove())
    root.value?.querySelectorAll(`.${HEADER_CLASS}`).forEach(header => header.classList.remove(HEADER_CLASS))
    window.removeEventListener('blur', cancel)
  })
}
