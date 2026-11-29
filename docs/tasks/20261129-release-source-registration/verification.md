# 2026-11-29 正式迁移登记修复

## 结果与发布范围

基线：`edadb583216a8745bd7880a4661e5040539c13c3`。针对测试 58 候选构建 `JOB-f31c191c0b` / `2026-11-29-21-07-05` 的 `migration-policy-and-history` 漏登记错误修复源码；维护任务须使用本次提交新建候选构建。本任务没有执行远端操作、修改业务数据或重启应用。

7 个原 SQL 的字节及 SHA-256 均保留。`release-sources.json` 将 5 个 ERP schema 迁移登记为可执行迁移；Test1 专用角色授权登记为 `with-data` 范围；原排产扩容 SQL 登记为保留来源，由新增后继迁移执行相同扩容。没有修改历史 SQL、检查基线或发布器，也没有为被排除的来源补记 APPLIED。

## 沿发布与业务链路的核对

| 节点 | 代码依据与核对结果 |
| --- | --- |
| 构建入口 → 来源分类 | 正式发布器 `intruoyi_build.migration_inputs` 读取 `sql/mysql/release-sources.json`；规范 CRLF 检出后，953 个根目录 SQL 全部有唯一归类，940 个可执行迁移、9 个保留来源，未登记数为 0。 |
| ERP 失败记录 → 重试 | `20261129_erp_kingdee_sync_failure.sql` 创建失败表，`20261129_erp_failure_retry.sql` 在该表上添加指纹并创建重试历史表；依赖顺序保持 failure 在 retry 前。原文件和 schema 分类不变。 |
| ERP 同步 → 断点 → 物料/库存快照 | checkpoint 依赖既有 runtime、target-code 和新 failure；product/stock snapshot 均依赖 checkpoint。正式计划验证依赖闭合及先后顺序。 |
| 排产保存 → 操作日志快照 | 原 `20261129_mainchain_scheduling_code_length.sql` 的依赖误用 `.sql` 文件名，正式计划按 migration ID 识别，不能直接登记执行。保留原文件及校验和，新增 `_release.sql` 使用正确依赖 ID，同时将工单 code 和日志 schedule_order_code 扩到 128。 |
| 排产目标预检 → 执行防护 → 两表落库 | 配对 `target-preflight/20261129_mainchain_scheduling_code_length_release.preflight.sql` 只读检查两表及列的真实结构；后继 SQL 在两次 ALTER 前重复检查。仅接受 InnoDB、utf8mb4、列与表同排序规则、已知 64/128 宽度及原空值/default 语义。异常结构明确阻断。 |
| Test1 路线配置 → 批记录模板查询授权 | 原 `20261129_mainchain_route_template_query_permission.sql` 只面向 tenant 186 / process_engineer 990819819，复用权限 900002；按目录中既有 Test1 修复规则限定 `with-data`。普通 `app-release` 计划结果为 `SKIP_SCOPE_EXCLUDED`，不要求服务器创建这些业务身份。 |
| Test1 前置条件 → 原事务 → 权限版本 | 新只读预检逐项核对原事务的租户、角色、已有路线授权、菜单、当前启用套餐及数值型菜单 ID；不固定历史套餐号、不修改共享套餐。原事务仅补目标角色的查询授权，有新增才推进 authority revision；重复执行不再推进。 |
| 历史来源 → 发布计划 → 运行器 | 正式构建器校验本机缓存的三环境迁移历史和待执行计划；核对 56 个本地 manifest 校验和及其中 51 个受保护候选的历史来源。测试环境构建计划与正式运行器 `migration_plan` 的动作和顺序一致。全程只读本地缓存，未连接服务器数据库。 |

## 验证证据

完整数值、原 SQL 校验和、迁移动作和 MySQL 用例见 [verification.json](verification.json)。

1. `python -X utf8 -B -m unittest scripts.preflight.test_release_source_registration`：5/5 PASS。
2. 正式发布器的 `migration_inputs`、`historical_integrity`、`historical_package_integrity`、`target_input_plan`：PASS。测试缓存 865 条、正式缓存 860 条、备份缓存 757 条；这些是本地静态输入核验，不是目标库预检结果。
3. 必需排产预检的反向验证：从候选输入移除绑定后，正式构建器准确拒绝 `required target preflight missing (1)`。
4. 隔离真实 `mysql:8.0.39`，容器 `--network none`、无映射端口，合成数据：38/38 PASS；完成后只删除带本任务归属标签的临时容器。
5. Test1 24 项：当前共享套餐、已有授权、变更后的当前套餐可通过；身份、角色、既有权限或套餐异常，菜单 JSON 为空、无效、对象、标量、JSON null、缺项及字符串 ID 均阻断。执行原 SQL 后仅目标授权新增、revision 7→8，重跑仍为 8，共享套餐及租户记录不变。
6. 排产 14 项：64/128 及部分已扩容通过；缺列、未知宽度/类型、空值语义、默认值、排序规则、字符集或存储引擎异常均阻断。执行后历史值不变，两表均可存 128 字符；第二表异常时在第一条 ALTER 前拒绝。
7. 菜单迁移检查：工作区完整检查 PASS（648 个信号）；提交 hook 继续执行 `--staged` 检查和分支端口检查。`git diff --check` PASS。

验证临时输入、原始日志与脚本位于本机 `.runtime/release-registration-20261129/`。本次没有 Java/Vue 源码变更，未运行应用重构建或页面 E2E。

## 测试服交接

维护任务从本次已推送提交创建新候选，依正式流程运行目标库只读预检、迁移及发布。当前静态测试计划中，本次 5 个 ERP 迁移和排产后继均为 APPLY；另有先前已登记的 target-admission、target-code 待执行。Test1 修复为范围排除，原排产文件仅为来源引用。

`with-data` 在目录中标示独立数据维护授权范围；现有普通发布计划器仅支持 `app-release`，本次没有声称或尝试用普通发布器执行 Test1 修复。目标真实结构若与预检要求不符，应据实阻断并处理具体问题，不推断产品、项目或证书归属。
