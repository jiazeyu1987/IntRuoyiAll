<template>
  <div v-if="tiles.length" class="map">
    <button
      v-for="({ node, parent, x, y, w, h }, i) in tiles"
      :key="node.id"
      class="tile"
      :class="{ roomy: w >= 320 && h >= 215, linked: active === node.id }"
      @mouseenter="active = node.id"
      @mouseleave="active = ''"
      @focus="active = node.id"
      @blur="active = ''"
      :aria-label="node.name + ' ' + node.rows.length + ' 份'"
      :title="description(node, parent)"
      :style="{
        left: x / 9.24 + '%',
        top: y / 3.74 + '%',
        width: w / 9.24 + '%',
        height: h / 3.74 + '%',
        '--tone': colors[i % colors.length]
      }"
      @click="select(node)"
    >
      <template v-if="w >= 96 && h >= 85">
        <small v-if="w >= 320 && h >= 215" class="clip path">
          <svg viewBox="0 0 24 24" aria-hidden="true">
            <path
              d="M2 7V5a2 2 0 012-2h6l3 3h7a2 2 0 012 2v10a2 2 0 01-2 2H4a2 2 0 01-2-2Z"
              fill="currentColor"
              opacity=".55"
            />
            <rect x="2" y="8" width="20" height="12" rx="2" fill="currentColor" />
          </svg>
          {{ parent }}
        </small>
        <span class="clip">{{ node.name }}</span>
        <div class="share"
          ><strong>{{ node.rows.length.toLocaleString() }}<small v-if="w > 125"> 份</small></strong>
          <em v-if="h > 170">{{ percent(node.rows.length, root.rows.length) }}</em></div
        >
      </template>
      <strong v-else-if="w > 35 && h > 42">{{ node.rows.length }}</strong>
    </button>
  </div>
  <div v-else class="empty">此目录暂无现行文件</div>
  <div v-if="tiles.length" class="map-key">
    <button
      v-for="({ node, parent }, i) in tiles"
      :key="node.id"
      :title="description(node, parent)"
      :class="{ linked: active === node.id }"
      @mouseenter="active = node.id"
      @mouseleave="active = ''"
      @focus="active = node.id"
      @blur="active = ''"
      @click="select(node)"
    >
      <i :style="{ background: colors[i % colors.length] }"></i
      ><span class="clip">{{ node.name }}</span
      ><b>{{ node.rows.length }}</b>
    </button>
  </div>
</template>
<script setup lang="ts">
import { computed, ref } from 'vue'
import { folderTiles, percent, type Branch, type Group } from './model'
const props = defineProps<{ root: Branch; trail: Branch[] }>()
const emit = defineEmits<{ (e: 'open', group: Group): void; (e: 'filter', id: string): void }>()
const active = ref('')
const colors = ['var(--accent)', '#079c90', '#8265d7', '#e5892d', '#3986ae', '#ae537f']
const tiles = computed(() => folderTiles(props.root))
function description(node: Branch, parent: string) {
  const names = props.trail.map((n) => n.name)
  if (parent !== props.root.name) names.push(parent)
  const path = [...names, node.name].join(' / ')
  return (
    path + ' · ' + node.rows.length + ' 份 · ' + percent(node.rows.length, props.root.rows.length)
  )
}
function select(node: Branch) {
  if (node.children.length) emit('filter', node.id)
  else emit('open', node)
}
</script>
<style scoped>
.map {
  position: relative;
  flex: 1;
  min-height: 0;
}
.map .tile {
  position: absolute;
  border: 3px solid white;
  border-radius: 17px;
  color: color-mix(in srgb, var(--tone) 68%, #09172c);
  background: linear-gradient(
    125deg,
    color-mix(in srgb, var(--tone) 12%, white),
    color-mix(in srgb, var(--tone) 24%, white)
  );
  box-shadow: inset 0 0 0 1.5px color-mix(in srgb, var(--tone) 16%, transparent);
  display: flex;
  align-items: center;
  justify-content: center;
  flex-direction: column;
  overflow: hidden;
  gap: 6px;
}
@media (prefers-reduced-motion: no-preference) {
  .map .tile {
    transition: box-shadow 160ms;
  }
}
.map .tile.linked {
  box-shadow: inset 0 0 0 3px var(--tone);
}
.tile:focus-visible {
  outline-offset: -5px;
}
.tile .clip {
  max-width: 92%;
}
.tile span {
  font-size: 23px;
  font-weight: 600;
}
.tile strong {
  font:
    600 32px/1.15 'Segoe UI',
    sans-serif;
}
.tile small,
.tile em {
  font:
    normal 21px/1.4 'Microsoft YaHei',
    sans-serif;
}
.tile em {
  background: #ffffffa6;
  border-radius: 22px;
  padding: 3px 14px;
}
.map .roomy {
  padding: 14px 20px;
  gap: 10px;
}
.path svg {
  width: 28px;
  vertical-align: -6px;
  margin-right: 6px;
  color: var(--tone);
}
.roomy span {
  font-size: 35px;
}
.share {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}
.roomy .share {
  flex-direction: row;
  gap: 20px;
}
.roomy strong {
  font-size: 64px;
}
.roomy em {
  font-size: 24px;
  font-weight: 600;
}
.map-key .linked {
  color: var(--accent);
}
.map-key {
  display: flex;
  gap: 26px;
  overflow: auto;
  scrollbar-width: thin;
  margin-top: 16px;
  min-height: 41px;
}
.map-key button {
  flex: none;
  display: flex;
  align-items: center;
  gap: 9px;
  font-size: 20px;
  color: var(--muted);
}
.map-key span {
  max-width: 190px;
}
.map-key b {
  color: #132948;
}
.map-key i {
  width: 14px;
  height: 14px;
  border-radius: 4px;
}
</style>
