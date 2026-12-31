<template>
  <section
    class="dcc-pane"
    :class="[block.page, block.part, { showcase: present }]"
    :style="{ '--accent': block.accent }"
  >
    <template v-if="block.part === 'header'">
      <span v-if="!present" tabindex="0" class="info" :aria-label="explanation"
        >i<span role="tooltip">{{ explanation }}</span></span
      >
      <time>更新于 {{ updated }}</time>
    </template>
    <div v-else-if="!allowed" class="empty"
      >无{{ archivePanel ? '作废目录' : 'QMS 文件' }}查看权限</div
    >
    <template v-else-if="block.part === 'metrics'">
      <button v-if="archive" class="total" @click="open(selection)">
        <h2>{{ block.title }}</h2
        ><strong>{{ selection.rows.length.toLocaleString() }}</strong> 份
        <span class="clip">{{ scope ? selection.name : '全部可见归档文件' }}</span>
      </button>
      <div v-else class="summary">
        <div class="heading"
          ><h2>{{ block.title }}</h2>
          <div v-if="scope" class="crumbs" :title="stats.trail.map((n) => n.name).join(' / ')">
            <span v-if="present" class="clip">{{
              stats.trail.map((n) => n.name).join(' / ') || '所选目录已不可用'
            }}</span
            ><template v-else
              ><button
                v-for="(n, i) in stats.trail"
                :key="n.id"
                :aria-current="i === stats.trail.length - 1 ? 'location' : undefined"
                @click="emit('filter', i ? n.id : '')"
                >{{ n.name }}</button
              ><span v-if="!stats.selected">目录已变更，请清除筛选</span></template
            > </div
          ><button v-if="scope && !present" @click="emit('filter', '')">清除筛选 ×</button></div
        >
        <div
          :class="[
            'figures',
            {
              compact: stats.current.length >= 1000 || stats.metrics.archive[0].rows.length >= 1000
            }
          ]"
        >
          <button @click="open({ name: stats.selected?.name || block.title, rows: stats.current })">
            <svg class="metric-icon" viewBox="0 0 24 24" aria-hidden="true">
              <path
                d="M5 4a2 2 0 012-2h7l5 5v13a2 2 0 01-2 2H7a2 2 0 01-2-2ZM14 2v6h5M9 12h6M9 16h4"
              />
            </svg>
            <span
              ><strong>{{ stats.current.length.toLocaleString() }}</strong> 份</span
            ></button
          >
          <button
            v-for="(m, i) in stats.metrics.archive.slice(0, 2)"
            :key="m.name"
            @click="open(m)"
          >
            <svg class="metric-icon" viewBox="0 0 24 24" aria-hidden="true">
              <path
                v-if="i"
                d="M9 3h10a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2ZM3 8v11a2 2 0 0 0 2 2h10M11 8h6M11 12h4"
              />
              <path
                v-else
                d="M4 11a8 8 0 0 1 14-4l2 2m0-5v5h-5M20 13a8 8 0 0 1-14 4l-2-2m0 5v-5h5"
              />
            </svg>
            <span
              ><span class="metric-name">{{ m.name }}</span
              ><b>{{ m.rows.length.toLocaleString() }}</b> {{ i ? '份' : '次' }}</span
            ></button
          >
        </div>
      </div>
    </template>
    <template v-else-if="block.part === 'tree'">
      <div class="heading">
        <h2>{{ block.title }}</h2>
        <span class="total-label"
          >共 {{ (archive ? root.rows : stats.current).length.toLocaleString() }} 份</span
        >
      </div>
      <template v-if="!archive">
        <FolderMap
          v-if="stats.selected"
          :root="stats.selected"
          :trail="stats.trail"
          @open="open"
          @filter="emit('filter', $event)"
        />
        <div v-else class="empty">所选目录已不可用</div>
      </template>
      <FolderPanel v-else :root="root" :scope="scope" @filter="emit('filter', $event)" />
    </template>
    <Activity
      v-else-if="block.part === 'trend'"
      :stats="stats"
      :title="block.title"
      :present="present"
      @open="open"
    />
    <template v-else-if="block.part === 'methods'">
      <div class="heading">
        <h2>{{ block.title }}</h2>
        <button v-if="scope && !present" class="clip" @click="emit('filter', '')"
          >{{ selection.name }} · {{ selection.rows.length }} 份　×</button
        >
      </div>
      <div v-if="selection.rows.length" class="methods-list">
        <button v-for="m in methods" :key="m.name" @click="open(m)">
          <span
            class="ring"
            :style="{ '--tone': m.color, '--share': percent(m.rows.length, selection.rows.length) }"
          >
            <b>{{ percent(m.rows.length, selection.rows.length) }}</b>
          </span>
          <span
            >{{ m.name
            }}<span class="value"
              ><b>{{ m.rows.length.toLocaleString() }}</b> 份</span
            ></span
          >
        </button>
      </div>
      <div v-else class="empty">该位置暂无归档文件</div>
    </template>
    <template v-else-if="block.part === 'recent'">
      <div class="heading"
        ><h2>{{ block.title }}</h2
        ><button
          v-if="!present && stats.activity.length"
          class="total-label"
          title="查看全部文件动态"
          @click="open({ name: block.title, rows: stats.activity })"
          >共 {{ stats.activity.length.toLocaleString() }} 条</button
        ></div
      >
      <div v-if="!stats.activity.length" class="empty">暂无上传记录</div>
      <div class="timeline">
        <template v-for="(f, i) in stats.activity.slice(0, 5)" :key="f.id">
          <div v-if="!i || day(f) !== day(stats.activity[i - 1])" class="date">{{ day(f) }}</div>
          <button :class="{ revision: f.changeKind === 'REVISION' }" @click="history(f)">
            <i></i><span class="clip" :title="f.name">{{ f.name }}</span
            ><span>{{ f.version }}</span
            ><em>{{ f.changeKind === 'NEW' ? '首次上传' : '线下升版' }}</em>
          </button></template
        ></div
      >
    </template>
    <template v-else-if="block.part === 'ranking'">
      <div class="heading"
        ><h2>{{ block.title }}</h2>
        <button v-for="m in stats.metrics.archive.slice(0, 2)" :key="m.name" @click="open(m)"
          >{{ m.name }} {{ m.rows.length }}{{ m.name === '涉及文件' ? ' 份' : ' 次' }}</button
        ></div
      >
      <div class="rank-head"
        ><span>文件名称</span><span>最近升版版本</span><span>系统上传日期</span
        ><span>升版次数</span></div
      >
      <div v-if="!stats.ranking.length" class="empty">暂无线下升版记录</div>
      <div class="rank-list"
        ><button v-for="rows in stats.ranking" :key="rows[0].master" @click="history(rows[0])">
          <span class="clip" :title="rows[0].name">{{ rows[0].name }}</span
          ><span>{{ rows[0].version }}</span
          ><span>{{ day(rows[0]) }}</span>
          <b
            ><i><i :style="{ width: percent(rows.length, stats.ranking[0].length) }"></i></i
            >{{ rows.length }}</b
          ></button
        ></div
      >
    </template>
  </section>
