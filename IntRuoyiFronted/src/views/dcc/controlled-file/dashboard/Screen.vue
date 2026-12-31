<template>
  <div ref="box" class="screen">
    <div
      class="canvas"
      :inert="present ? true : undefined"
      :style="{ transform: 'scale(' + zoom + ')' }"
    >
      <div
        v-for="(block, i) in blocks"
        :key="block.page + block.part + i"
        class="block"
        :style="position(block)"
      >
        <Panel
          :block="block"
          :report="report"
          :updated="updated"
          :stats="stats"
          :scope="scopes[page]"
          :present="present"
          @filter="scopes[page] = $event"
          @open="emit('open', $event)"
        />
      </div>
    </div>
  </div>
</template>
<script setup lang="ts">
import { computed, ref, onMounted, onBeforeUnmount } from 'vue'
import Panel from './Panel.vue'
import { layout, summarize, type Report, type Group, type Block, type Page } from './model'
const props = defineProps<{
  report: Report
  updated: string
  page: Page
  design?: Block[]
  present?: boolean
}>()
const emit = defineEmits<{ (e: 'open', group: Group): void }>()
const box = ref<HTMLElement>()
const scopes = ref({ qms: '', archive: '' })
const zoom = ref(1)
const observer = new ResizeObserver(([e]) => {
  zoom.value = e.contentRect.width / 1920
})
onMounted(() => observer.observe(box.value!))
onBeforeUnmount(() => observer.disconnect())
const blocks = computed(() => props.design ?? layout(props.page))
const stats = computed(() => summarize(props.report, props.page === 'qms' ? scopes.value.qms : ''))
function position(b: Block) {
  const base = layout(b.page).find((p) => p.part === b.part)!
  return {
    left: b.x + 'px',
    top: b.y + 'px',
    width: base.w + 'px',
    height: base.h + 'px',
    transform: 'scale(' + b.w / base.w + ',' + b.h / base.h + ')'
  }
}
</script>
<style scoped>
.screen {
  width: 100%;
  aspect-ratio: 16/9;
  overflow: hidden;
  background: #f4f7fb;
}
.canvas {
  position: relative;
  width: 1920px;
  height: 1080px;
  transform-origin: 0 0;
}
.block {
  position: absolute;
  transform-origin: 0 0;
}
</style>
