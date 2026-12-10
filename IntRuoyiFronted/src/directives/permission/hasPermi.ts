import { watchEffect, type App } from 'vue'
import { requiresExplicitErpGrant } from '@/utils/erpDataPermission'
import { useUserStore } from '@/store/modules/user'

const { t } = useI18n() // 国际化

/** Keep Vue-owned nodes attached so reactive logout and component teardown remain safe. */
export function hasPermi(app: App<Element>) {
  const style = document.createElement('style')
  style.textContent = '[data-has-permi-denied] { display: none !important; }'
  document.head.appendChild(style)
  const states = new WeakMap<HTMLElement, { stop: () => void }>()
  const apply = (el: HTMLElement, value: unknown) => {
    if (!Array.isArray(value) || value.length === 0) {
      throw new Error(t('permission.hasPermission'))
    }
    const previous = states.get(el)
    previous?.stop()
    const stop = watchEffect(() => {
      if (hasPermission(value)) el.removeAttribute('data-has-permi-denied')
      else el.setAttribute('data-has-permi-denied', '')
    })
    states.set(el, { stop })
  }
  app.directive('hasPermi', {
    beforeMount: (el, binding) => apply(el, binding.value),
    updated: (el, binding) => apply(el, binding.value),
    beforeUnmount: (el) => {
      states.get(el)?.stop()
      states.delete(el)
    }
  })
}

/** 判断权限的方法 function */
const userStore = useUserStore()
const all_permission = '*:*:*'
export const hasPermission = (permission: string[]) => {
  return (
    permission.some((item) => userStore.permissions.has(item) ||
      (!requiresExplicitErpGrant(item) && userStore.permissions.has(all_permission)))
  )
}
