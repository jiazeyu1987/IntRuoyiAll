# ERP 同步目标编号迁移与发布停写边界

1. 修复基线为 `0f55fc9c5358d624de292d2cb7bf37e5b6f18f8c`。本次只新增迁移登记、准入及当前数据库合同，不修改 Java、页面、调度、两服数据或历史 SQL。两服旧版仍由发布线程管理。

2. 应用依赖链：生产订单按编号同步 `MesKingdeeProductionOrderSyncServiceImpl.syncByCode` 校验完整编号（最多100字符），传入 `ErpKingdeeSyncCommand.targetCode`；运行事务 `start` 在独立运行记录保存该编号，成功/失败记录均保留；`complete` 拒绝按编号结果推进增量水位；`ErpKingdeeSyncRunMapper.selectPage/listFilterFields` 查询及筛选使用目标列。因此新版本启动前必须真实增加列及索引，不能排除 SQL、虚构已执行或回填历史编号。

3. 保留 `20261128_erp_kingdee_sync_target_code.sql` 原文，发布 CRLF SHA256 为 `b757f65db49cdc1001de0ac97d932ededdea795455318f9521ab611bfb19ada5`。将它登记为正式 migration，并通过现有 `migrationDependencies` 校验和机制增加依赖：`20260612_erp_kingdee_sync_runtime → 20261129_erp_kingdee_sync_target_admission → 20261128_erp_kingdee_sync_target_code`。日期不是执行顺序，依赖决定顺序。

4. 新准入迁移为 `type=schema; requiresTargetPreflight=true; applyOrder=1`。发布前 SELECT 与停写后的存储过程复核相同条件：基础表为 InnoDB，原有 `trigger_type/sync_type/tenant_id/deleted` 结构符合正式来源，目标列和目标索引均不存在。缺依赖、部分 DDL 或无入账的完整 DDL 均阻断，不推断修复。原 ALTER 承担唯一新增列/索引动作。

5. `database-contracts/erp-kingdee-sync-target-code.sql` 在每次迁移后独立核验：`target_code varchar(100) NULL DEFAULT NULL`、普通可见 BTREE 索引完整按 `tenant_id,sync_type,target_code,deleted` 排列，无前缀/函数/额外列。合同不依赖历史账本，不能靠跳过已执行 SQL 掩盖结构漂移。

6. 验证：登记测试5项通过；隔离真实 MySQL8.0.39 测试4项通过（包含依赖异常、部分 DDL、历史行保留、目标编号及水位、9类列/索引漂移）。无网络、无发布端口；只销毁本测试带标签的容器。正式构建器采集933项迁移/1271件输入；两服缓存账本计划均只需准入与原 ALTER，运行端与构建端顺序一致；旧发布包历史字节检查通过。测试与正式只读预检均 PASS。未修改 Java，无需冒称 Maven/E2E 已执行。

7. 停机事故原证据：`C:/SpugHandoff/release/private/sync-test-prod-20261128/stop-failure-inspection.private.json`、`test-deploy-progress.json`、`publish-test-submission.json`。`JOB-203211c8ff` 停止前端退出0；后端 `OOMKilled=false, ExitCode=137`。日志北京时间2026-11-28 01:30:36收到关闭，Tomcat立即排空，01:30:38进入 Quartz shutdown，此后没有完成日志，01:32:06被结束。本地时间以原日志为准。它证明等待 Quartz 超过90秒，不证明具体哪个任务阻塞。

8. 当前任务与源码边界：`KingdeeProductionMaterialListSyncJob` 全量分页，`ErpKingdeeProductionMaterialListClientImpl` 每页至多3次读取，连接10秒、读取120秒，重试间隔5/15秒；HTTP读取超时是单次I/O边界，不是任务总时限。分页总数及数据库写入没有90秒总预算，Quartz关闭也不会发出 ERP 停止请求。`ErpKingdeeSyncCancellation` 只观察显式停止状态，重试 sleep 可被中断，阻塞HTTP不承诺立即中断；租户任务又可能运行于 parallelStream 子线程。`monitor_timeout` 不能视作执行终止器。

