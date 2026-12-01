# 测试服文控电子签名启动故障

基线：`3a3e32ecb29dbc7537f5731b95f24f60642aaa01`，封存包 `2026-12-01-02-09-49`。测试服的 5 项迁移及迁移后 7 项数据库检查已由维护任务确认完成。本次只改应用注入，不改迁移、数据或全局 Spring 配置。

**场景一：启动审批与文控服务。** 当表单保存过滤器初始化审批执行器时，文件发布执行器依赖文件定稿，定稿需要文件查询。查询依赖培训记录，培训依赖文件生命周期，生命周期需要签名核验；签名服务又为了展示详情读取权限而依赖查询。查询服务的事务和方法校验代理当时还没建好，容器拒绝交付原始对象。

**场景二：签名记录或签名证据请求。** 启动时不需要得出任何人的权限。处理请求时，签名服务通过字段上的局部 `@Lazy` 引用取得 Spring 容器最终的 `DccControlledFileQueryService` 代理，仍由原 `canReadDetail(当前用户, 受控文件)` 判断。缺文件仍返回不可读，不改变证据校验或签名事务。

**红灯：** `DccSignatureQueryStartupTest` 在修改应用代码前即失败。测试使用实际 Spring 上下文、方法校验后置处理器和闭环中的四个真实服务，关闭该上下文的循环引用，异常落在 `dccControlledFileQueryServiceImpl`。另在本机隔离 Docker 内网用上述原候选镜像启动完整后端，复现表单过滤器至定稿服务的异常链，以及查询服务被签名服务提前注入原始对象的错误；退出码 1、非 OOM。服务器原始私密日志 SHA-256 为 `6db27a21a197714208a307db67fee9e4dc96068c382d3f2063002592e67b9f49`，未纳入 Git。

**绿灯（定向回归）：** 同一 Spring 测试刷新成功，两端均为代理，签名服务延迟引用的实际目标与容器最终交付的查询代理是同一对象。签名管理 44 项测试（含详情可读/不可读）和审批发布执行器 7 项测试通过。可在 `IntRuoyiBackend` 用 Java 17 运行：

```powershell
mvn -pl yudao-module-dcc -am '-Dtest=DccSignatureQueryStartupTest,DccElectronicSignatureManagementServiceTest,DccControlledFilePublishFormEffectExecutorTest' '-Dsurefire.failIfNoSpecifiedTests=false' '-DskipTests=false' test
```

**额外检查的边界：** `DccControlledFileFinalizationServiceImplTest` 共 62 项，其中 16 项失败（含未配置 CJK 测试字体、用例数据未满足发布条件等）。用封存候选 JAR 中原版 DCC 模块优先加载，在同一主机、同一测试类和依赖版本下重跑，该组同样 62 项、相同 16 项失败。未改变这些用例或放宽业务条件。

**真实启动对照：** 在同一故障镜像、隔离 Docker 内网、相同 `local` 配置下运行完整 `YudaoServerApplication`，使用专用 MySQL 8.0.39、Redis，无主机端口映射。数据库使用本机表结构、Flowable 技术版本记录，测试库 GxP 选择 FORMAL；未复制租户业务记录。Quartz 自动调度关闭，事务、方法校验和审批过滤器按应用配置加载。保留封存可执行 JAR 的其余内容，仅替换重新构建的 DCC 模块，Tomcat 成功启动，Spring 报告 `Started YudaoServerApplication in 73.941 seconds`，容器内 `GET /actuator/health` 返回 HTTP 200、`UP`。这是本机启动验证，不是测试服复发或正式服发布结果。
