# 电子签名标准与逐项验收

生产人员在 23 日做完工序，24 日才签名，可以把实际完成时间选为 23 日。业务表格和签名列表显示 23 日，点击电子签名可在详情中查看 24 日的签署时间。未选实际完成时间时，页面、业务统计和导出按同一笔电子签名的服务器签署时间计算。历史记录也适用，保留原始空值供验签和重试核对。提交时间单独保留，不得拿其他人的复核时间、提交请求时间或打开页面的时间代替实际完成时间。

[统一规则](../../config/electronic-signature/standard.json)规定所有签署入口共同遵守的行为。[业务清单](../../config/electronic-signature/actions)按角色、入口、业务决定和轮次拆分。每行写明用户能做什么、前置条件、页面、接口、业务服务、签名调用和预期结果。多个业务分支可以共用同一弹框和动作代码。一个分支通过不能推定其他分支也通过。

## 如何判断验证到了哪里

离线报告把每个业务动作与 12 条规则交叉。先按业务组筛选，再点动作查看代码位置和证据。上方的公共测试只计一次。表内同一个测试可以与多个动作有关，表格数量不能与测试实例数量相加。

| 显示 | 可以据此判断的内容 |
| --- | --- |
| 证据项齐全 | 这个业务分支有可核对的入口，12 项均有专项证据，6 项页面必验规则也有对应操作。公共检查与证据收集均成功。按清单计数，证据覆盖的情形见详情 |
| 页面 | 真实页面操作或回读。可按“签署操作”和“仅回读”筛选动作。回读只能证明已存记录与下游结果 |
| 关联 | 该动作关联的测试通过。点开核对具体断言，有些只验证某个业务分支或使用测试替身 |
| 结构 | Vue 模板与提交方法的静态关联已检查。不能证明特定用户能打开页面或请求实际传到了服务器 |
| 待补 | 未登记此动作在这条规则上的专项证据 |
| 未完成 | 已登记的测试缺少结果或被跳过 |
| 失败 | 关联测试或页面核验失败。成功的页面回读不能覆盖失败的测试 |
| 入口待确认 | 未证明前端可达，原因写在该动作的 `gap` 字段。保留后端代码不能证明入口存在 |

## 统一规则

| 编号 | 签署和核对要求 |
| --- | --- |
| R01 | 正式签署使用 `ElectronicSignatureDialog`。全屏切换不能丢输入，不同签署对象不能沿用凭据。仅身份核对和个人设置单列 |
| R02 | 根据实际签署人的设置使用密码或六位 PIN。分清设备账号、本人系统账号和员工档案。密码原文传递。设置读取失败时停止签署 |
| R03 | 实际完成时间选填，手选按北京时间精确到秒。留空时按本次电子签名时间计算，不写回原始声明。重签使用本次重签时间。提交前从当前会话读取，禁止重复提供时间 |
| R04 | 服务器记录真实签署时间，独立于实际完成时间。签署人不可改写服务器时间 |
| R05 | 业务校验当前租户、人员资格、任务、对象、版本和状态。统一服务核对已登记业务模块、动作、对象及签署策略 |
| R06 | 正式签名只通过统一执行器新增到 `system_electronic_signature`。关联表只记录业务关系。草稿与模拟操作不作为正式签名 |
| R07 | 业务结果与签名在同一事务内生效。后续办理或审计失败应回滚。批量操作按业务定义区分逐行提交与整组原子提交 |
| R08 | 同一次请求的原样重试返回原结果或明确已签署。核对原签名、业务对象、人员、版本、内容、意见和完成时间。新增、清空或变更时间不得覆盖原记录 |
| R09 | 退回重提、复核、更正、重封等按正式任务、修订或轮次区分，保留旧证据。相同正文也可能对应不同轮次 |
| R10 | 按租户与读取权限检索统一记录。核对原签人、动作、签名意见、两种时间、原始内容和核验状态，不混用当前资料 |
| R11 | PDF 使用统一核验结果与签署时冻结的图片。无效证据、图片不符或缺失必须阻止导出。文控多签名导出另核对文件及版本 |
| R12 | 资格、凭据、时间或签署失败不得推进业务。结果不明时核对原回执，禁止自动创建第二次签署 |

