import { nextTick, type ObjectDirective } from 'vue'
import { displayDecimal } from '@/utils/decimalDisplay'

// el-input-number 的 precision 同时控制写回精度。仅在失焦时缩短显示，编辑时恢复完整值。
const original = new WeakMap<HTMLInputElement, string>()

function showRounded(input: HTMLInputElement) {
  if (input === document.activeElement || !input.isConnected) return
  const value = input.value
  const text = displayDecimal(value)
  if (value !== text) {
    original.set(input, value)
    input.value = text
  } else if (displayDecimal(original.get(input)) !== value) {
    original.delete(input)
  }
}

function restore(input: HTMLInputElement) {
  const value = original.get(input)
  if (value === undefined) return
  original.delete(input)
  input.value = value
}

function edit(this: HTMLInputElement) {
  if (original.has(this)) {
    restore(this)
    this.select()
  }
}

function finish(this: HTMLInputElement) {
  nextTick(() => showRounded(this))
}

const numberInput = (el: HTMLElement) =>
  el instanceof HTMLInputElement ? el : el.querySelector('input')!

export const vDecimalDisplay: ObjectDirective<HTMLElement> = {
  mounted(el) {
    const input = numberInput(el)
    input.addEventListener('focus', edit)
    input.addEventListener('blur', finish)
    nextTick(() => showRounded(input))
  },
  beforeUpdate(el) {
    // 原生输入框可能复用于下一条测量记录，先恢复再让 Vue 更新绑定。
    if (el instanceof HTMLInputElement) restore(el)
  },
  updated(el) {
    showRounded(numberInput(el))
  },
  beforeUnmount(el) {
    const input = numberInput(el)
    input.removeEventListener('focus', edit)
    input.removeEventListener('blur', finish)
  }
}
