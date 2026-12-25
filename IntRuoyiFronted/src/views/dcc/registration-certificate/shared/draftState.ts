import { watch } from 'vue'
export interface DraftState { dirty: boolean; busy: boolean }
const files = new WeakMap<object, number>()
let nextFile = 0
export function draftFingerprint(value: unknown): string {
  return JSON.stringify(value, (_key, item) => {
    if (typeof Blob !== 'undefined' && item instanceof Blob) {
      if (!files.has(item)) files.set(item, ++nextFile)
      return { file: files.get(item), size: item.size, type: item.type }
    }
    return item
  })
}
/** 在异步原值回填结束后建立基线，直接观察模型，覆盖下拉、附件增删与程序化输入。 */
export function trackDraft(ready: () => boolean, busy: () => boolean, draft: () => unknown, notify: (state: DraftState) => void) {
  let baseline: string | undefined
  return watch(() => [ready(), busy(), draftFingerprint(draft())] as const, ([loaded, saving, current]) => {
    if (!loaded) baseline = undefined
    else baseline ??= current
    notify({ dirty: loaded && baseline !== current, busy: saving })
  }, { immediate: true, flush: 'post' })
}
