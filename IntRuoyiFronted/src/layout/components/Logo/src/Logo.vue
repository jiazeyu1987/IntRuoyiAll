<script lang="ts" setup>
import { computed, onMounted, ref, unref, watch } from 'vue'
import { RouterLink } from 'vue-router'
import { useAppStore } from '@/store/modules/app'
import { useDesign } from '@/hooks/web/useDesign'

defineOptions({ name: 'Logo' })

const props = defineProps({
  toggleHeader: { type: Boolean, default: false }
})

const { getPrefixCls } = useDesign()

const prefixCls = getPrefixCls('logo')

const appStore = useAppStore()

const show = ref(true)

const title = computed(() => appStore.getTitle)

const layout = computed(() => appStore.getLayout)

const collapse = computed(() => appStore.getCollapse)

onMounted(() => {
  if (unref(collapse)) show.value = false
})

watch(
  () => collapse.value,
  (collapse: boolean) => {
    if (unref(layout) === 'topLeft' || unref(layout) === 'cutMenu') {
      show.value = true
      return
    }
    if (!collapse) {
      setTimeout(() => {
        show.value = !collapse
      }, 400)
    } else {
      show.value = !collapse
    }
  }
)

watch(
  () => layout.value,
  (layout) => {
    if (layout === 'top' || layout === 'cutMenu') {
      show.value = true
    } else {
      if (unref(collapse)) {
        show.value = false
      } else {
        show.value = true
      }
    }
  }
)
</script>

<template>
  <div>
    <component
      :is="props.toggleHeader ? 'button' : RouterLink"
      :class="[
        prefixCls,
        layout !== 'classic' ? `${prefixCls}__Top` : '',
        'flex !h-[var(--logo-height)] items-center cursor-pointer pl-8px relative decoration-none overflow-hidden',
        { 'header-toggle': props.toggleHeader }
      ]"
      :to="props.toggleHeader ? undefined : '/'"
      :type="props.toggleHeader ? 'button' : undefined"
      :aria-expanded="props.toggleHeader ? appStore.headerVisible : undefined"
      :aria-label="
        props.toggleHeader ? (appStore.headerVisible ? '隐藏顶部栏' : '显示顶部栏') : undefined
      "
      :title="
        props.toggleHeader
          ? appStore.headerVisible
            ? '点击隐藏顶部栏'
            : '点击显示顶部栏'
          : undefined
      "
      @click="props.toggleHeader && appStore.toggleHeaderVisible()"
    >
      <span
        class="logo-icon-frame flex h-40px w-40px shrink-0 items-center justify-center overflow-hidden"
      >
        <img
          class="h-full w-full object-contain object-center"
          src="@/assets/imgs/sidebar-brand-logo.png"
          alt="瑛泰管理系统品牌图标"
        />
      </span>
      <div v-if="show" class="ml-18px text-16px font-700 text-[var(--logo-title-text-color)]">
        {{ title }}
      </div>
    </component>
  </div>
</template>

<style scoped>
.header-toggle {
  width: 100%;
  border: 0;
  background: transparent;
  text-align: left;
  font: inherit;
}

.header-toggle:focus-visible {
  outline: 2px solid var(--el-color-primary);
  outline-offset: -2px;
}
</style>
