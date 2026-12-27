import assert from 'node:assert/strict'
import { existsSync, readFileSync } from 'node:fs'
import { test } from 'node:test'

const frontend = new URL('../', import.meta.url)
const mysql = new URL('../IntRuoyiBackend/sql/mysql/', frontend)
const migration = '20261212_mes_puhui_schedule_retire.sql'

test('璞慧排产的页面、引擎、类型和日历组件已下线', () => {
  for (const file of ['index.vue', 'scheduler.ts', 'types.ts', 'components/PuhuiScheduleCalendar.vue']) {
    assert.equal(existsSync(new URL('src/views/mes/pro/puhui-schedule/' + file, frontend)), false, file)
  }
})

test('保留智能排产历史迁移，在其后撤销璞慧入口，不删除历史数据', () => {
  const { migrations } = JSON.parse(readFileSync(new URL('release-sources.json', mysql), 'utf8'))
  const original = migrations.indexOf('20260615_mes_scheduler_workbench_only_summary.sql')
  assert.ok(original >= 0 && migrations.indexOf(migration) > original)
  const sql = readFileSync(new URL(migration, mysql), 'utf8')
  assert.match(sql, /UPDATE `system_menu`\s+SET `status` = 1[^;]*WHERE `id` = 900104/)
  assert.match(sql, /UPDATE `system_role_menu`[^;]*WHERE `menu_id` = 900104/)
  assert.doesNotMatch(sql, /\b(?:DELETE\s+FROM|TRUNCATE|DROP\s+TABLE|900120)\b/i)
  assert.deepEqual([...sql.matchAll(/\bUPDATE\s+`([^`]+)`/gi)].map(match => match[1]),
    ['system_menu', 'system_tenant_package', 'system_role_menu'])
})
