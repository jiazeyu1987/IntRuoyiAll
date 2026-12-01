# 权限与操作日志迁移发布登记

基线：`8daaf06343a8505ec4c322d5ec95125909fd1bee`。补齐三份新增 SQL 的发布登记、只读目标预检和迁移后结构检查。三份迁移仅增加 `requiresTargetPreflight=true` 元数据，执行正文未变；921 份基线已登记常规迁移的 Git 规范化字节保持一致。

## 迁移边界与历史起点

| 迁移 | 业务依据、检查与回归起点 |
| --- | --- |
| `20261201_mes_production_report_correction_permission` | 生产报工修正接口 `MesProProcessPoolEventRevisionController.correctProductionReport` 使用已有 `mes:pro-process-pool:event-revision:update` 权限。本迁移仅向已有生产/包装组长角色及其套餐追加该权限，并更新受影响租户的授权版本。预检核对原生产页面授权、现有权限、套餐数组和授权版本行。测试执行真实历史 `20261109_mes_pqc_packaging_leader_role.sql` 创建权限，并使用 `20261022_edhr_approval_release_runtime.sql` 的授权版本表定义；验证无关角色/套餐不变、不授予 PQC 页面、重复执行不重复更新版本、失败回滚及空角色范围明确返回 `NOT_APPLICABLE`。 |
| `20261201_operation_log_in_process_navigation` | 在制订单读者获得统一操作日志的无权限导航外壳及祖先目录，保留原日志数据权限，不授予 `system:operate-log:query`。预检核对唯一现有在制订单页面、日志外壳、可达且无权限的祖先目录及套餐数组。测试先执行真实历史 `20261027_in_process_order_menu.sql`、`20261112_unified_operation_log_navigation.sql`，再验证新增导航、权限边界、重复执行及坏祖先/套餐/页面的拒绝。 |
| `20261201_permission_assignment_operate_log` | `PermissionCommandProtocol` / `PermissionCommandReceiptMapper` 在权限变更时保存并重读命令回执以保护重试；新代码使用独立回执表，并关联操作日志。预检要求旧回执源表及日志表符合已知结构、新回执表尚不存在。测试执行真实历史 `20260929_system_permission_command_receipt.sql`，并使用 `ruoyi-vue-pro.sql` 中完整的操作日志表定义。验证 11 个公共字段逐值复制、全部旧回执与旧日志保留、历史 `operate_log_id` 为 NULL、不伪造历史日志、重复执行、唯一约束及超 2000 字日志明细。 |

三项均沿用 `test,backup,prod` 环境范围和原依赖关系；不使用替代迁移、hook 或环境豁免。空角色范围由第一份迁移的原有逻辑显式处理。菜单关联沿用现有 `config/menu-migrations.json`。

维护侧提供的两服只读结构文件（`C:/SpugHandoff/release/private/release-goal-reaudit-20261201/permission-schema-test.json`、`permission-schema-prod.json`）显示旧回执表存在、新表不存在、`system_operate_log.extra` 为 `varchar(2000)`。迁移前预检据此设计；不会要求新表提前存在。新增 `permission-command-operate-log` 当前数据库检查用于迁移后核对新表字段、四组索引、InnoDB 及 `extra` 的目标类型、字符排序规则和可空性。

本页对代码的核对只用于确定迁移所需条件，不代表整条应用流程已通过 E2E。

## 验证结果

- `python -X utf8 -B -m unittest scripts.preflight.test_release_source_registration`：5 项通过。
- `scripts/tests/production_report_correction_permission_mysql_check.py`：3 项通过。
- `scripts/tests/operation_log_navigation_mysql_check.py`：2 项通过。
- `scripts/tests/permission_assignment_log_mysql_check.py`：3 项通过。二进制回执字段使用 HEX 比较，避免测试客户端将原始哈希字节误作 UTF-8 文本。
- 上述数据库回归共 8 项，仅在本任务隔离的 MySQL 8.0.39 容器执行；无宿主端口、无外部网络，结束后按所有权清理容器。未在测试服或正式服写入测试数据。
- `scripts/preflight/check-menu-migrations.py`：通过，748 个信号；提交前另执行 `--staged`，Git hooks 保持启用。
- 本机实际安装的 `intruoyi_build.migration_inputs` 从 Git 规范化的候选目录收集到 951 项迁移、9 项当前数据库检查；三份预检均被识别为只读，依赖顺序正确。
- 本机缓存 test/prod/backup 三套账本历史检查通过，三项新增迁移均为 `APPLY`，构建端与运行端计划一致，运行端快照检查通过；55 个受保护历史发布包校验通过。
- 规范化 SHA-256、完整环境计划和历史检查摘要见同目录 `release-verification.json`。

## 发布交接

本轮完成应用侧修复与验证；没有操作服务器、执行目标数据库迁移或重启服务。本机缓存计划不能替代服务器当前状态检查。维护任务应使用最终提交重新构建，执行随包只读目标预检，再迁移并执行迁移后结构检查。

权限回执迁移期间及新旧后端切换期间须按原 SQL 要求暂停权限写入，避免新旧权限写入方混用。若新回执表已存在，预检明确阻塞并要求调查实际执行状态，不直接接管未知表。新表只在迁移后作为当前数据库要求；保留旧表用于历史和回滚。