### 实现位置

- [通用弹框](../../IntRuoyiFronted/src/components/SignatureCredentialInput/ElectronicSignatureDialog.vue)管理确认、等待、错误和全屏挂载。[凭据组件](../../IntRuoyiFronted/src/components/SignatureCredentialInput/SignatureCredentialInput.vue)读取个人设置。[时间会话](../../IntRuoyiFronted/src/components/SignatureCredentialInput/signatureTime.ts)按弹框隔离输入，统一请求层只对本次签署传递 `X-Signature-Business-Time`。
- [签名服务](../../IntRuoyiBackend/yudao-module-signature/src/main/java/cn/iocoder/yudao/module/signature/service/ElectronicSignatureServiceImpl.java)负责签署资格与策略检查。[事务执行器](../../IntRuoyiBackend/yudao-module-signature/src/main/java/cn/iocoder/yudao/module/signature/service/ElectronicSignatureTransactionExecutor.java)写入签署事实与创建审计。业务模块继续决定谁可以办理哪个任务。
- [迁移脚本](../../IntRuoyiBackend/sql/mysql/20261225_unified_signature_projections.sql)提供文控和 MES 的只读视图、业务关联表和草稿活动表。按迁移依赖先应用实际完成时间字段迁移。不回填、不复制、不改写历史签名。
- 在上述迁移之后应用[批记录人员快照视图](../../IntRuoyiBackend/sql/mysql/20261226_mes_signature_personnel_snapshot.sql)。正式表单的提交、表单复核、字段变更、复核通过、批准、驳回和归档封存会保存签署时的账号、部门、岗位和角色。组织信息不完整时仍可签署，缺失项显示“未记录”。回读和重试沿用原签署证据。模拟完工单独读取模拟活动记录。
- [查询映射](../../IntRuoyiBackend/yudao-module-dcc/src/main/resources/mapper/signature/governance/SignatureGovernanceRecordMapper.xml)供记录列表和详情共用。[核验与 PDF](../../IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/signature/service/records/SignatureGovernanceRecordServiceImpl.java)按统一编号回读签署证据。文控核对文件后调用同一个多记录 PDF 服务。
- 工序开始、逐工序正式绑定的批记录、只读 `formBindings` 的表单槽位分别核对。找不到来源就停止相应动作，不跨来源推断或补齐。

### 两种时间如何传到下游

- [统一签署回执](../../IntRuoyiBackend/yudao-module-signature/src/main/java/cn/iocoder/yudao/module/signature/api/dto/ElectronicSignatureResult.java)中的 `signedAt` 和 `businessOccurredAt` 取自同一笔正式记录。首次成功和原样重试返回同一组时间。业务事件保存回执里的值，不在下游重新读取请求头或用当前时间补值。一次工序检验关联多条结果时，各结果引用同一笔签名。
- [PQC 复核记录](../../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/frontline/MesFrontlinePqcReviewHistoryReader.java)按每轮复核对应的签名读取人员和时间。[一线检验页](../../IntRuoyiFronted/src/views/mes/pro/feedback/FrontlineFixedTemplatePanel.vue)分别显示检验员和复核人的实际完成时间，点击各自的签名可查看该次签署时间。[页面片段测试](../../IntRuoyiFronted/tests/frontline-pqc-review-history-view.test.mjs)在独立浏览器中渲染实际表格，检查跨日记录和未填记录。该测试不办理真实复核。
- 记录列表、详情和 PDF 对同一签名使用相同的业务名称和意见。批记录变更按租户及执行记录取编号，整批变更按批次关联。现场更正、巡检更正、工单异常和放行演练按各自对象展示。系统填写的处理原因不显示为本人签署意见。保存的签署原文不变。

### 签署方式与办理结果

