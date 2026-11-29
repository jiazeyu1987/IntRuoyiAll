# 路线历史快照前瞻契约交接

## 是否应强制迁移退租历史

不应为了本次发布给已删除租户的历史快照补造 SOP、重写 JSON 或强制补齐 canonical 身份。这不是基于租户 deleted 的临时豁免，而是现行前瞻契约对所有历史版本的统一要求：保留原始事实；新建、变更、发布和实际消费的版本单独严格验证。租户删除也不意味着业务历史可以删除。

依据沿业务链条如下（路径相对仓库）：

| 节点 | 依据与结果 |
| --- | --- |
| 租户退出 → 留存 | `TenantServiceImpl.deleteTenant/deleteTenantList` 仅逻辑删除租户主档；`validTenant` 通过逻辑删除过滤后的查询拒绝已删除租户。既有路线和受控内容审计不会因此级联删除。 |
| 历史存储策略 | 不可变 `sql/mysql/20261102_mes_route_snapshot_prospective_identity.sql` 明确规定 `preserve legacy snapshots without backfill or global NOT NULL`；其触发器要求新建、变更或激活版本具有身份，不要求批量改写无关旧版本。 |
| 新建/发布 | `MesProRouteVersionSnapshotIdentityWriter` 写 canonical 身份并区分显式无 SOP（null）与缺字段；`MesProRouteVersionLifecycleServiceImpl.persistAndVerifyProjectedSnapshot` 校验投影、正式 ID、canonical SHA 和落库结果。缺 SOP 不得推断成 null。 |
| 下游实际消费 | `MesProRouteVersionSnapshotResolver.resolveVersion` 只查询指定版本，核对发布状态、格式、SHA 和严格 canonical 内容；不调用全库就绪检查。缺身份、缺 SOP 或哈希不符仍拒绝执行，即使该版本被保留。 |
| 本次根因 | 旧全量 enforce 的 PRECHECK/终态 READINESS 仍由发布器无条件调用，与上述现行策略冲突。仅令迁移计划 SKIP 不能消除该独立调用；也不能修改旧 SQL/handler 来适配新策略。 |

事件：`JOB-5ece38ed92` / `2026-11-29-21-58-55`，PRECHECK 扫描 81 个版本，更新 0 行；58 个版本产生 857 项 SOP_BINDING_MISSING。按租户分布为 169/279、170/120、173/282、174/176；委托方提供的只读租户证据显示这四个租户均 deleted=1。私密原报告不提交，校验和与计数见 `verification.json`。本任务未连接服务器、操作应用服务或写入真实业务数据库。

## 精确前向迁移

- 新 ID：`20261130_mes_route_snapshot_prospective_contract`。
- SQL（规范 CRLF 发布字节）SHA-256：`dd866bccb32a0464cb55dd6965b1e66dff08a588c9658f4df27fc44a7fc90b32`。
- 元数据：`type=schema; riskLevel=medium; requiresTargetPreflight=true; applyOrder=10`，环境 test/backup/prod，`approvedHook` 为空，无新 hook。
- 依赖：`20261102_mes_route_snapshot_prospective_identity`。
- 仅直接 supersedes：`20261023_mes_route_snapshot_legacy_summary_enforce`。完整链为旧 `20260812_mes_route_version_snapshot_identity_enforce` → 旧 `20261023_mes_route_snapshot_legacy_summary_enforce` → 新 `20261130_mes_route_snapshot_prospective_contract`。
- 原 v1/v2 enforce、其预检及原前瞻触发器 SQL 均保留，不改字节、不移出包，不补记任何历史 APPLIED。

新 SQL 在确认已知 InnoDB、原有字段类型/default/字符集/排序规则和两个既有前瞻触发器后，用一条 ALTER 将两个身份列恢复为可空。它没有任何业务行 DML，不回填 hash、不改 JSON、不改状态、不更新受控引用和审计。执行防护在 ALTER 之前重复预检条件，异常结构和未知触发器明确阻断。

