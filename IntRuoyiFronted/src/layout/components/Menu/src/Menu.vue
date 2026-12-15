<script lang="tsx">
import { PropType } from 'vue'
import { ElMenu, ElScrollbar } from 'element-plus'
import { useAppStore } from '@/store/modules/app'
import { usePermissionStore } from '@/store/modules/permission'
import { useRenderMenuItem } from './components/useRenderMenuItem'
import { isUrl } from '@/utils/is'
import { useDesign } from '@/hooks/web/useDesign'
import { LayoutType } from '@/types/layout'
import ReleaseInfoDock from '@/components/ReleaseInfoDock/ReleaseInfoDock.vue'
import { invalidateWorkbenchContext, registerWorkbenchFocusRefresh } from '@/workbench/queryContext'
import {
  hasApprovalTodoBadgeRoute,
  useApprovalTodoBadgeStore
} from '@/store/modules/approvalTodoBadge'
import {
  hasProfileWorkbenchTodoBadgeRoute,
  useProfileWorkbenchTodoBadgeStore
} from '@/store/modules/profileWorkbenchTodoBadge'

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('menu')

export default defineComponent({
  // eslint-disable-next-line vue/no-reserved-component-names
  name: 'Menu',
  props: {
    menuSelect: {
      type: Function as PropType<(index: string) => void>,
      default: undefined
    }
  },
  setup(props) {
    const appStore = useAppStore()

    const layout = computed(() => appStore.getLayout)

    const { push, currentRoute } = useRouter()

    const permissionStore = usePermissionStore()
    const approvalTodoBadgeStore = useApprovalTodoBadgeStore()
    const profileWorkbenchTodoBadgeStore = useProfileWorkbenchTodoBadgeStore()

    const reportApprovalTodoBadgeError = (error: unknown) => {
      console.error('审批待办数量加载失败', error)
    }

    const loadApprovalTodoBadge = () => {
      if (!hasApprovalTodoBadgeRoute(permissionStore.getRouters)) {
        return
      }
      void approvalTodoBadgeStore.ensureTodoTotalLoaded().catch(reportApprovalTodoBadgeError)
    }

    const reportProfileWorkbenchTodoBadgeError = (error: unknown) => {
      const code = (error as { code?: unknown } | null)?.code
      console.error('个人工作台待处理数量加载失败', Number.isSafeInteger(code) ? code : 'WORKBENCH_REQUEST_FAILED')
    }

    const loadProfileWorkbenchTodoBadge = () => {
      if (!hasProfileWorkbenchTodoBadgeRoute(permissionStore.getRouters)) {
        return
      }
      void profileWorkbenchTodoBadgeStore
        .ensureTodoTotalLoaded()
        .catch(reportProfileWorkbenchTodoBadgeError)
    }

    const menuMode = computed((): 'vertical' | 'horizontal' => {
      // 竖
      const vertical: LayoutType[] = ['classic', 'topLeft', 'cutMenu']

      if (vertical.includes(unref(layout))) {
        return 'vertical'
      } else {
        return 'horizontal'
      }
    })

    const routers = computed(() =>
      unref(layout) === 'cutMenu' ? permissionStore.getMenuTabRouters : permissionStore.getRouters
    )

    const collapse = computed(() => appStore.getCollapse)

    const uniqueOpened = computed(() => appStore.getUniqueOpened)

    const activeMenu = computed(() => {
      const { meta, path } = unref(currentRoute)
      // if set path, the sidebar will highlight the path you set
      if (meta.activeMenu) {
        return meta.activeMenu as string
      }
      return path
    })

    const menuSelect = (index: string) => {
      if (props.menuSelect) {
        props.menuSelect(index)
      }
      // 自定义事件
      if (isUrl(index)) {
        window.open(index)
      } else {
        push(index)
      }
    }

    onMounted(() => {
      loadApprovalTodoBadge()
      loadProfileWorkbenchTodoBadge()
    })

    const releaseFocusRefresh = registerWorkbenchFocusRefresh(false, () => {
      if (!hasProfileWorkbenchTodoBadgeRoute(permissionStore.getRouters)) return
      invalidateWorkbenchContext()
      loadProfileWorkbenchTodoBadge()
    })
    onBeforeUnmount(releaseFocusRefresh)

    watch(
      () => permissionStore.getRouters,
      () => {
        loadApprovalTodoBadge()
        loadProfileWorkbenchTodoBadge()
      },
      { deep: true }
    )

    const renderMenuWrap = () => {
      if (unref(layout) === 'top') {
        return renderMenu()
      } else {
        return <ElScrollbar>{renderMenu()}</ElScrollbar>
      }
    }

    const renderMenu = () => {
      return (
        <ElMenu
          defaultActive={unref(activeMenu)}
          mode={unref(menuMode)}
          collapse={
            unref(layout) === 'top' || unref(layout) === 'cutMenu' ? false : unref(collapse)
          }
          uniqueOpened={unref(layout) === 'top' ? false : unref(uniqueOpened)}
          backgroundColor="var(--left-menu-bg-color)"
          textColor="var(--left-menu-text-color)"
          activeTextColor="var(--left-menu-text-active-color)"
          popperClass={
            unref(menuMode) === 'vertical'
              ? `${prefixCls}-popper--vertical`
              : `${prefixCls}-popper--horizontal`
          }
          onSelect={menuSelect as any}
        >
          {{
            default: () => {
              const { renderMenuItem } = useRenderMenuItem()
              return renderMenuItem(unref(routers))
            }
          }}
        </ElMenu>
      )
    }

    return () => (
      <div
        id={prefixCls}
        class={[
          `${prefixCls} ${prefixCls}__${unref(menuMode)}`,
          'h-[100%] overflow-hidden flex flex-col bg-[var(--left-menu-bg-color)]',
          {
            'w-[var(--left-menu-min-width)]': unref(collapse) && unref(layout) !== 'cutMenu',
            'w-[var(--left-menu-max-width)]': !unref(collapse) && unref(layout) !== 'cutMenu'
          }
        ]}
      >
        <div class="min-h-0 flex-1">{renderMenuWrap()}</div>
        {unref(menuMode) === 'vertical' ? (
          <div class="release-info-menu-footer">
            <ReleaseInfoDock collapsed={unref(collapse)} />
          </div>
        ) : undefined}
      </div>
    )
  }
})
</script>

