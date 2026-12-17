const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')

const workspaceRoot = path.resolve(__dirname, '../../..')
const frontendRoot = path.join(workspaceRoot, 'IntRuoyiFronted')
const backendRoot = path.join(workspaceRoot, 'IntRuoyiBackend')

const readText = (filePath) => fs.readFileSync(filePath, 'utf8')

const workOrderPage = readText(path.join(frontendRoot, 'src/views/mes/pro/workorder/index.vue'))
const schedulerWorkbenchSql = readText(
  path.join(backendRoot, 'sql/mysql/20260610_mes_scheduler_workbench_p7.sql')
)
const scheduleOrderSql = readText(path.join(backendRoot, 'sql/mysql/20260610_mes_schedule_order_p1.sql'))

assert(!workOrderPage.includes('????'), '生产订单页面源码不能包含问号乱码。')
assert(
  workOrderPage.includes('title="MES 生产订单"') &&
    workOrderPage.includes('<SyncByCodeButton sync-type="PRODUCTION_ORDER" code-label="工单编号"'),
  '生产订单标题及按工单编号同步入口必须是可读中文。'
)

assert(
  schedulerWorkbenchSql.includes("'排产员工作台'"),
  '排产员工作台菜单 SQL 必须保留正确中文名称。'
)
assert(!schedulerWorkbenchSql.includes('????'), '排产员工作台菜单 SQL 不能包含问号乱码。')
assert(
  scheduleOrderSql.includes("'排产工单池'"),
  '排产工单池菜单 SQL 必须保留正确中文名称。'
)
assert(!scheduleOrderSql.includes('????'), '排产工单池菜单 SQL 不能包含问号乱码。')

console.log('PASS: MES production menu copy static contract')
