<template>
  <aside v-if="side && subjects" class="profile">
    <div class="scope">
      <div class="headline"
        >涉及主体 <strong>{{ data.companies.length }}</strong></div
      >
      <div class="mix">
        <i
          v-for="g in data.byAffiliation"
          :key="g.label"
          :style="{ width: percent(g.rows.length, data.companies.length || 1) }"
        ></i>
      </div>
      <div v-for="g in data.byAffiliation" :key="g.label" class="group">
        <span>{{ g.label }}</span
        ><b>{{ g.rows.length }}</b>
      </div>
    </div>
    <div class="relations">
      <h3>持证关系 <small>项</small></h3>
      <button
        class="cross"
        :disabled="!data.crossHeld.length"
        @click="emit('detail', '集团内跨公司持证', data.crossHeld)"
      >
        集团内跨公司持证 <b>{{ data.crossHeld.length }}</b>
      </button>
      <div v-for="item in data.summary" :key="item.basis" class="basis">
        <button
          :disabled="!item.cells[0].length"
          @click="emit('detail', basisNames[item.basis] + '已明确', item.cells[0])"
        >
          {{ basisNames[item.basis] }}已明确 <b>{{ item.cells[0].length }}</b>
        </button>
        <button
          class="exception"
          v-for="row in item.exceptions"
          :key="row.name"
          @click="emit('detail', row.name, row.items)"
          >{{ row.name }}<b>{{ row.items.length }}</b></button
        >
      </div>
    </div>
  </aside>
  <div v-else-if="side" class="coverage">
    <section v-for="item of data.summary" :key="item.basis" :class="item.basis">
      <button
        class="count"
        :disabled="!item.cells[0].length"
        @click="emit('detail', basisNames[item.basis] + ' · 已明确主体', item.cells[0])"
      >
        <span>{{ basisNames[item.basis] }}已明确</span><strong>{{ item.cells[0].length }}</strong>
      </button>
      <button
        class="effective"
        :disabled="!item.cells[4].length"
        @click="emit('detail', basisNames[item.basis] + ' · 有效', item.cells[4])"
        >其中有效 <b>{{ item.cells[4].length }}</b></button
      >
      <div class="meter"
        ><i :style="{ width: percent(item.cells[0].length, data.totals[0].length || 1) }"></i
      ></div>
      <button
        v-for="row of item.exceptions"
        :key="row.name"
        @click="emit('detail', basisNames[item.basis] + ' · ' + row.name, row.items)"
      >
        {{ row.name }} <b>{{ row.items.length }}</b>
      </button>
      <small v-if="!item.exceptions.length">无单列记录</small>
    </section>
  </div>
  <div v-else-if="subjects" class="comparison paged">
    <table aria-label="主体证照对照" :class="{ fill: subjects.length >= 4 }">
      <thead>
        <tr>
          <th scope="col">公司名称</th>
          <th scope="col">市场分布</th>
          <th v-for="basis in bases" :key="basis" scope="col" :class="basis">{{
            countLabels[basis]
          }}</th>
        </tr>
      </thead>
      <tbody :key="groupIndex">
        <template v-for="(row, i) in subjects" :key="row.name">
          <tr class="band" v-if="!i || subjects[i - 1].affiliation !== row.affiliation">
            <th colspan="4" scope="rowgroup">{{ row.affiliation }}</th>
          </tr>
          <tr>
            <th scope="row"
              ><button
                class="name"
                :title="row.name"
                @click="emit('detail', row.name + ' · 涉及证照', row.involved[0])"
                >{{ row.name }}</button
              ></th
            >
            <td>
              <div class="segments">
                <template v-for="j of [1, 2, 3]" :key="j">
                  <button
                    v-if="row.involved[j].length"
                    :data-tip="companyColumns[j] + ' · ' + row.involved[j].length + ' 项'"
                    :aria-label="[row.name, companyColumns[j], row.involved[j].length].join(' ')"
                    :style="{
                      width: percent(row.involved[j].length, maximum),
                      background: palette[j - 1]
                    }"
                    @click="emit('detail', row.name + ' · ' + companyColumns[j], row.involved[j])"
                  ></button>
                </template>
              </div>
            </td>
            <td v-for="basis in bases" :key="basis" :class="basis">
              <button
                v-if="row[basis][0].length"
                :aria-label="[row.name, countLabels[basis], row[basis][0].length].join(' ')"
                @click="emit('detail', row.name + ' · ' + countLabels[basis], row[basis][0])"
              >
                {{ row[basis][0].length }}
              </button>
              <span v-else class="empty-value" aria-label="零项">—</span>
            </td>
          </tr>
        </template>
        <tr v-if="!subjects.length"
          ><td colspan="4">{{
            data.companies.length ? '没有匹配的主体' : '暂无明确持证人或产品归属的证照'
          }}</td></tr
        >
      </tbody>
    </table>
  </div>
  <div v-else class="comparison">
    <table aria-label="持证人与产品归属对照">
      <thead>
        <tr>
          <th rowspan="2" scope="col">主体名称</th>
          <th v-for="key of bases" :key="key" :class="key" scope="colgroup" colspan="5">{{
            basisNames[key]
          }}</th>
        </tr>
        <tr>
          <template v-for="key of bases" :key="key">
            <th v-for="label of companyColumns" :key="label" scope="col">{{ label }}</th>
          </template>
        </tr>
      </thead>
      <tbody>
        <tr v-for="row in data.companies" :key="row.name">
          <th scope="row" :title="row.name">{{ row.name }}</th>
          <template v-for="key of bases" :key="key">
            <td v-for="(items, i) of row[key]" :key="i" :class="key">
              <button
                :disabled="!items.length"
                :aria-label="[row.name, basisNames[key], companyColumns[i], items.length].join(' ')"
                @click="
                  emit('detail', [row.name, basisNames[key], companyColumns[i]].join(' · '), items)
                "
                >{{ items.length }}</button
              >
            </td>
          </template>
        </tr>
        <tr v-if="!data.companies.length"><td colspan="11">暂无明确持证人或产品归属的证照</td></tr>
      </tbody>
      <tfoot
        ><tr>
          <th scope="row">已明确主体小计</th>
          <template v-for="item of data.summary" :key="item.basis">
            <td v-for="(items, i) of item.cells" :key="i" :class="item.basis">
              <button
                :disabled="!items.length"
                @click="
                  emit('detail', basisNames[item.basis] + '小计 · ' + companyColumns[i], items)
                "
                >{{ items.length }}</button
              >
            </td>
          </template>
        </tr></tfoot
      >
    </table>
  </div>
