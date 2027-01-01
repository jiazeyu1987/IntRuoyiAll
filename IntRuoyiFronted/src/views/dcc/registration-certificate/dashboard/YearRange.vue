<template>
  <div class="year-range" role="group" aria-label="历史年度滑动窗口">
    <template v-if="reportMode">
      <span>{{ first }}</span>
      <input
        type="range"
        :min="first"
        :max="lastStart"
        :value="start"
        :disabled="first === lastStart"
        aria-label="向左展开历史年份"
        :aria-valuetext="start + ' 至 ' + end + ' 年'"
        @pointerdown="hold"
        @keydown.stop
        @input="onInput"
      />
      <span>{{ end }}</span>
    </template>
    <span v-else
      >对比基准　<b>{{ end }} 年</b></span
    >
    <button type="button" class="reset" v-if="end !== year || start !== year - 4" @click="reset"
      >回到近五年</button
    >
    <button
      v-if="first !== lastStart"
      type="button"
      :aria-label="stopped ? '继续年度滑动' : '暂停年度滑动'"
      :title="stopped ? '继续年度滑动' : '暂停年度滑动'"
      @click="toggle"
    >
      <Icon :icon="stopped ? 'ep:video-play' : 'ep:video-pause'" :size="19" />
    </button>
  </div>
</template>
<script setup lang="ts">
import { computed, ref, onMounted, onUnmounted, watch } from 'vue'
const props = defineProps<{
  start: number
  end: number
  reportMode?: boolean
  year: number
  years: number[]
  paused: boolean
}>()
const emit = defineEmits<{
  (e: 'change', start: number): void
  (e: 'drag', value: boolean): void
  (e: 'reset'): void
}>()
const first = computed(() => Math.min(props.year - 4, ...props.years))
const lastStart = computed(() => Math.max(first.value, props.end - 1))
const autoStart = computed(() => Math.max(first.value, props.end - 4))
const secondsPerStep = 4
const cycleSeconds = computed(() => (lastStart.value - first.value + 1) * secondsPerStep)
const stopped = ref(props.reportMode || props.end !== props.year)
let step = -1
let timer: number
let dragging = false
function schedule() {
  clearTimeout(timer)
  if (stopped.value || props.paused || dragging || first.value === autoStart.value) return
  timer = window.setTimeout(() => {
    if (!document.hidden) {
      if (props.start <= first.value) step = 1
      if (props.start >= autoStart.value) step = -1
      seek(props.start + step)
    } else schedule()
  }, secondsPerStep * 1000)
}
function seek(value: number) {
  const start = Math.min(lastStart.value, Math.max(first.value, value))
  emit('change', start)
  schedule()
}
function onInput(event: Event) {
  stop()
  seek(Number((event.target as HTMLInputElement).value))
}
function hold() {
  dragging = true
  emit('drag', true)
  clearTimeout(timer)
}
function release() {
  if (!dragging) return
  dragging = false
  emit('drag', false)
  schedule()
}
function stop() {
  stopped.value = true
  clearTimeout(timer)
}
function reset() {
  step = -1
  emit('reset')
  stopped.value = !!props.reportMode
  schedule()
}
function toggle() {
  stopped.value = !stopped.value
  schedule()
}
watch([first, lastStart, () => props.paused], schedule)
onMounted(() => {
  window.addEventListener('pointerup', release)
  window.addEventListener('pointercancel', release)
  schedule()
})
onUnmounted(() => {
  window.removeEventListener('pointerup', release)
  window.removeEventListener('pointercancel', release)
  clearTimeout(timer)
})
defineExpose({ seek, hold, release, cycleSeconds, stop })
</script>
<style scoped>
.year-range {
  display: flex;
  gap: 10px;
  align-items: center;
  margin-inline: 12px;
  color: #465f7e;
  font:
    14px/1.4 'Segoe UI',
    sans-serif;
  font-variant-numeric: tabular-nums;
}
.reset {
  font-size: 14px;
}
input {
  appearance: none;
  cursor: grab;
  width: clamp(136px, 12vw, 240px);
  margin: 0;
  background: linear-gradient(#dbe6f2, #dbe6f2) center / 100% 5px no-repeat;
  height: 32px;
  touch-action: pan-y;
}
input:active {
  cursor: grabbing;
}
input::-webkit-slider-thumb {
  appearance: none;
  width: 22px;
  height: 14px;
  border-radius: 5px;
  border: none;
  background: linear-gradient(
      90deg,
      transparent 0 35%,
      white 35% 44%,
      transparent 44% 56%,
      white 56% 65%,
      transparent 65%
    )
    center / 16px 8px no-repeat #2564bc;
}
input::-moz-range-thumb {
  width: 22px;
  height: 14px;
  border-radius: 5px;
  border: none;
  background: #2564bc;
}
input:disabled {
  opacity: 0.45;
  cursor: default;
}
button {
  display: grid;
  place-items: center;
  padding: 4px;
  color: #235ba9;
  background: none;
  cursor: pointer;
  border: none;
  border-radius: 5px;
}
button:hover {
  background: #edf4fb;
}
button:focus-visible,
input:focus-visible {
  outline: 2px solid #5484cc;
  outline-offset: 2px;
}
</style>