- [统一入口检查](../../IntRuoyiFronted/tests/unit/electronic-signature-entrypoints.test.cjs)核对组件传参，业务页面不能自行覆盖密码或 PIN 方式。[一线 PQC 的单签与批签](../../IntRuoyiFronted/tests/unit/frontline-pqc-signature-credential.test.cjs)共用签署人设置。设置有变化时重新读取，切换对象或签署方式时清除旧输入。读取失败时禁止提交。
- [PQC 生产放行](../../IntRuoyiFronted/src/views/mes/pro/production-release/PqcProductionReleasePage.vue)在直接成功与超时后找回回执两条路径核对业务对象、决定、意见和选填时间。回执已确认时，刷新失败单独报错。回执尚未确认时，清除凭据并禁止同一业务重复提交。
- [审批中心](../../IntRuoyiFronted/src/views/approval-center/index.vue)刷新待办失败时，当前请求清掉可继续办理的旧行并显示错误。较早的请求不能清空新列表。[列表测试](../../IntRuoyiFronted/tests/unit/approval-center-latest-list.test.cjs)核对刷新和过期响应两条路径。该测试使用页面中的实际列表方法，未办理真实审批。

### 跨模块自动验证的范围

[跨模块测试](../../IntRuoyiBackend/yudao-server/src/test/java/cn/iocoder/yudao/module/signature/service/CrossModuleSignatureExportTest.java)在 `yudao-server` 中同时加载签名、文控、MES、审批和展厅的相关代码。[测试数据库](../../IntRuoyiBackend/yudao-server/src/test/java/cn/iocoder/yudao/module/signature/service/SignatureExportDatabase.java)在隔离的 H2 上执行真实写入、创建审计、分页筛选、详情、核验和导出，用 PDFBox 核对文字和图片，并检查图片或时间不符时是否阻止导出。测试从授权完成后的统一写入开始，签名图片存储使用测试替身，部分签署内容按对应业务格式构造。不同角色、不同决定共用一种格式时，R10 和 R11 可以关联同一测试。该测试只证明这种格式可正确回读和导出。角色能否办理、业务是否回滚和真实页面操作须单独证明。

### 批记录的签署与回读

- [填写页](../../IntRuoyiFronted/src/views/mes/pro/edhr/ExecutionPage.vue)把“保存草稿”和“签署变更”分开。草稿不产生正式签名。签署变更使用统一弹框，明确变更的字段、附件和原因。签名格也打开同一弹框。任务、版本或待签内容改变后须重新核对。只有附件发生变更时也要先保存或签署，再提交或复核。
- 普通工序提交不附带审核人。需审批的表单按签名格选择审核或批准人。单一候选人自动选中，多人时必须选择。候选人读取失败、无可用人员或选中人员不再有效时停止提交。提交需要明确的成功回执。复核回执须与执行记录、修订、审计链和表单内容相符。
- [批次时间线](../../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/MesProEdhrBatchExecutionServiceImpl.java)通过[统一签名视图](../../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/dal/mysql/pro/batchrecord/MesProBatchRecordExecutionSignatureMapper.java)读取批次签署。来源类型限定为批次和整批作废，再按批次编号过滤。工序事件与批次编号相同也不能混入。批次和表单签名分别保留实际完成时间及系统签署时间。
- 批记录归档 PDF 与签名证明 PDF 用途不同。填写页确认已封存、执行编号、文件类型、归档编号和封存签名编号后才显示归档成功。封存审计失败时回滚签名关联和业务变更。导出签名证明须从签名记录核验原始证据和签名图片。
- [提交与回执测试](../../IntRuoyiFronted/tests/unit/field-change-signature.test.cjs)执行实际页面方法，使用测试替身代替网络请求。它能证明页面如何处理选择、时间和失败回执，不能替代真实用户签署。

### 文控签署、查询和证明