9. 全量同步 `MesKingdeeProductionMaterialListBatchWriter` 每页独立事务，数据及进度一起提交。停止/失败保留前页，失败页回滚；运行器最后才提交成功与水位。不能因计数不动、耗时长或旧执行日志 `end_time=NULL` 判定已经安全终止。历史重叠日志并非当时线程栈，原事故具体阻塞任务保持未确认。

10. 已核对旧发布 `2026-11-27-17-47-06` 与当前代码：本段使用的定时任务页面、状态服务、调度管理器和 ERP 配置组件在两版本间未变。当前两服菜单均有“基础设施→定时任务”（component `infra/job/index`）和“数据同步→ERP配置”（`/erp/kingdee-sync`）；隐藏的“自动同步配置”不是必需入口。依据来自源码及菜单只读查询，未声称完成真实页面 E2E。

11. 暂停/恢复入口：“基础设施→定时任务”输入“处理器的名字”，搜索目标，记录原状态及CRON，仅对原来开启的行点“暂停”（确认框用“关闭”字样）；暂停后按钮变“开启”。服务 `JobServiceImpl.updateJobStatus` 保存 `infra_job.status=2`，调用 `SchedulerManager.pauseJob → scheduler.pauseJob(JobKey)`；没有 interrupt/cancel，也不等待当前任务结束。发布验收后仅对本次暂停且原来开启的行点“开启”，恢复同一任务及原CRON。默认Quartz misfire策略可能在恢复后补触发，不能保证只等下一个CRON。

12. 需要覆盖所有启动来源。当前采样两服用料清单行5607均已暂停（2），但 ERP总调度5609 `erpKingdeeTableAutoSyncJob` 开启（1）。只暂停5607无法阻止总调度再次启动用料清单。需由发布侧根据原状态清单统一处理总调度及其他实际开启的Quartz任务；不得把原来暂停的任务开启。总调度可能已经进入某租户/选表循环，暂停它仍需等整个执行完成，不能只等用料清单这一行消失。

13. 当前租户自动计划也有入口：“数据同步→ERP配置→同步对象”，关闭“启用自动同步”再点“保存配置”，只修改当前租户计划，下一次 dispatcher 检查时跳过；不会打断已认领的计划，也不会暂停独立Quartz任务。恢复时还原原开关及时间/选表；保存启用计划会调用 `ensureDispatcherJob`，可能重新开启总调度。因此发布排空期间不要并行保存启用计划或点击手动同步。

14. 观察入口：“数据同步→ERP配置→运行中任务”，可见开始时间、已处理/新增/更新/失败行数，页面可见时每5秒刷新，也可点行“刷新”。该接口按当前租户过滤，状态10查询同时包含停止中40；需逐一有权限的租户核对。页面要求开启测试模式并具有明确 `erp:data-config:operate` 与 `erp:kingdee-sync:query` 权限；接口同样核验 ERP 配置权限。列表只取前20条，无全租户Quartz在跑视图，不能据单租户空列表宣告全局排空。不要点“删除”：它属于停止并删除运行记录的业务操作，不是等待排空。

15. 当前界面的安全排空缺口：没有原子“禁止全部新触发→等待所有工作线程/一触发任务结束→给出停写凭据”的功能。任务暂停并不禁用“更多→执行一次”或ERP手动全量/增量入口，已获取的触发、总调度、其他租户及非Quartz调度也需独立确认。ERP列表为空只能作为当前租户观察。发布侧应先协调暂停启动来源及人工入口，再用现有真实只读运行证据确认 `QRTZ_FIRED_TRIGGERS`、ERP 10/40、未完成事务和实际进程活动；未排空则阻断停服，不能加长90秒等待、改假状态或强杀。未满足该条件不能声称现界面支持一键安全排空。

16. 本次只读证据目录：`C:/SpugHandoff/release/private/target-code-preflight-20261129/`。`test-readonly.private.json` / `prod-readonly.private.json` 保存目标预检及基础表；`test-job-diagnostics.private.json` 保存当前/历史用料任务执行记录（当前镜像无jcmd/jstack，未取线程栈）；`test-stop-overlap.private.json` 保存事故时间重叠记录；`test-menu-jobs.private.json` / `prod-menu-jobs.private.json` 保存当前菜单及调度原状态。当前任务不是原事故阻塞任务的直接证明。原始时间包含应用北京时间及数据库UTC，禁止混用计算时长。以上采样可变化，执行前由发布侧刷新。
