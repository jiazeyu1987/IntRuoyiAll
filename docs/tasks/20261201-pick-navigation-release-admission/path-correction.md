# 生产放行菜单路径纠正

修复基线：`b60b6a1ce2870860d182cf4b40417ef6af4a5077`。

正式页面路径是 `/mes/production-release/pqc`。新菜单分组迁移误用了带 `/pro/` 的路径，其测试也硬编码了相同错误，导致原测试没有覆盖真实迁移起点。本轮仅修正尚未执行的 `20261201_mes_process_navigation_grouping.sql` 两处路径与配套预检一处路径，不接受错误路径，也不改写服务器菜单。

## 身份依据

| 来源 | 事实 |
| --- | --- |
| `20260831_mes_pqc_production_release_menu.sql:35` | 把既有 `mes:pro-production-release:query` 权限提升为页面，写入 `/mes/production-release/pqc` 和 `mes/pro/production-release/PqcProductionReleasePage`。 |
| `20261026_edhr_lifecycle_directories.sql:45` | 校验 ID `605071315` 的同一路径、组件及页面名，将其归入 `991516`，排序 `50`。 |
| `20261026_rename_production_execution_menus.sql:16` | 再次核验相同 ID、路径和组件，仅将名称改为“生产放行”。 |
| `IntRuoyiFronted/src/router/modules/remaining.ts:80`、`src/utils/edhrWorkTaskNavigation.ts:13` | 页面路由、菜单高亮和任务导航均使用 `/mes/production-release/pqc`。接口 URL 与页面 URL 分别核对，没有修改原接口路径。 |
| 维护任务反馈 | 测试 58、正式 57 的只读实查均为 `605071315 / 991516 / /mes/production-release/pqc / mes/pro/production-release/PqcProductionReleasePage / 50`。这是维护任务提供的结果，本任务未连接服务器。 |

## 回归起点

`scripts/tests/mes_process_navigation_mysql_check.py` 使用隔离 MySQL 8.0.39。为历史迁移准备最小所需表及既有页面，生产放行从权限按钮开始，依次实际执行以下未修改的历史 SQL：

1. `20260831_mes_pqc_production_release_menu`
2. `20261026_edhr_lifecycle_directories`
3. `20261026_rename_production_execution_menus`
4. `20261026_rename_process_management_directory`
5. `20261026_craft_library_process_management`
6. `20261130_mes_loss_reason_menu`

历史迁移执行后明确断言生产放行的 ID、父目录、路径、组件、排序及名称，再运行新预检和迁移。24 个历史叶子页面的起点身份来自历史 SQL 的自身声明；角色和套餐另外准备权限边界用例，不伪装成服务器数据。

回归覆盖：正常菜单分组；生产放行页面和审批按钮整行保留；损耗原因排在生产放行之后；原页面持有者获得目标目录且无关角色/套餐不变；重复执行没有漂移；目录、组件、套餐内容不合法时拒绝；错误 `/mes/pro/production-release/pqc` 路径被预检及迁移同时拒绝，所有菜单和授权保持原样。

## 验证结果

- 隔离 MySQL 回归：4 项全部通过，耗时 34.097 秒。通过本地诊断包装运行同一组用例，仅额外留存容器状态和日志，结束后删除任务自有容器。首次容器未就绪（0 项测试）及测试初始化漏填菜单 type 字段的失败均未计为通过，补齐初始化后重新执行全部 4 项。
- `scripts/preflight/check-menu-migrations.py` 及 `--staged`：通过。
- 发布输入重新收集：948 项迁移、8 项当前数据库检查；当前数据库检查未改动。除本次待执行菜单迁移外，920 份已登记常规迁移字节均与修复基线一致。
- 本机缓存中 54 个受保护发布包的历史校验通过；test/prod/backup 均将修正后的菜单迁移列为 APPLY，构建端与运行端计划一致。
- 最新规范化 SQL 和预检 SHA-256 见同目录 `path-correction-verification.json`。这些计划检查基于本机只读缓存，不代替实际部署前对目标库的预检。

维护任务已经明确禁止旧候选 `JOB-332753ba0f` / `2026-12-01-16-23-25` 部署；应从修正提交使用新 tag 重新构建。此轮未操作服务器、发布包、服务进程或维护任务的固定证据工作区。