- [文控签署](../../IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/service/file/DccControlledFileSignatureSubjectAdapter.java)在绑定服务器时间时再次核对文件身份。正文、版本、编号、标题或文件名发生变化时停止签署。统一记录保留签名当时的文件信息，后续改名不改变证明。
- [文控查询和核验](../../IntRuoyiBackend/yudao-module-dcc/src/main/java/cn/iocoder/yudao/module/dcc/service/file/DccElectronicSignatureManagementServiceImpl.java)按签署时的文件编号筛选，比较统一证据和文控视图中的动作、人员及两种时间。分发签收也从签署证据取原流程。当前文件入口用于打开详情，人员快照用于显示签名人。
- 原件删除后，文控签名列表仍可按签名编号查看保留证据。原件状态和签名自身的核验结果分开展示，无法再用原件或受控副本做比对。原件仍存在时，沿用原有的文件访问权限和 PDF 查看流程。
- 统一记录区分通用动作与具体文控含义。文件级证明按签署先后逐笔显示原编号、标题、文件名和版本。下载文件名使用最后一笔签名的编号和版本。签名栏显示实际完成时间，签名证据保留原始签署时间。分发确认、节点处理时间和选定的生效时间保持各自含义。
- [签署与查询测试](../../IntRuoyiBackend/yudao-module-dcc/src/test/java/cn/iocoder/yudao/module/dcc/service/file/DccDelayedSignatureRoundtripTest.java)和[两种 PDF 断言](../../IntRuoyiBackend/yudao-module-dcc/src/test/java/cn/iocoder/yudao/module/dcc/service/file/DccSignedPdfAssertions.java)使用隔离 H2 数据库。测试对 MySQL 查询语法做适配，生成和解析实际 PDF。账号目录、组织、文件存储和部分流程使用测试替身。各分支的验证范围见清单。真实页面签署和下载另行取证。
- 上述签署测试的 `workflowProducerPersistsTimesAndVerifiesOriginalRound` 从文控签署服务开始，对上传、修订、作废及外来文件的每个已列组合分别验证密码和 PIN。测试调用系统账号的签署方式选择、本人凭据核验和统一写入。先输入另一种方式的有效凭据，要求系统拒绝且不留下签名。随后使用设置中的凭据，核对认证方式、模块、对象、版本、节点和动作。多个角色使用同一节点及动作时，共用这一段服务证据。角色能否进入和流转仍需另验。

### 文控样本和签名证明

[CSV 验证包](../../IntRuoyiFronted/src/views/signature-governance/components/CsvPackageGovernanceListPane.vue)、周期复核和长期留存共用[选择框](../../IntRuoyiFronted/src/views/signature-governance/components/DccSignatureSamplePicker.vue)和[样本查询](../../IntRuoyiFronted/src/views/signature-governance/components/useDccSignatureSamples.ts)。按受控文件编号查询，核对版本、动作、签署人快照和签名编号后手动选择。切换查询条件、翻页或失去权限时清除原选择。查询结果晚到时不能覆盖新选择。选中后重新读取签名核验结果，核对签名和文件身份、编号、版本、签名人、证据校验码及两种时间。核验期间禁止应用。核验失败、返回身份不一致或权限改变时禁用该样本。文件校验码与签名证据校验码分别使用。

导出前还须核对该文件的读取权限。CSV 中的文控签名证明包含所选文件的签名记录。后端逐条核验，使用统一 PDF 服务生成文件。字段审计卡片按操作日志角色和字段审计查询权限进入“操作日志”的字段来源，查询权限不授予导出权限。[样本测试](../../IntRuoyiFronted/tests/unit/signature-governance-samples.test.cjs)验证页面选择和提交方法，真实下载还要在自有受控文件上验证。

CSV 中的批记录归档使用历史追溯页上的完整批次执行编码。批次查询、归档查询和下载三项权限都须具备。列表支持模糊查询，必须只返回一条且编码完全一致。最新归档应属于该批次、已密封且为最终 PDF。服务端下载前还核对读取范围、存储证据、PDF/A 和文件校验码。归档下载单独核对，不计作 R11 的签名证明。

### 业务分支的核对重点

