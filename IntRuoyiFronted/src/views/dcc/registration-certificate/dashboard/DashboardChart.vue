<template>
  <div ref="root" role="img" :aria-label="label"></div>
</template>

<script setup lang="ts">
import echarts from '@/plugins/echarts'
import type { EChartsOption } from 'echarts'

const props = defineProps<{ label: string; option: EChartsOption }>()
const emit = defineEmits<{ select: [index: number, series: number] }>()
const root = ref<HTMLDivElement>()
let chart: ReturnType<typeof echarts.init> | undefined
let observer: ResizeObserver
function render() {
  chart?.setOption(props.option, { notMerge: true })
}
onMounted(() => {
  chart = echarts.init(root.value!)
  chart.on('click', ({ dataIndex, seriesIndex }) => {
    if (dataIndex != null && seriesIndex != null) emit('select', dataIndex, seriesIndex)
  })
  observer = new ResizeObserver(() => {
    if (root.value?.clientWidth) chart?.resize()
  })
  observer.observe(root.value!)
  render()
})
watch(() => props.option, render)
onBeforeUnmount(() => {
  observer.disconnect()
  chart?.dispose()
})
</script>
