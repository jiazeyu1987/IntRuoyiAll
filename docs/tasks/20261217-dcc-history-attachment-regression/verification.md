# DCC 历史附件回归记录

## 结论

本次 DCC 修复回归通过：403 项测试全部通过。修复及回归证据已准备提交。测试服和正式服尚未发布，也没有生成本次修复对应的发布包。

发布前置检查发现本机运行控制台 `http://127.0.0.1:48181/actuator/health` 连接失败；项目发布清单要求该控制台健康且指向本轮专用 release worktree。因此暂停构建与发布，没有改用直接脚本绕过控制台。测试服和正式服当前运行版本、manifest、备份及运行状态尚未核对。

## 修复内容

- `DccControlledFileQueryServiceImpl`：归档文件下载只有在归档读取权限成立后才进入归档下载权限判断；单独的历史 `VIEW` 权限不会被当成下载许可。
- 回归夹具补齐实际历史导入流程写入的受控文件类型、申请人撤回守卫依赖和已完成签入事实；工作流夹具加载项目内真实 BPMN 资源。
- 修正几处过期测试预期：按实际工作流阶段验证撤回权限，按实际签入校验验证错误码与文件名参数。没有放宽生产权限判断。

## 回归结果

命令（在 `IntRuoyiBackend` 目录执行）：

```powershell
mvn -f pom.xml -pl yudao-module-dcc -am '-Dtest=DccControlledFileDetailAuthorizationGuardTest,DccControlledFileQueryServiceTest,DccHistoricalAttachmentReadTest' '-Dsurefire.failIfNoSpecifiedTests=false' test
```

最终结果：`BUILD SUCCESS`，403 项，0 失败、0 错误、0 跳过：

| 测试类 | 测试数 | 失败 | 错误 |
| --- | ---: | ---: | ---: |
| `DccControlledFileDetailAuthorizationGuardTest` | 64 | 0 | 0 |
| `DccControlledFileQueryServiceTest` | 316 | 0 | 0 |
| `DccHistoricalAttachmentReadTest` | 23 | 0 | 0 |
| **合计** | **403** | **0** | **0** |

共享工作流夹具影响范围也已复核：`DccRevisionServiceTest` 70 项通过，`DccBuiltinWorkflowServiceTest` 4 项通过，均为 0 失败、0 错误。

## 对照记录

| 版本/阶段 | 权限守卫 64 项 | 查询服务 316 项 | 历史附件 23 项 | 合计 |
| --- | ---: | ---: | ---: | ---: |
| 父提交 `5b44c29e91` | 64 通过 | 6 失败、15 错误 | 5 失败、7 错误 | 11 失败、22 错误 |
| 目标提交 `8324990f73`，修复前 | 2 失败、1 错误 | 7 失败、15 错误 | 23 通过 | 9 失败、16 错误 |
| `8324990f73`，首轮修正后 | 64 通过 | 6 失败、15 错误 | 23 通过 | 6 失败、15 错误 |
| 本次完整修复后 | 64 通过 | 316 通过 | 23 通过 | 403 通过 |

失败项经逐项核对，主要是测试夹具缺少当前代码要求的流程事实或依赖、测试预期落后于当前校验规则；另修复了归档附件下载权限判断。没有用忽略失败或静默降级的方式取得通过结果。

## 发布状态与阻塞

- 修复代码和本记录一并纳入本次修复交付；提交与推送状态以 Git 记录为准。
- 本次隔离 worktree 已登记为 `int_main` profile 的 slot `122`（前端端口 `8600`、后端端口 `48600`），服务未启动。\n- 本机运行控制台健康检查未连接成功（`127.0.0.1:48181` 无监听）。发布清单要求先确认运行控制台版本、健康状态及 repo/frontend worktree 路径；当前无法构建或发布。
- 尚未只读核验测试服/正式服 releaseTag、manifest、容器状态、备份及运行锁；未执行服务器写入或重启。
- 继续发布前，需恢复本项目所需的本机运行控制台，并通过健康检查和 worktree 指向核验；之后为最终提交创建干净的发布 worktree，生成新的 releaseTag/manifest，再按同一产物完成环境发布与运行态验收。