| 办理场景 | 必须对应的原始记录和结果 |
| --- | --- |
| 偏差管理员发起、生产组长发起 | [发起服务](../../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/MesProEdhrDeviationServiceImpl.java)重试时核对原发起人、请求键和请求摘要，再由[签名服务](../../IntRuoyiBackend/yudao-module-mes/src/main/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/MesProBatchRecordExecutionSignatureService.java)核对原偏差、签名动作、签署人、内容和实际完成时间。只允许原样重试复用回执。首次派发失败时撤销本次事务写入。两种角色各有独立事务测试 |
| 偏差编制、验证、部门负责人、QA、质量负责人、管理者代表 | [逐节点事务测试](../../IntRuoyiBackend/yudao-module-mes/src/test/java/cn/iocoder/yudao/module/mes/service/pro/batchrecord/MesDeviationNodeSignatureTransactionTest.java)按六个节点分别覆盖权限、指定人、版次、统一签名与待办回执。写签名后遇到待办状态冲突，签名和待办更新都要回滚。意见或完成时间改变时不能复用原签名 |
| 文控审批、退回、转办及加签 | 签署时固定原流程、当前任务与操作目标。任务或轮次改变时不能把旧签名用于新任务。签后办理失败要回滚 |
| 生产报工退回更正 | 班组长办理时，两类员工均提交当前退回轮次。系统员工由原员工签署，弹框按原员工设置显示密码或 PIN。档案员工保留原始身份，由责任班组长签署。提交时锁定最新复核记录，再核对轮次和报工修订，防止过期退回被当作普通更正办理 |
| 可选表单与特殊节点跳过 | 核对批次、任务、办理人、原因、待办及前后附件。密码和 PIN 不进入业务摘要。只做一次正式签名，签名编号无效或业务更新零行都不得推进 |
| 批次质量终态拒收 | 核对租户、锁定批次、检查状态和签署回执。更新成功后才能取消活动任务。此动作与创建不合格评审分开 |
| 正式字段变更 | 签署人、填写任务、意见、版本和实际完成时间必须对应原请求。原样重发可取回原回执。纯附件变更无字段行时同样要查绑定。密码和 PIN 均可核验 |
| 草稿会话保存 | 未请求正式签名才可写草稿活动。请求签署却缺少凭据时拒绝。详情和字段审计 PDF 写明会话保存，不显示为签署成功或失败 |
| 上市放行 | 现行页面通过审批中心办理。后端内联批准还须核对已签放行资料。资料缺失时停止，内联签署调用成功不能证明已获批准 |

字段审计 PDF 用于核对字段变更、操作人和保存证据。R11 单独核对从统一签名记录预览和下载的签名 PDF。字段审计导出成功不能代替 R11 验收。

## 运行检查

从 worktree 根目录执行。结构检查只需 Git 和 Python 3.12，不启动应用、不连接业务数据库。

```powershell
python -X utf8 -m unittest discover -s scripts/tests -p test_electronic_signature_gate.py
python -X utf8 scripts/preflight/check-electronic-signatures.py
```

[CI 配置](../../.github/workflows/electronic-signatures.yml)对拉取请求和推送到 `int_main` 的改动执行上述两条命令。它会比对现有适配器动作、清单、页面提交方法、测试声明、服务调用和正式写入位置，检查常见的独立签名输入、绕开服务写表、缺少时间捕获及查询和导出脱离公共实现等情况。检查基于仓库当前的声明和调用方式。动态调用、复用原动作代码的新业务分支、权限或运行时条件仍须人工沿业务链核对。

在本地使用已安装的 Java 17、覆盖 `yudao-server` 及其依赖模块的 Maven 离线依赖、Node、前端依赖和 Playwright Chromium 跑[自动回归](../../scripts/preflight/run-electronic-signatures.ps1)。每轮使用新目录，避免沿用旧测试报告。命令不会触发真实签名。在清理或打包前收集本轮 Surefire 报告。收集器核对全部已登记的测试类，再整体替换汇总。收集失败会保留原文件并阻止把旧结果用于新报告，须重新收集完整测试结果。

```powershell
$run = 'output/esig/check-' + (Get-Date -Format 'yyyyMMdd-HHmmss')
.\scripts\preflight\run-electronic-signatures.ps1 -EvidenceDirectory $run
```

脚本读取[回归清单](../../config/electronic-signature/regression.json)，先核对结构，执行 Maven，再按完整类名提取本轮 Surefire 用例名称和结果，执行前端类型检查、Node 单测和静态检查，最后生成 `matrix.html`。Java 结果须在重新打包清空目标目录前收集。Node 测试包括 Vue 模板和 TypeScript 提交方法的解析、PQC 复核表格的独立渲染。它们不登录业务系统。类型检查、构建、浏览器操作要分别记录，不能凭一份矩阵推断它们都已执行。

审批和放行另有[扩展请求测试](../../IntRuoyiFronted/tests/approval-center-ac07-round5-request-chain.test.mjs)。在 `IntRuoyiFronted` 下使用以下命令单独复查分页、签署回执和不确定结果。这些测试使用隔离请求，前缀为测试文件内的分组名，与本标准的编号无关。全文件失败项应另行记录，不能用筛选通过代替整组通过。