</template>
<script setup lang="ts">
import FolderMap from './FolderMap.vue'
import { computed } from 'vue'
import Activity from './Activity.vue'
import FolderPanel from './FolderPanel.vue'
import {
  hierarchy,
  percent,
  type Entry,
  type Report,
  type Block,
  type Group,
  type Stats,
  type Branch
} from './model'
const props = defineProps<{
  block: Block
  report: Report
  stats: Stats
  updated: string
  scope?: string
  present?: boolean
}>()
const emit = defineEmits<{ (e: 'open', group: Group): void; (e: 'filter', id: string): void }>()
const open = (group: Group) => emit('open', group)
const archive = computed(() => props.block.page === 'archive')
const archivePanel = computed(() => archive.value && props.block.part !== 'ranking')
const allowed = computed(() => (archivePanel.value ? props.report.canArchive : props.report.canQms))
const explanation = computed(() =>
  [
    '仅统计有权查看的受控上传和线下升版，日期按系统上传时间计算。',
    archive.value
      ? '归档统计覆盖可见作废目录，升版分析仅统计 QMS 文件。'
      : props.scope
        ? '按当前目录内文件追溯其可见版本，目录不代表上传时的位置。'
        : '现行文件含下级目录，上传及升版统计包含可见历史版本。'
  ].join('')
)
const root = computed(() => (archive.value ? hierarchy(props.report, 'archive') : props.stats.tree))
function day(f: Entry) {
  return f.uploaded?.slice(0, 10) || '未记录'
}
function history(f: Entry) {
  open({
    name: f.name,
    versions: true,
    rows: props.stats.activity.filter((row) => row.master === f.master)
  })
}
function lookup(n: Branch, id: string): Group | undefined {
  if (n.id === id) return n
  if ('direct-' + n.id === id) return { name: n.name + ' · 本级文件', rows: n.direct }
  for (const child of n.children) {
    const found = lookup(child, id)
    if (found) return found
  }
}
const selection = computed(() =>
  props.scope
    ? (lookup(root.value, props.scope) ?? { name: '目录已变更，请清除筛选', rows: [] })
    : root.value
)
const methods = computed(() =>
  [...props.stats.methods]
    .sort((a, b) => b.rows.length - a.rows.length)
    .map((m) => ({ ...m, rows: selection.value.rows.filter((f) => f.archiveKind === m.name) }))
)
</script>
<style scoped>
.dcc-pane,
.dcc-pane :deep(*) {
  box-sizing: border-box;
}
.dcc-pane {
  --muted: #60738c;
  --primary: color-mix(in srgb, var(--accent) 82%, white);
  width: 100%;
  height: 100%;
  display: flex;
  flex-direction: column;
  overflow: hidden;
  border: 1px solid #dfe7f1;
  border-radius: 24px;
  background: #fff;
  color: #132948;
  font:
    22px/1.45 'Segoe UI',
    'Microsoft YaHei',
    sans-serif;
  font-variant-numeric: tabular-nums;
  padding: 39px 43px;
  text-align: left;
}
:where(.dcc-pane) :deep(:where(button)) {
  background: none;
  border: 0;
  text-align: left;
  font: inherit;
  color: inherit;
  cursor: pointer;
  padding: 0;
}
.dcc-pane :deep(button:hover) {
  color: var(--accent);
  background-color: #f4f8ff;
}
.dcc-pane :deep(.clip) {
  min-width: 0;
  text-overflow: ellipsis;
  white-space: nowrap;
  overflow: hidden;
}
.dcc-pane :deep(.empty) {
  margin: auto;
  text-align: center;
  color: var(--muted);
}
.header,
.metrics,
.date,
.dcc-pane :deep(.heading) {
  display: flex;
  flex-direction: row;
  align-items: center;
  justify-content: space-between;
}
.header {
  justify-content: flex-end;
  gap: 12px;
  border: 0;
  background: none;
  padding: 0 5px;
  color: var(--muted);
  font-size: 19px;
}
.dcc-pane :deep(.heading) {
  gap: 9px;
  min-height: 43px;
  margin-bottom: 28px;
  font-size: 20px;
  color: var(--accent);
  white-space: nowrap;
}
.dcc-pane :deep(h2) {
  margin: 0 auto 0 0;
  font-size: 28px;
  color: #132948;
  font-weight: 650;
  line-height: 1.4;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}
