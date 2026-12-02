# 注册证通知迁移准入与页面验收交接

基线 `8fd80e7a9d52e32e1a2606c2dd41b972c6c15e63`，应用改动 `838c566107c2b7e1537db129637973f13ef06372`。

## 发布修复与证据

- 将 `20261201_dcc_registration_certificate_number_label_notify_template.sql` 登记为正式前向迁移，并在该 SQL 的元数据声明必须运行已有目标预检。保留其执行正文、原依赖 `20261126_dcc_registration_certificate_typed_event_notify_template`、原预检和三环境范围。没有修改历史迁移、菜单授权或已发业务数据。本次不需要新增表或数据库结构检查。
- 在 test58/prod57 的维护侧只读结果文件 `prebuild-8fd80e7a9-test.json` / `prebuild-8fd80e7a9-prod.json` 中核对到同一预检返回 PASS（2026-12-02 北京时间 09:03）；候选发布器读取的预检 SHA-256 与两份结果相同，详见 [发布核验摘要](release-verification.json)。原始证据在维护机的 `C:/SpugHandoff/release/private/release-completion-audit-20261202/`。这是基线时刻的只读证据；新包仍按正常流程执行随包预检。
- 全量来源登记单测 5 项通过。本机实际发布器读取 952 项迁移、9 项数据库检查；本机缓存的 test/prod/backup 计划均将本项标为 APPLY，构建与执行计划一致。924 份原已登记常规 SQL 字节不变，56 个受保护历史包校验通过。
- 隔离 MySQL 8.0.39：`python scripts/tests/registration_number_label_mysql_check.py`，2 项通过。用库内真实 DDL 创建共享/租户模板与消息表，执行 09-01 建模板、11-12 租户复制语句、11-20/22/26 历史模板 SQL，断言确实得到含证书类型、固定“注册证号”的旧正文和六个旧参数。对共享模板和两个租户执行新迁移两次，逐行核对新正文及七个参数、发送人、类型、开关、来源、自定义备注；无关或已删除模板、两张消息表的已发快照保持原样。缺失或有歧义的模板身份被阻塞且无写入。使用任务容器与合成消息，未使用服务器业务数据。
- 此迁移影响今后发出的站内信。旧应用不提供新参数，维护切换时不能让旧实例使用新模板发信。已发通知无须重新发送或改写。

## 应用侧证据和需要的真实页面验收

Java 17 / Maven 离线定向测试通过：DCC 29 项（业务事件投递 11、通知取值/文案 16、下载审计控制器 2）；MES 225 项（正式来源适配 R3 7、正式适配 103、目录来源出现记录 20、回执与来源一致性 R2 91、可读名称 4）。无失败、无错误、无跳过。复现命令（在 `IntRuoyiBackend` 执行）：

~~~powershell
mvn -o -pl yudao-module-dcc,yudao-module-mes -am '-Dtest=DccRegistrationCertificateBusinessEventNotificationTest,DccRegistrationCertificateBusinessEventNotifierTest,DccRegistrationCertificateDownloadAuditControllerTest,MesProEdhrFormalReverseTraceAdapterR3Test,MesProEdhrFormalReverseTraceAdapterTest,MesProEdhrFormalReverseTraceCatalogOccurrenceTest,MesProEdhrReverseTraceR2Test,MesReverseTraceDisplayServiceTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
~~~

本轮运行 `node --test` 验证应用提交修改的四个前端套件：`scripts/edhr-reverse-trace-behavior.test.mjs`、`tests/registration-certificate-detail-applications.behavior.spec.cjs`、`tests/unit/log-dcc-sources.test.cjs`、`tests/unit/registration-change-confirmation.test.cjs`（工作目录 `IntRuoyiFronted`）。129 项通过。它们使用组件测试、替代接口或源码断言，不能证明浏览器下载、生产数据或实际用户授权。没有查到能覆盖该应用提交下列完整业务动作的真实页面记录；本轮未执行页面 E2E。

| 范围 | 现有依据 | 在真实页面应当看到什么 |
| --- | --- | --- |
| 批记录反向追溯 | `BatchReverseTracePanel` 按类型和关键词搜索，目录控制器用 `MesReverseTraceDisplayService` 将人员、设备的正式 ID 转成人可读的名称；提交查询仍使用原 ID。组件用例验证跨类型组合、同名不同人不合并、同一设备重复使用折叠、生产和检验来源独立、无名称/条件失效和错误状态。 | 用有权限账号进入已放行批次，看到批次业务编号，按姓名和设备名搜索；验证重复与同名条件、超过 20 项后细化搜索、跨类组合后结果和证据能回到正确来源。无匹配或不可用来源有明确提示；无权限账号看不到受限数据。 |
| 注册证下载与审计 | 详情和证据面板共用下载中状态；`DccRegistrationCertificateFileDeliveryServiceImpl` 核验下载授权、读取文件并记录交付。统一日志新来源调用 `DccRegistrationCertificateDownloadAuditController.page`，同时要求审计角色和操作日志查询权限，按当前租户及 DOWNLOAD 事件过滤。控制器权限注解/缺租户测试和前端适配测试均非完整的授权下载测试。 | 用两种角色、任务自有附件走申请→审批→详情/证据面板下载；快速重复点击只消费一次，核对浏览器实际下载内容。审计账号在“操作日志→注册证下载流水”按申请、文件、下载人查询；无申请号的记录可按另两项查。检查普通账号和其他租户不能读取本租户流水。服务端成功只证明读取文件并登记授权使用；保存失败和授权刷新失败须与服务端交付区别显示。 |
| 注册证通知、续证 | 入库、变更、生效和续证通知从业务快照取编号；FDA 取 `kpNumber`，国内/CE 取 `certificateNo`。通知服务要求新参数，迁移更新共享及租户模板；组件用例涉及收件人确认、错误提示和历史详情缓存。被驳回续证在“我的申请”重新载入当前证件并检查权限及待生效/审批状态。 | 在测试租户通过页面分别触发 FDA、国内、CE 通知，在收件人站内信核对证书类型、编号值与标签、日期，无未替换参数；FDA 的 K/P 号应与普通证号可区分。检查旧通知正文/已读状态不变，变更需确认时由指定收件人确认。用被驳回的续证检查允许重新发起和不能重提时的提示。 |

验收使用 Playwright、真实账号与任务自有数据；申请、审批、下载、发信触发和确认均由页面完成。该清单是验收范围，不是执行结果。此次应用侧任务未构建发布包或操作服务器。