```powershell
node --test '--test-name-pattern=^R6 |^R9 |^R10 |^actual frontline handler wrapper Axios' tests/approval-center-ac07-round5-request-chain.test.mjs
```

真实页面验证须使用 Playwright、获准环境与任务自有数据。先核对租户，从实际菜单进入页面。签署、查询、核验、预览和下载都在页面完成。优先使用同一业务的两个窗口，核对原样重试以及时间增删改、意见变化后的结果。记录签署前后业务状态和签名笔数。无页面入口时明确登记，不用接口或数据库代办。

将本轮脱敏证据置于 `$run/pages/`，在 `$run/pages.json` 按动作和规则登记数组。每项包含清单中的 `id`、规则 `rule`、操作类型 `kind`、仅限已核对内容的 `note`、以 `pages/` 开头的相对文件名 `file` 和 `status`。状态只接受 `passed` 或 `failed`。办理签署时用 `signing`，查询已有记录、预览及导出用 `readback`。回读不能用来证明弹框或凭据操作。证据文件应可复核，不能存放密码、PIN、令牌或连接信息。报告检查引用及结果，证据内容需由验收人复核。引用同一任务先前的页面证据时，在说明中写明原始轮次和本次重新核对的范围。重启后的回读不得计为新增签署。

```powershell
python -X utf8 scripts/preflight/check-electronic-signatures.py --evidence $run --report "$run/matrix.html"
python -X utf8 scripts/preflight/check-electronic-signatures.py --evidence $run --strict
```

普通证据模式遇到已登记测试缺失、失败、跳过或无效页面证据会报错。严格模式还要求所有入口已确认、每格有实测或对应测试、公共测试通过。每个动作的 R01、R02、R03、R04 须有签署操作证据，R10、R11 须有页面证据。只有弹框结构检查或回读两种时间不能满足严格验收。当前存在缺口，严格模式应返回非零。

## 接入新动作

1. 在对应业务组增加稳定的 `id`。同一按钮在不同决定、执行人或业务轮次下有不同结果时分行。更新角色、前置条件、预期结果及 `module` 和 `action`。
2. `ui` 记录相对前端 `src` 的组件路径和实际确认方法。接口、服务及调用统一服务的方法分别填写 `api`、`service`、`writer`。引用采用 `文件名#方法名`。未确认入口的原因单独写入 `gap`。
3. 每个动作至少登记一项业务专项测试，`tests` 按规则关联具体断言。Java 使用 `类名#方法名`，回归清单使用完整类名，前端使用相对前端根目录的测试文件路径。公共测试只放在公共规则中。使用测试替身或仅覆盖失败分支时，用 `testScope` 写明边界。检查变更的实际成功、拒绝、重试及回滚路径。
4. 用同一轮代码生成矩阵，核对页面和下游证据。发现未登记动作或失效方法时修正清单或代码。只有确属凭据设置、内部未调用方法或无写入定义才登记有明确原因的例外。

## 当前边界

| 分组 | 仍待确认的入口 |
| --- | --- |
| 批记录 5 项 | Excel 首次封存和重新封存、整批作废的流程和直接生效两条分支、批次质量终态拒收 |
| 文控 2 项 | 外来文件申请人补正直接签署、内部政策适配器的正式调用入口 |
| 一线 1 项 | 已提交巡检更正所属轮次。现有填写页未找到触发方法 |
| 其他 2 项 | 已批准报工直接更正分配后重审、后端直接批准上市放行。报工历史中的撤回批准与直接更正分开核对 |

生产放行演练和上市放行演练仅适用于指定的“测试A”环境。本地“测试1”不能用来验收这两个演练。仅有定义的 `MES:BATCH_CLOSE` 和 `DCC:DISTRIBUTION_SIGN` 也不能算实际签署入口。外来文件文控批准采用顺序 32，介于文控审核 30 和延迟确认 35 之间，调整业务顺序时应同步复核适配器与测试。

本地开发如停用了创建审计，页面和 PDF 的核验结论仅限实际启用的维度。服务器时间和外部可信时间分开报告。H2 片段测试不能替代 MySQL 正式批记录的完整查询验证。
