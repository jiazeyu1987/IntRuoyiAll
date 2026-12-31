<template>
  <div class="folders">
    <div class="scroll">
      <div
        v-for="{ node, depth, direct } in lines"
        :key="node.id"
        class="line"
        :class="{ chosen: scope === node.id }"
        :style="{ '--indent': Math.min(depth, 6) * 32 + 'px' }"
      >
        <button
          v-if="node.children.length"
          class="fold"
          :aria-expanded="expanded(node)"
          :aria-label="(expanded(node) ? '收起' : '展开') + node.name"
          @click="states[node.id] = !expanded(node)"
          >›</button
        >
        <button
          class="row"
          :title="
            node.name +
            ' · ' +
            node.rows.length +
            ' 份 · ' +
            percent(node.rows.length, root.rows.length)
          "
          :aria-pressed="scope === node.id"
          @click="emit('filter', scope === node.id ? '' : node.id)"
        >
          <span class="name"
            ><i :class="{ direct }"></i><span class="clip">{{ node.name }}</span></span
          >
          <span class="track"
            ><i
              :style="{
                width: percent(node.rows.length, root.rows.length),
                background: scope === node.id ? '#008576' : undefined
              }"
            ></i
          ></span>
          <span class="percent">{{ percent(node.rows.length, root.rows.length) }}</span
          ><b>{{ node.rows.length.toLocaleString() }}</b>
        </button>
      </div>
      <div v-if="!lines.length" class="empty">暂无目录或文件</div>
    </div>
  </div>
</template>
<script setup lang="ts">
import { computed, reactive } from 'vue'
import { percent, directBranch, type Branch } from './model'
const props = defineProps<{ root: Branch; scope?: string }>()
const emit = defineEmits<{ (e: 'filter', id: string): void }>()
const states = reactive<Record<string, boolean>>({})
const expanded = (node: Branch) => states[node.id]
const lines = computed(() => {
  const list: { node: Branch; depth: number; direct: boolean }[] = []
  function add(parent: Branch, depth: number) {
    for (const node of parent.children) {
      list.push({ node, depth, direct: false })
      if (node.children.length && expanded(node)) add(node, depth + 1)
    }
    if (parent.direct.length)
      list.push({
        node: directBranch(parent),
        depth,
        direct: true
      })
  }
  add(props.root, 0)
  return list
})
</script>
<style scoped>
.folders {
  display: flex;
  flex-direction: column;
  min-height: 0;
  flex: 1;
}
.scroll {
  overflow: auto;
  flex: 1;
  scrollbar-width: thin;
  scrollbar-color: #bdcde4 #f6f8fc;
}
.percent,
.row b {
  text-align: right;
}
.line {
  position: relative;
  border-bottom: 1px solid #edf1f7;
}

.name {
  display: flex;
  align-items: center;
  gap: 14px;
  min-width: 0;
  padding-left: calc(var(--indent) + 36px);
  padding-right: 16px;
}
.name i {
  flex: none;
  position: relative;
  width: 28px;
  height: 19px;
  border-radius: 4px;
  background: #96bcff;
  box-shadow: 0 -4px var(--primary);
}
.name i:not(.direct):before {
  content: '';
  position: absolute;
  top: -8px;
  left: 0;
  width: 13px;
  height: 5px;
  border-radius: 3px;
  background: var(--primary);
}
.name .direct {
  width: 20px;
  height: 24px;
  background: #e0ecff;
  border: 2px solid #88aff2;
  box-shadow: none;
}
.line .fold {
  position: absolute;
  left: var(--indent);
  height: 79px;
  width: 48px;
  text-align: center;
  color: var(--muted);
  font-size: 32px;
}
.fold[aria-expanded='true'] {
  transform: rotate(90deg);
  height: 48px;
  top: 15px;
}
.track {
  height: 12px;
  background: #edf2f8;
  border-radius: 8px;
  overflow: hidden;
}
.track i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--primary);
  max-width: 100%;
}
.percent {
  color: var(--muted);
  font-size: 21px;
}
.row b {
  font-size: 26px;
}
.line .row {
  display: grid;
  width: 100%;
  align-items: center;
  height: 125px;
  grid-template-columns: 1fr 104px 85px;
  grid-template-rows: 56px 20px;
  padding: 20px 18px 10px 0;
}
.track {
  grid-column: 1/-1;
  grid-row: 2;
  margin-left: calc(var(--indent) + 36px);
}
.chosen {
  background: #eef5ff;
}
</style>
