# 领料来源与菜单分组的发布登记

本页保留初次登记提交 `b60b6a1ce` 的验证记录。随后发现菜单路径及测试起点同时写错，下面原有的三项菜单测试不能证明真实历史起点可迁移。该问题的修正与最新验证见 [生产放行路径纠正](path-correction.md)；初次 `release-verification.json` 中的菜单 SQL/预检哈希已由新记录替代。

基线为 `629e8a45ea13119dd6a986d44198ce1b2b239f6d`。本次只补齐应用侧发布输入、只读预检和必要的数据库结构检查；没有连接服务器、执行正式数据库写入或发布应用。

## 处理结果

- 将 `20261201_mes_active_order_pick_source.sql`、`20261201_mes_process_navigation_grouping.sql` 登记为正式前向迁移。两份新 SQL 仅增加 `requiresTargetPreflight=true` 元数据，执行正文与基线完全一致；没有修改已登记的历史迁移。
- 领料来源预检要求现有活跃订单表、版本字段、领料绑定索引及 InnoDB/utf8mb4 默认值符合条件，并拒绝任何已有目标列、同名历史表或视图。不会将部分执行或未知结构当作已迁移。
- 菜单预检核对四个目录、工艺流程/工序/工艺/损耗原因/生产放行页面的身份，以及有效的套餐菜单数组，与原迁移的写入前条件一致。
- 新增 `mes-active-order-pick-source` 当前数据库检查，核对两个订单字段、四个历史字段、默认值、字符集、事务引擎及按租户/订单/版本组成的主键。此检查独立于迁移执行账本，不把结构存在当作迁移凭据。
- 菜单关联沿用基线已有的 `config/menu-migrations.json` 登记；没有新增页面、权限或业务数据。

## 数据库要求的业务依据

| 节点 | 核对依据与影响 |
| --- | --- |
| 页面入口 | `IntRuoyiFronted/src/views/mes/pro/processpool/ActiveOrderSubmissionDetailPage.vue:24` 按维护权限和只读状态展示领料编辑器；`components/OrderPickEditor.vue:143` 调用领料来源接口，提交版本号、来源和明细，错误显示在页面。 |
| 接口与前置条件 | `OrderPickRegistrationController.java:15` 要求组长维护权限；`OrderPickRegistrationService.java:41` 起核对订单归属、活跃状态和已引用状态，保存时锁定订单，拒绝过期版本及不属于该订单的物料。文件均在 `IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/` 的对应 controller/service 目录。 |
| 写入 | `OrderPickRegistrationService.java:90` 在同一事务追加历史并更新当前选择；`dal/mysql/pro/processpool/team/MesProcessPoolActiveOrderMapper.java:18` 起实际读取引用标记、插入三列身份主键并更新选择与乐观锁版本。这是新列与历史表必须存在的依据。 |
| 下游读取与引用 | `service/pro/frontline/ActiveOrderSnapshotResolver.java:24` 读取当前选择；`MesFrontlineProcessMaterialServiceImpl.java:87` 将手工领料证据带入冻结物料；`service/pro/feedback/frontline/MesProFrontlineFeedbackSubmitServiceImpl.java:149` 起锁定选择并标记已引用，使后续维护受到原有引用规则约束。 |
| 菜单与授权 | 菜单 SQL 只移动已有页面并调整顺序；目标目录授权仅授予原先拥有工艺流程或损耗原因页面的角色/套餐。独立 MySQL 用例验证无关角色、套餐与菜单不变，重复执行不产生顺序和授权漂移。 |

以上仅用于确定本次发布所需的数据库条件，不构成整条应用流程的 E2E 验收。

## 验证

- `scripts/preflight/test_release_source_registration.py`：5 项通过。
- `scripts/tests/active_order_pick_source_mysql_check.py`：3 项通过。覆盖迁移前后原订单全部旧字段一致、新字段初值 NULL/0、历史表为空、中文及四字节文本、主键冲突、结构漂移、重复执行拒绝、已有列/表/视图拒绝、错误默认值与依赖索引拒绝。
- `scripts/tests/mes_process_navigation_mysql_check.py`：3 项通过。覆盖菜单位置、角色及套餐的授权边界、重复执行、页面/目录身份变化及无效套餐数组。数据库本身拒绝套餐 SQL NULL，预检另行拒绝 JSON null、对象和无效 JSON。
- 测试只使用本任务创建的 MySQL 8.0.39 容器，`--network none`、无宿主机端口、临时数据卷，结束后检查所有权并删除。修正共享测试启动探测：只通过容器内 TCP 连接最终 MySQL 进程，避免将镜像初始化阶段的临时 socket 服务误判为已启动。
- `scripts/preflight/check-menu-migrations.py` 及 `--staged`：通过。
- 本机已安装发布器从 Git 规范化的干净候选 SQL 目录收集到 948 项迁移、8 项当前数据库检查；新预检均只读、依赖排序正确。
- 919 份基线常规迁移的规范化字节保持一致；两份新迁移执行正文保持一致；本机缓存中 54 个受保护发布包的历史校验全部通过。
- 使用本机只读状态缓存检查 test/prod/backup 三套计划，两个新增项均为 APPLY，构建端与运行端计划一致，运行端快照迁移检查通过。完整摘要及规范化 SHA-256 见同目录 `release-verification.json`。

上述计划来自本机缓存，不是对服务器当前数据库执行预检。实际发布仍须由维护任务使用最终提交重新构建，再对目标数据库执行随包预检和迁移后检查。本轮不操作维护任务的固定证据工作区 `C:/SpugHandoff/release/app-refresh-20261201`，也不处理主工作区原有的验证文档和报告改动。