<style lang="scss" scoped>
$prefix-cls: #{$namespace}-menu;

.#{$prefix-cls} {
  position: relative;
  transition: width var(--transition-time-02);

  .release-info-menu-footer {
    flex: 0 0 auto;
    border-top: 1px solid rgb(255 255 255 / 10%);
  }

  :deep(.#{$elNamespace}-menu) {
    width: 100% !important;
    border-right: none;

    // 设置选中时子标题的颜色
    .is-active {
      & > .#{$elNamespace}-sub-menu__title {
        color: var(--left-menu-text-active-color) !important;
      }
    }

    // 统一菜单字体
    .#{$elNamespace}-sub-menu__title,
    .#{$elNamespace}-menu-item,
    .#{$prefix-cls}__title {
      font-family: var(--app-fixed-tab-font-family);
      font-synthesis-weight: none;
      font-weight: var(--app-fixed-tab-font-weight);
    }

    // hover 背景只作用于完整菜单行，避免标题子元素覆盖选中背景
    .#{$elNamespace}-sub-menu__title,
    .#{$elNamespace}-menu-item {
      &:hover {
        color: var(--left-menu-text-active-color) !important;
        background-color: var(--left-menu-bg-color) !important;
      }
    }

    // 设置选中时的高亮背景和高亮颜色
    .#{$elNamespace}-menu-item.is-active {
      color: var(--left-menu-text-active-color) !important;
      background-color: var(--left-menu-bg-active-color) !important;

      &:hover {
        background-color: var(--left-menu-bg-active-color) !important;
      }
    }

    .#{$elNamespace}-menu-item.is-active {
      position: relative;
    }

    // 设置子菜单的背景颜色
    .#{$elNamespace}-menu {
      .#{$elNamespace}-sub-menu__title,
      .#{$elNamespace}-menu-item:not(.is-active) {
        background-color: var(--left-menu-bg-light-color) !important;
      }
    }

    .approval-menu-title {
      display: inline-flex;
      align-items: center;
      min-width: 0;
      max-width: 100%;
      vertical-align: middle;
    }

    .approval-menu-title__text {
      flex: 0 1 auto;
    }

    .approval-todo-badge {
      display: inline-flex;
      flex: 0 0 auto;
      align-items: center;
      justify-content: center;
      min-width: 24px;
      max-width: none;
      height: 18px;
      padding: 0 6px;
      margin-left: 6px;
      overflow: visible;
      color: #1677ff;
      font-size: 12px;
      font-weight: 600;
      line-height: 18px;
      white-space: nowrap;
      background: #e8f2ff;
      border: 1px solid #c7ddff;
      border-radius: 9px;
      box-sizing: border-box;
    }

    .personal-workbench-todo-badge {
      @extend .approval-todo-badge;
    }
  }

  // 折叠时的最小宽度
  :deep(.#{$elNamespace}-menu--collapse) {
    width: var(--left-menu-min-width);

    & > .is-active,
    & > .is-active > .#{$elNamespace}-sub-menu__title {
      position: relative;
      background-color: var(--left-menu-collapse-bg-active-color) !important;
    }
  }

  // 折叠动画的时候，就需要把文字给隐藏掉
  :deep(.horizontal-collapse-transition) {
    // transition: 0s width ease-in-out, 0s padding-left ease-in-out, 0s padding-right ease-in-out !important;
    .#{$prefix-cls}__title {
      display: none;
    }
  }

  // 垂直菜单
  &__vertical {
    :deep(.#{$elNamespace}-menu--vertical) {
      &:not(.#{$elNamespace}-menu--collapse) .#{$elNamespace}-sub-menu__title,
      .#{$elNamespace}-menu-item {
        padding-right: 0;
      }
    }
  }

  // 水平菜单
  &__horizontal {
    height: calc(var(--top-tool-height)) !important;

    :deep(.#{$elNamespace}-menu--horizontal) {
      height: calc(var(--top-tool-height));
      border-bottom: none;
      // 重新设置底部高亮颜色
      & > .#{$elNamespace}-sub-menu.is-active {
        .#{$elNamespace}-sub-menu__title {
          border-bottom-color: var(--el-color-primary) !important;
        }
      }

      .#{$elNamespace}-menu-item.is-active {
        position: relative;

        &::after {
          display: none !important;
        }
      }

      .#{$prefix-cls}__title {
        /* stylelint-disable-next-line */
        max-height: calc(var(--top-tool-height) - 2px) !important;
        /* stylelint-disable-next-line */
        line-height: calc(var(--top-tool-height) - 2px);
      }
    }
  }
}
</style>

<style lang="scss">
$prefix-cls: #{$namespace}-menu-popper;

.#{$prefix-cls}--vertical,
.#{$prefix-cls}--horizontal {
  // 设置选中时子标题的颜色
  .is-active {
    & > .el-sub-menu__title {
      color: var(--left-menu-text-active-color) !important;
    }
  }

  // 统一菜单字体
  .el-sub-menu__title,
  .el-menu-item,
  .v-menu__title {
    font-family: var(--app-fixed-tab-font-family);
    font-synthesis-weight: none;
    font-weight: var(--app-fixed-tab-font-weight);
  }

  // hover 背景只作用于完整菜单行，避免标题子元素覆盖选中背景
  .el-sub-menu__title,
  .el-menu-item {
    &:hover {
      color: var(--left-menu-text-active-color) !important;
      background-color: var(--left-menu-bg-color) !important;
    }
  }

  // 设置选中时的高亮背景
  .el-menu-item.is-active {
    position: relative;
    background-color: var(--left-menu-bg-active-color) !important;

    &:hover {
      background-color: var(--left-menu-bg-active-color) !important;
    }
  }
}
</style>