配对只读预检 `target-preflight/20261130_mes_route_snapshot_prospective_contract.preflight.sql` 的 CRLF SHA-256 为 `eb70c8846faf0f54ce16c9514b9a055837ad9d53477478ec7ee506edca9b0460`。它接受已知可空/非空两种来源结构，严格比对原前瞻触发器正文（仅规范空白），不将历史行判成可执行。

持续合同 `database-contracts/mes-route-snapshot-prospective.sql` 已登记到同目录 catalog。每次发布独立验证两列可空以及触发器名称、表、时机、事件、正文和数量；不能仅凭历史 APPLIED 放过后续结构漂移。新/变更/激活版本的数据库身份防护及 Java 精确消费验证共同生效。合同的规范发布 SHA 见 `verification.json`。

## 维护侧必须同步的合同

已安装的 `migration_inputs`、`target_input_plan` 及 `migration_plan` 接受本次无 hook 迁移。三环境本地缓存计划均为新迁移 APPLY、旧 v1/v2 SKIP_IMMUTABLE，构建与运行器顺序一致；52 个受保护本地候选的历史来源校验通过。

但已安装 `intruoyi_runtime_agent.reviewed_snapshot_migrations` 会在 `snapshot_precheck` 报 `Unreviewed route snapshot supersession`，尚不能发布。已在不调用 remote/CLI 的本地测试中复现。不可把“计划不再 APPLY 旧 SQL”写成“运行态不再调用旧 CLI”。

维护任务负责 TDD 和安装，需按本次确切 ID、SHA、依赖、requiresTargetPreflight、空 hook、后继链及持续数据库合同增加受审支持：

1. 保留原 handler 的严格校验与旧包行为，拒绝任意新 ID、错 SHA、错依赖、缺前驱、错后继链、任意 hook 和缺失/篡改当前数据库合同。
2. 对已受审的新策略包，发布前检查和发布终态改走其结构/触发器合同，不再执行已被替代的全量 PRECHECK/BACKFILL/READINESS，也不执行旧 NOT NULL SQL。不得单纯按旧迁移 SKIP 就忽略未经受审的新后继。
3. 保留普通目标预检、迁移账本和持续数据库合同，开后端/开放入口前仍需实际验证；结构错误、未知 trigger、指定版本缺 SOP 或 SHA 不符继续阻断。
4. 安装维护侧修复后，用本次已推送提交新建候选，仅续办测试服；保留原失败报告、调度恢复和旧版本运行证据，不修改封存旧包。

## 源端验证

- `python -X utf8 -B -m unittest scripts.preflight.test_release_source_registration`：5 项 PASS。
- `python -X utf8 -B scripts/tests/route_snapshot_prospective_mysql_check.py`：4 项真实 MySQL 8.0.39 测试 PASS（44.792 秒），仅任务自有合成数据容器，network none、无映射端口，完成后按归属标签删除容器。覆盖旧非空/前瞻可空来源、重复执行、所有历史字段及引用/审计/租户记录摘要不变、新建/变更/发布约束、未知触发器/字段/default/排序规则及发布后漂移阻断。
- Maven 定向运行 `MesProRouteSnapshotSopContractTest` 与 `MesProRouteVersionSnapshotResolverTest`：8 项 PASS、0 失败/错误/跳过，BUILD SUCCESS（9 分 50 秒）；包括新增“历史快照 SHA 匹配但缺 SOP 仍不能消费”回归。命令见同目录 `verification.json`。
- 正式工具从干净规范 CRLF 候选检出验证 941 个迁移、4 项当前数据库合同；三环境缓存历史与计划、52 个封存来源核验通过。这里没有执行目标库预检或正式发布。
- 原始本地日志：`.runtime/route-prospective-20261130/`；新增 MySQL 测试脚本随源码提交，可复现。
