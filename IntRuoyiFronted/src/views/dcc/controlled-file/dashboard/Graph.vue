<template><div ref="container" class="graph"></div></template>
<script setup lang="ts">
import { onMounted, onBeforeUnmount, ref, watch } from 'vue'
import { init, use, type ECharts } from 'echarts/core'
import { BarChart } from 'echarts/charts'
import { GridComponent, TooltipComponent } from 'echarts/components'
import { CanvasRenderer } from 'echarts/renderers'
use([BarChart, GridComponent, TooltipComponent, CanvasRenderer])
const props = defineProps<{ option: object }>()
const emit = defineEmits<{ (e: 'pick', item: any): void }>()
const container = ref<HTMLElement>()
let chart: ECharts | undefined
function draw() {
  chart?.setOption(
    {
      animation: !window.matchMedia('(prefers-reduced-motion: reduce)').matches,
      animationDuration: 300,
      textStyle: { fontFamily: 'Microsoft YaHei, sans-serif' },
      tooltip: {
        renderMode: 'richText',
        confine: true,
        textStyle: { fontSize: 19 },
        backgroundColor: '#fff'
      },
      ...props.option
    },
    true
  )
}
onMounted(() => {
  chart = init(container.value!)
  chart.on('click', (value) => emit('pick', value))
  draw()
})
watch(() => props.option, draw)
onBeforeUnmount(() => chart?.dispose())
</script>
<style scoped>
.graph {
  width: 100%;
  flex: 1;
  min-height: 0;
}
</style>