</template>
<script setup lang="ts">
import { computed } from 'vue'
import { bases, basisNames, companyColumns, type CompanyBreakdown, type Entry } from './report'
import { percent, palette } from './display/model'
const props = defineProps<{
  data: CompanyBreakdown
  side?: boolean
  groupIndex?: number
  subjects?: CompanyBreakdown['companies']
}>()
const emit = defineEmits<{ (e: 'detail', label: string, items: Entry[]): void }>()
const countLabels = { holder: '持证数量', company: '产品归属数量' }
const maximum = computed(() => Math.max(1, ...props.data.companies.map((row) => row.count)))
</script>
<style scoped>
.comparison,
.coverage {
  --rule: #dce7f1;
  flex: 1;
  overflow: auto;
  font: inherit;
  font-variant-numeric: tabular-nums;
}
.holder {
  --ink: #1455c6;
  --tint: #edf4ff;
}
.company {
  --ink: #007f76;
  --tint: #e8f7f4;
}
button {
  border: none;
  background: none;
  padding: 0;
  color: inherit;
  cursor: pointer;
  width: 100%;
  font: inherit;
}
button:enabled:hover {
  text-decoration: underline;
  text-underline-offset: 3px;
}
button:disabled {
  cursor: default;
  color: #879bae;
  font-weight: 400;
}
table {
  border-spacing: 0;
  table-layout: fixed;
  width: 100%;
  min-width: 53em;
  text-align: center;
}
thead,
tfoot {
  position: sticky;
  background: #f5f8fc;
  z-index: 1;
}
thead {
  top: 0;
  color: #476281;
}
tfoot {
  bottom: 0;
  color: #153252;
  background: #f1f6fb;
}
td,
th {
  border-bottom: 1px solid var(--rule);
  height: 2.9em;
}
th {
  font-weight: 500;
}
th[rowspan],
th[scope='row'] {
  width: 31%;
  text-align: left;
  padding: 0 0.68em;
}
thead th[colspan] {
  color: var(--ink);
  background: var(--tint);
  font-weight: 600;
}
td:nth-child(2),
td:nth-child(7),
thead tr:nth-child(2) th:nth-child(5n + 1) {
  border-left: 1px solid var(--rule);
}
td:nth-child(2),
td:nth-child(7) {
  color: var(--ink);
  font-weight: 600;
  background: var(--tint);
}
tfoot th,
tfoot td {
  font-weight: 600;
}
tbody th {
  overflow-wrap: anywhere;
}
tbody tr:hover {
  background: #f3f8fd;
}
td button {
  height: 100%;
}
.paged {
  font-size: 25px;
  overflow: hidden;
}
@media (prefers-reduced-motion: no-preference) {
  .paged tbody {
    animation: reveal-rows 0.24s ease-out;
  }
  @keyframes reveal-rows {
    from {
      opacity: 0.2;
    }
  }
}
.paged table {
  min-width: 0;
}
.paged .fill {
  height: 100%;
}
.paged th,
.paged td {
  height: 48px;
  padding: 0 14px;
  text-align: center;
  border: 0;
  border-bottom: 1px solid #e5ebf2;
  background: transparent;
  color: inherit;
  font-weight: 400;
}
.paged thead th:first-child,
.paged th[scope='row'] {
  width: 40%;
  text-align: left;
  padding-left: 8px;
}
.paged thead th:nth-child(2),
.paged td:nth-child(2) {
  width: 26%;
  text-align: left;
  padding-right: 24px;
}
.paged tr.band th {
  height: 40px;
  text-align: left;
  padding-left: 12px;
  font-size: 22px;
  color: #4e647c;
  font-weight: 600;
  background: #f2f5f9;
}
.paged .empty-value {
  font-size: 21px;
}
.paged td.holder,
.paged td.company {
  font-weight: 600;
  font-size: 28px;
}
.name {
  text-align: left;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  display: block;
}
.paged thead {
  background: #fff;
}
.paged thead th {
  height: 58px;
  font-size: 26px;
  font-weight: 600;
  color: #425d79;
}
.paged thead th.holder,
.paged thead th.company {
  color: var(--ink);
  background: var(--tint);
}
.profile {
  height: 100%;
  display: flex;
  flex-direction: column;
  gap: 22px;
  font-size: 26px;
}
.scope,
.relations {
  border-radius: 16px;
  padding: 26px 32px;
  background: #fff;
  border: 1px solid #dee5ed;
}
.scope .headline,
.group,
.relations h3,
.relations button {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.headline {
  font-size: 30px;
  font-weight: 600;
}
.headline strong {
  color: var(--accent);
  font-size: 54px;
  line-height: 1;
}
.mix {
  display: flex;
  height: 10px;
  overflow: hidden;
  border-radius: 3px;
  background: #eef2f7;
  margin: 20px 0;
}
.mix i:first-child,
.group:nth-child(3) span:before {
  background: #477de0;
}
.mix i:nth-child(2),
.group:nth-child(4) span:before {
  background: #289d91;
}
.mix i:last-child,
.group:nth-child(5) span:before {
  background: #a5b4c7;
}
.group {
  line-height: 1.85;
}
.group span:before {
  content: '';
  width: 13px;
  height: 13px;
  display: inline-block;
  border-radius: 50%;
  margin-right: 16px;
}
.relations {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}
.relations h3 {
  margin: 0;
  font-size: 30px;
}
.relations small {
  font-size: 22px;
  font-weight: 400;
  color: #5b7288;
}
.relations button {
  line-height: 1.85;
}
.relations button:disabled {
  color: #405875;
}
.relations .exception {
  font-size: 23px;
  color: #59718a;
}
.relations .basis {
  border-top: 1px solid var(--rule, #e2e8f0);
  padding-top: 14px;
}
.relations .cross b {
  color: #2563eb;
  font-size: 34px;
}
.empty-value {
  color: #94a5b6;
}
.segments {
  height: 14px;
  display: flex;
  align-items: stretch;
  margin-right: 14px;
}
.segments button {
  height: 100%;
  min-width: 2px;
}
.segments button:first-child {
  border-radius: 3px 0 0 3px;
}
.segments button:last-child {
  border-radius: 0 3px 3px 0;
}
.segments button:only-child {
  border-radius: 3px;
}
.segments button:hover {
  filter: brightness(0.85);
}
.coverage {
  display: flex;
  flex-direction: column;
  justify-content: space-around;
  font-size: 16px;
  padding: 0 1.2em;
}
.coverage section {
  flex: 1;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 0.8em 0;
}
.coverage section + section {
  border-top: 1px solid var(--rule);
}
.coverage button {
  display: flex;
  align-items: center;
  justify-content: space-between;
  line-height: 2.1;
}
.coverage .count {
  font-weight: 600;
  line-height: 1.25;
}
.count strong {
  font-size: 1.55em;
  color: var(--ink);
}
.coverage .effective {
  color: #536a82;
  font-size: 0.94em;
}
.meter {
  height: 0.4em;
  background: #eaf1f8;
  margin: 0.7em 0 0.85em;
  border-radius: 4px;
  overflow: hidden;
}
.meter i {
  display: block;
  height: 100%;
  background: var(--ink);
}
.coverage small {
  color: #526f8e;
}
</style>