.qms.metrics,
.trend {
  border-bottom: none;
  border-radius: 24px 24px 0 0;
}
.qms.tree,
.recent {
  border-radius: 0 0 24px 24px;
  border-top: 0;
  position: relative;
}
.qms.tree:before,
.recent:before {
  content: '';
  position: absolute;
  top: 0;
  left: 43px;
  right: 43px;
  border-top: 2px solid #e5ebf3;
}
.archive.metrics {
  border-right: 0;
  border-radius: 24px 0 0 24px;
}
.methods {
  border-radius: 0 24px 24px 0;
  border-left: 0;
  position: relative;
  justify-content: space-between;
}
.methods:before {
  content: '';
  position: absolute;
  top: 45px;
  bottom: 45px;
  left: 0;
  border-left: 2px solid #dfe7f1;
}
.total {
  align-self: flex-start;
  min-width: 0;
  color: var(--muted);
  flex: 1;
}
.total strong {
  font:
    600 85px/1.64 'Segoe UI',
    sans-serif;
  color: #132948;
}
.total span {
  display: block;
  font-size: 20px;
  margin-top: 5px;
}
.methods-list {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  margin: auto 0;
}
.methods-list button {
  display: flex;
  align-items: center;
  gap: 32px;
  color: var(--muted);
  font-size: 23px;
  padding: 12px 24px;
  border-radius: 16px;
}
.methods-list button:first-child {
  padding-left: 0;
}
.ring {
  width: 120px;
  height: 120px;
  border-radius: 50%;
  background: conic-gradient(var(--tone) var(--share), #ecf0f7 0);
  display: grid;
  place-items: center;
  flex: none;
}
.ring b {
  display: grid;
  place-items: center;
  width: 100px;
  height: 100px;
  background: white;
  border-radius: 50%;
  font-size: 23px;
  color: #31445d;
  font-weight: 600;
}
.value {
  display: block;
}
.value b {
  color: #132948;
  font:
    600 48px/1.28 'Segoe UI',
    sans-serif;
}
.trend {
  padding-bottom: 24px;
}
.trend :deep(.heading) {
  margin-bottom: 6px;
}
.timeline,
.rank-list {
  overflow: auto;
  scrollbar-width: thin;
}
.date {
  font-weight: 600;
  color: var(--muted);
  font-size: 20px;
  line-height: 47px;
}
.date span {
  font-weight: 400;
  font-size: 18px;
}
.timeline button {
  width: 100%;
  height: 66px;
  display: grid;
  grid-template-columns: 16px minmax(0, 1fr) 82px 116px;
  align-items: center;
  gap: 14px;
  --tone: #008576;
  --tint: #e4f7f2;
}
.timeline .revision {
  --tone: #b95408;
  --tint: #fff1e2;
}
.timeline i {
  width: 13px;
  height: 13px;
  border-radius: 50%;
  background: var(--tone);
}
.timeline em {
  font: normal 20px/40px 'Microsoft YaHei';
  color: var(--tone);
  background: var(--tint);
  border-radius: 21px;
  text-align: center;
  box-shadow: inset 0 0 0 1px color-mix(in srgb, var(--tone) 12%, transparent);
}
.timeline span:nth-child(3) {
  color: var(--muted);
}
.rank-head,
.rank-list button {
  display: grid;
  align-items: center;
  width: 100%;
  grid-template-columns: minmax(0, 1fr) 180px 209px 159px;
  padding: 0 15px;
  text-align: center;
}
.rank-head {
  font-size: 20px;
  background: #f6f8fc;
  color: var(--muted);
  border-radius: 8px;
  min-height: 54px;
}
.rank-head span:first-child,
.rank-list span:first-child {
  text-align: left;
}
.rank-head span:last-child {
  text-align: right;
}
.rank-list button {
  height: 78px;
  border-bottom: 1px solid #edf2f8;
}
.rank-list b {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-left: 18px;
}
.rank-list i {
  width: 92px;
  height: 10px;
  border-radius: 6px;
  background: #edf2f8;
  display: block;
}
.rank-list i i {
  background: #f49b46;
}

.qms.metrics {
  padding-bottom: 26px;
}
.summary {
  width: 100%;
}
.summary .heading {
  margin-bottom: 18px;
  gap: 20px;
}
.summary h2 {
  flex: none;
}
.figures {
  display: grid;
  grid-template-columns: 1fr 1.08fr 1fr;
  align-items: center;
}
.figures button {
  display: flex;
  align-items: center;
  gap: 20px;
  min-width: 0;
  color: var(--muted);
  white-space: nowrap;
}
.metric-icon {
  flex: none;
  width: 76px;
  height: 76px;
  padding: 16px;
  color: var(--accent);
  fill: none;
  stroke: currentColor;
  stroke-width: 1.7;
  stroke-linejoin: round;
  stroke-linecap: round;
  background: color-mix(in srgb, currentColor 10%, white);
  border-radius: 20px;
}
.figures button + button {
  border-left: 2px solid #e5ecf5;
  padding-left: 34px;
}
.figures button:nth-child(2) svg {
  color: #e88022;
}
.figures button:last-child svg {
  color: #8164d8;
}
.figures strong,
.figures b {
  font:
    600 76px/1.25 'Segoe UI',
    sans-serif;
  color: #132948;
  letter-spacing: -1px;
}
.figures b {
  font-size: 48px;
}
.figures.compact :is(strong, b) {
  font-size: 39px;
}
.figures.compact .metric-icon {
  width: 60px;
  height: 60px;
  padding: 12px;
}
.metric-name {
  display: block;
  font-size: 22px;
}
.crumbs {
  min-width: 0;
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 10px;
  height: 43px;
  overflow: auto;
  color: var(--muted);
  font-size: 20px;
  white-space: nowrap;
  scrollbar-width: thin;
}
.crumbs button {
  color: var(--accent);
}
.crumbs button[aria-current] {
  color: #132948;
  font-weight: 600;
}
.crumbs button + button:before {
  content: ' › ';
  color: var(--muted);
  margin-right: 9px;
}
.timeline button {
  position: relative;
}
.timeline button:has(+ button):after {
  content: '';
  position: absolute;
  height: 44px;
  width: 2px;
  left: 5px;
  top: 44px;
  background: #dce5ef;
}
.showcase {
  font-size: 25px;
}
.showcase :deep(h2) {
  font-size: 33px;
}
.showcase.header {
  font-size: 22px;
}
.showcase .figures strong {
  font-size: 88px;
}
.showcase .figures b {
  font-size: 53px;
}

.showcase .timeline button {
  height: 72px;
}
.showcase .methods-list button {
  font-size: 25px;
}
.showcase .rank-list button {
  font-size: 24px;
}

.info {
  display: grid;
  place-items: center;
  width: 23px;
  height: 23px;
  border-radius: 50%;
  border: 1.5px solid currentColor;
  cursor: help;
  font:
    600 16px Georgia,
    serif;
}
.info [role='tooltip'] {
  display: none;
}
.info:hover [role='tooltip'],
.info:focus [role='tooltip'] {
  display: block;
  position: absolute;
  right: 196px;
  max-width: 1550px;
  font:
    18px/1.4 'Microsoft YaHei',
    sans-serif;
  color: #465c77;
}
.heading .total-label,
.ranking .heading button {
  color: var(--muted);
  font-size: 20px;
}
.ranking .heading button + button {
  border-left: 1px solid #dfe7f1;
  padding-left: 18px;
  margin-left: 8px;
}

.showcase .total-label {
  font-size: 23px;
}
</style>
