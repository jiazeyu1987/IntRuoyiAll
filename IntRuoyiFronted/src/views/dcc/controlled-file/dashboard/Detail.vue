<template>
  <dialog
    ref="modal"
    class="dcc-details"
    :class="{ drawer: group.versions }"
    @close="emit('close')"
    @click.self="modal?.close()"
  >
    <article v-if="group.versions">
      <header
        ><strong>可见版本记录 · {{ rows.length }} 条</strong
        ><button @click="modal?.close()">关闭 ×</button></header
      >
      <h2>{{ group.name }}</h2>
      <p>按系统上传时间倒序排列</p>
      <ol
        ><li v-for="f in rows" :key="f.id" :class="{ current: !f.archiveKind }">
          <div
            ><b>{{ f.version }}</b
            ><span>{{ f.archiveKind || '现行版本' }}</span></div
          >
          <time>{{ f.uploaded || '上传时间未记录' }}</time>
          <p>{{ f.changeKind === 'NEW' ? '首次上传' : '线下升版' }} · {{ f.number }}</p>
          <p v-if="f.name !== group.name">{{ f.name }}</p>
          <small>当前位置　{{ path(f) }}</small>
        </li></ol
      >
    </article>
    <article v-else>
      <header
        ><strong>{{ group.name }} · {{ rows.length }} 条</strong
        ><button @click="modal?.close()">关闭 ×</button></header
      >
      <input v-model="text" placeholder="搜索文件名、编号或版本" aria-label="搜索文件明细" />
      <div class="scroll">
        <table>
          <thead
            ><tr
              ><th>文件名称 / 编号</th><th>版本</th><th>操作</th><th>系统上传时间</th
              ><th>当前位置</th></tr
            ></thead
          >
          <tbody
            ><tr v-for="f in rows.slice((page - 1) * 25, page * 25)" :key="f.id">
              <td
                >{{ f.name }}<small>{{ f.number }}</small></td
              ><td>{{ f.version }}</td>
              <td
                >{{ f.changeKind === 'REVISION' ? '线下升版' : '首次上传'
                }}<small v-if="f.archiveKind">{{ f.archiveKind }}</small></td
              >
              <td>{{ f.uploaded || '未记录' }}</td
              ><td>{{ path(f) }}</td>
            </tr></tbody
          >
        </table>
        <p v-if="!rows.length">没有符合条件的记录</p>
      </div>
      <footer
        ><button :disabled="page <= 1" @click="page--">上一页</button>{{ page }} / {{ total
        }}<button :disabled="page >= total" @click="page++">下一页</button></footer
      >
    </article>
  </dialog>
</template>
<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import type { Group, Entry, Report } from './model'
const props = defineProps<{ group: Group; report: Report }>()
const emit = defineEmits<{ (e: 'close'): void }>()
const modal = ref<HTMLDialogElement>()
onMounted(() => modal.value!.showModal())
const text = ref(''),
  page = ref(1)
const rows = computed(() =>
  props.group.rows.filter((f) =>
    [f.name, f.number, f.version].join(' ').toLowerCase().includes(text.value.trim().toLowerCase())
  )
)
const total = computed(() => Math.max(1, Math.ceil(rows.value.length / 25)))
watch(text, () => (page.value = 1))
const folders = computed(() => new Map(props.report.folders.map((f) => [f.id, f])))
function path(f: Entry) {
  let id = f.folder
  const names: string[] = []
  const seen = new Set<string>()
  while (id && id !== '0' && !seen.has(id)) {
    seen.add(id)
    const folder = folders.value.get(id)
    if (!folder) break
    names.unshift(folder.name)
    id = folder.parent
  }
  if (f.archiveKind) names.unshift('作废文件夹')
  return names.join(' / ')
}
</script>
<style scoped>
.dcc-details {
  position: fixed;
  inset: 0;
  margin: auto;
  padding: 0;
  width: min(1100px, 92vw);
  border: none;
  border-radius: 14px;
  color: #183453;
  background: white;
  text-align: left;
  font:
    15px/1.6 'Microsoft YaHei',
    sans-serif;
}
.dcc-details::backdrop {
  background: #0b213c69;
}
article {
  padding: 24px;
}
header,
footer {
  display: flex;
  align-items: center;
  gap: 16px;
  justify-content: space-between;
}
header {
  font-size: 19px;
}
footer {
  justify-content: flex-end;
  padding-top: 14px;
}
button,
input {
  background: white;
  color: #155fac;
  border: 1px solid #c4d6e6;
  border-radius: 6px;
  padding: 6px 14px;
  font-size: 14px;
  cursor: pointer;
}
button:disabled {
  opacity: 0.45;
}
input {
  width: 320px;
  margin: 18px 0;
  cursor: text;
}
.scroll {
  max-height: 58vh;
  overflow: auto;
}
table {
  width: 100%;
  border-collapse: collapse;
  text-align: left;
}
th {
  background: #eef5fb;
  position: sticky;
  top: 0;
  white-space: nowrap;
}
th,
td {
  padding: 11px;
  border-bottom: 1px solid #e8eff7;
  max-width: 320px;
  overflow-wrap: anywhere;
}
small {
  display: block;
  color: #5a7690;
}

.drawer {
  margin: 0 0 0 auto;
  width: min(500px, 94vw);
  height: 100dvh;
  max-height: 100dvh;
  border-radius: 18px 0 0 18px;
  overflow: auto;
  overflow-wrap: anywhere;
}
.drawer article {
  padding: 32px;
}
.drawer h2 {
  margin: 28px 0 3px;
  font-size: 20px;
}
.drawer p {
  margin: 4px 0;
  color: #60738c;
}
.drawer ol {
  margin: 34px 0 0 9px;
  list-style: none;
  padding: 0;
}
.drawer li {
  position: relative;
  border-left: 2px solid #dfe7f1;
  padding: 0 0 32px 26px;
}
.drawer li:last-child {
  border-color: transparent;
}
.drawer li:before {
  content: '';
  position: absolute;
  background: white;
  border: 3px solid #9bacc1;
  left: -9px;
  top: 7px;
  width: 10px;
  height: 10px;
  border-radius: 50%;
  box-sizing: content-box;
}
.drawer li.current:before {
  border-color: #295ede;
  background: #295ede;
  box-shadow: 0 0 0 5px #e9f1ff;
}
.drawer b {
  font-size: 20px;
}
.drawer span {
  background: #f0f3f8;
  color: #536b85;
  border-radius: 6px;
  padding: 4px 10px;
  margin-left: 14px;
  font-size: 14px;
}
.drawer .current span {
  color: #1750cc;
  background: #e9f1ff;
}
.drawer time {
  display: block;
  margin-top: 6px;
  font-variant-numeric: tabular-nums;
}
.drawer small {
  font-size: 14px;
}
</style>
