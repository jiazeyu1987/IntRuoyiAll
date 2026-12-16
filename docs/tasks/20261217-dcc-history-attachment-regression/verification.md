# DCC 历史附件回归记录

## 结论

DCC 历史附件相关 403 项回归全部通过。修复提交 `ea98bb3355f7ba6a9692e589feee53c21b7c6d31` 已推送到 `origin/int_main`，是目标提交 `8324990f73a387d134eeee0a24bfa97b16dea4c1` 的直接子提交。

本次修复还没有发布。发布前置检查发现本机运行控制台 `http://127.0.0.1:48181/actuator/health` 无法连接；当前仓库里也没有可启动该控制台的本项目入口或 `runtime-control.local.yaml`。按发布清单不能绕过控制台直接调用发布脚本，所以没有构建或写入服务器。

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

## 发布前状态核对

- 本机运行控制台 `127.0.0.1:48181`：连接失败；当前 checkout 未发现本项目提供的控制台启动入口或本地配置文件。没有启用外部维护仓脚本或直接发布路径。
- 测试服 `172.30.30.58`：后端 health=`UP`；前端 `/release-info.json` 的 `releaseTag` 为 `2026-12-13-22-44-50`。
- 正式服 `172.30.30.57`：后端 health=`UP`；前端 `/release-info.json` 的 `releaseTag` 为 `2026-12-13-22-44-50`。
- 两服当前可见版本相同，但这是旧版本，不能证明包含本次修复。尚未核验远端 manifest、`.env IMAGE_TAG`、实际容器镜像、operation lock、备份和完整回滚材料。
- 本次隔离 worktree 已登记为 `int_main` profile 的 slot `122`（前端端口 `8600`、后端端口 `48600`），服务未启动。
- 没有构建新 releaseTag，没有发布、重启或修改服务器。

## 发布阻塞与继续条件

发布被本机运行控制台缺失所阻塞。恢复本项目规定的控制台入口后，先确认控制台版本、健康状态及 repo/frontend worktree 路径；再以提交 `ea98bb3355f7ba6a9692e589feee53c21b7c6d31` 为冻结源码，构建新的 `releaseTag` 和 manifest，核验发布清单后，使用同一产物依次完成测试服、正式服发布和运行态验收。当前测试服和正式服仍运行旧的 `2026-12-13-22-44-50`。