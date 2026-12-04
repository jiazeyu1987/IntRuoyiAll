# 12 月 4 日前端回归修复与验证边界

基线为 `aa59d211c5ae27f55cf4623a14f0510a24b35afe`。本次仅修改测试与验证记录，未修改生产代码、菜单权限、路由或 SQL。执行环境为本机独立工作区，未执行服务器部署。

## 9 项失败的原因与处理

在原始代码上运行五个失败文件，结果为 22 项、13 PASS、9 FAIL。沿实际入口和后端调用链核对后，调整如下：

| 原失败数 | 文件 | 实际变更与等价检查 |
| --- | --- | --- |
| 4 | `active-order-rebuild-evidence.behavior.spec.cjs` | `96e3fb422` 已删除数量冲突推荐重建入口。执行当前 `ActiveOrderProcessProgress.vue` 的只读加载逻辑，检查正式工序数量、长整数 ID、读取失败、前置身份缺失和过期请求；同时确认组件仅导入详情 GET，未重新引入重建或模拟操作。后端清理保护由下述静态链路检查及 12 项 Java 测试覆盖。 |
| 2 | `active-order-test-reset-behavior.spec.cjs` | 同一提交已删除旧冲突提交标志和处理器。检查其保持移除，继续验证现存 7 类繁忙状态互斥、重置流程以及固定测试订单准备处理器；删除测试自身的替代计算状态，改用真实 computed。 |
| 1 | `production-leader-active-order-rebuild-static.spec.cjs` | 核对当前展开行使用只读工序进度组件，原重建 API 包装仍存在但主工作台无调用，行内放行入口仍保留。 |
| 1 | `team-leader-active-order-rebuild-release-lock-static.spec.cjs` | 从维护接口、权限、当前登录人追踪到事务服务：锁定订单并验证归属与 ACTIVE 状态，重新读取预览、检查放行及历史证据，然后才允许清理。删除确认标志不能跳过保护，清理不能删除放行申请。 |
| 1 | `mes-schedule-order-tab-controls-toolbar-static.spec.js` | `c97ef0f2a` 已删除全局 Footer。检查 AppView 不导入或渲染 Footer、不保留页脚高度；保留工具栏布局和路由元数据的相关检查。 |

重建业务依据：`MesProcessPoolTeamLeaderController.java:404/413` 的预览和维护命令；`MesTeamLeaderActiveOrderServiceImpl.java:1607` 的重建事务及其 `requireActiveOrderForRebuild`、`requireNoReleaseApplication`、`requireNoRebuildEvidence`。Java 实测包含有证据时无论是否确认删除都拒绝、完工回执与冻结阻断、已有放行阻断、无证据重建和审计失败回滚。未将“前端入口已删除”视为后端保护自动通过。

## PQC 分组和批量审批覆盖

PQC 分组从前端分组状态与组件操作进入 `MesFrontlineDeviceAccountController.java:249/256`：需要报工创建权限及 PQC 角色，服务使用真实登录人。`MesFrontlinePqcContextServiceImpl.java:318/381` 校验操作人、锁定可编辑订单与任务，依据正式冻结来源创建首检、巡检和适用末检。删除前逐项检查状态、提交事件、内容摘要、事件记录和件明细；整组无提交证据才撤销待办并删除该组，随后记录操作日志。

本次执行的 25 项 `MesFrontlinePqcPatrolRoundTest` 覆盖独立分组、同阶段跨组区分、只删除本组待办、各类提交证据禁止删除，以及巡检来源、数量、轮次、放行与冻结约束。前端清单同时覆盖分组状态与草稿隔离、检验类型、继续检验等；其中三个真实 Chromium 组件测试文件共 10 项通过。它们使用组件夹具，不能称为真实账号业务 E2E。

批量审批入口在 `TeamLeaderWorkbenchPage.vue:675`，使用现有复核权限和可审批行规则（`:4966`）。`BatchSubmissionApprovalDialog.vue` 先校验全批次的显示上下文，生产报工另读取各订单当前分配版本，再逐条调用现有带签名的命令。后端经 `MesProcessPoolTeamLeaderController.java:262` 读取实际登录人，进入 `MesTeamLeaderSubmissionReviewServiceImpl.java:96` 的事务、账本锁、当前复核上下文与签名检查；复核记录写入（`:274`）后，PQC 批准走正式汇集（`:277`）、审计和交接。

新增 `tests/unit/batch-submission-approval.test.cjs`，执行真实 Vue 脚本和正式动作失效保护，在 API 边界注入测试依赖。9 项通过，覆盖长整数身份及预期复核版本、全批校验后再写、逐条签名、失败后停止及准确的部分成功提示、生产分配版本、重复点击，以及路由/账号/角色/卸载导致旧动作失效。

## 运行结果

- 原发布清单 61 个文件，加新增批量审批测试，共 62 个文件：**713 PASS / 0 FAIL / 0 SKIP**。
- Java 定向运行 `MesTeamLeaderActiveOrderServiceTest#rebuild*` 12 项，以及 `MesFrontlinePqcPatrolRoundTest` 25 项：**37 PASS / 0 FAIL / 0 ERROR / 0 SKIP**；Maven BUILD SUCCESS。
- 菜单迁移登记检查和本工作区槽位端口检查通过。此工作区未启动服务；本机主环境的更新、迁移和启动另行记录。
- 原始 TAP、Maven 日志在本工作区 `.runtime/release-regression-20261204/`。可交接的文件清单、命令、计数与证据摘要见 `validation-manifest.json`。

## 限制

本次没有使用真实账号在业务页面上创建检验组、提交检验结果或签名批量审批。组件测试注入的 API 依赖不证明真实网络鉴权、签名验真、数据库持久化和下游汇集已完成。Java 测试为定向服务测试，不是完整后端回归；未做多人并发端到端验收。以上结果不代表注册证历史数据问题已解决，也不代表测试服或正式服已发布。
