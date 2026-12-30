package cn.iocoder.yudao.module.mes.service.pro.productionrelease;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrBatchExecutionDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.batchrecord.MesProEdhrRecordChangeEventDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrRecordChangeEventMapper;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesMarketReleaseAccess;
import cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrNonconformanceReviewService;
import static cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionServiceImpl.*;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleasePageQuery;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import cn.iocoder.yudao.module.signature.api.dto.*;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureV2Protocol;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureVerifiedFactService;
import cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import cn.iocoder.yudao.module.system.api.signature.dto.SignatureAuthenticationRequest;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.signature.SystemSignatureAuthenticationService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** 演练只有独立签名。正式申请、检验、审批任务、上市事务和对外通知均不写入。 */
@Service
@RequiredArgsConstructor
public class MesReleaseRehearsalService {
    private static final String SUBJECT = "MES_RELEASE_REHEARSAL";
    // 仅限本轮指定的六份申请；申请号跨租户不唯一，必须同时核对租户、订单和批号。
    private static final Map<Long, String> SCOPE = Map.of(
            84L, "881MO105765/20261218", 86L, "881MO083624/K202508070",
            87L, "881MO023031/K20211028（新证）", 88L, "881MO104677/K202611041",
            89L, "881MO105394/2611076", 90L, "881MO008486/20191211");

    public enum Stage {
        PQC(MesProductionReleaseRoleCodes.PQC_RELEASE_OWNER, "生产放行演练"),
        MARKET(MesProductionReleaseRoleCodes.MANAGEMENT_REPRESENTATIVE, "上市放行演练");
        final String role;
        final String label;
        Stage(String role, String label) { this.role = role; this.label = label; }
        String action() { return name() + "_RELEASE_REHEARSAL"; }
        public SignatureActionDefinition signatureAction() {
            return new SignatureActionDefinition("MES", action(), SUBJECT, action(),
                    label + "，仅供测试，不构成产品放行", "rehearsal-v1");
        }
    }

    public record Item(Long applicationId, String pqcReleaseWorkTaskId, String batchExecutionId,
                       String workOrderCode, String batchCode, Integer version,
                       List<MesOrderException> exceptions, String productionSignatureId, String marketSignatureId) {}

    private final ConfigApi config;
    private final TenantService tenants;
    private final MesProEdhrBatchExecutionMapper batches;
    private final MesProEdhrRecordChangeEventMapper changes;
    private final MesMarketReleaseAccess marketAccess;
    private final MesProEdhrNonconformanceReviewService reviews;
    private final MesProcessPoolActiveOrderReleaseApplicationMapper applications;
    private final MesPqcProductionReleaseService pqc;
    private final MesProductionReleaseRequiredCandidateResolver candidates;
    private final MesReleaseOrderExceptionReader exceptions;
    private final SystemSignatureAuthenticationService authentication;
    private final ApprovalAuthorityApi authority;
    private final GxpAuditService audit;
    private final AdminUserApi users;
    private final DccElectronicSignatureAuthorizationService authorization;
    private final ElectronicSignatureRecordMapper signatures;
    private final ElectronicSignatureService writer;
    private final ElectronicSignatureVerifiedFactService verifier;
    private final PlatformTransactionManager transactionManager;

    public boolean enabled(Long actor) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var login = SecurityFrameworkUtils.getLoginUser();
        if (actor == null || actor <= 0 || tenant <= 0 || TenantContextHolder.isIgnore() || login == null
                || !actor.equals(login.getId()) || !tenant.equals(login.getTenantId()) || login.getVisitTenantId() != null) {
            throw invalidParamException("请使用当前租户的本人账号办理放行");
        }
        var current = tenants.getTenant(tenant);
        if (current == null) throw invalidParamException("无法核对当前演练租户");
        if (!"测试A".equals(current.getName())) return false;
        String value = config.getConfigValueByKey(ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED);
        if (!"true".equals(value) && !"false".equals(value)) {
            throw invalidParamException("放行演练必检限制缺失或无效，请检查基础配置");
        }
        return "false".equals(value);
    }

    private void authorize(Long actor, Stage stage) {
        if (!enabled(actor)) throw invalidParamException("当前未开放放行演练，请刷新页面");
        if (!isCandidate(actor, stage)) throw invalidParamException("当前账号不是该阶段的放行候选人");
    }

    private boolean isCandidate(Long actor, Stage stage) {
        return candidates.resolveRequiredCandidates(TenantContextHolder.getRequiredTenantId(), stage.role)
                .candidateUserIds().contains(actor);
    }

    public List<Item> list(Long actor, Stage stage) {
        if (!enabled(actor) || !isCandidate(actor, stage)) return List.of();
        List<Item> result = new ArrayList<>();
        for (var app : scopedApplications()) {
            if (stage == Stage.PQC && !assigned(actor, app)) continue;
            if (stage == Stage.MARKET && !marketAccess.get(app.getBatchExecutionId(), actor).writable()) continue;
            if (!available(app, batches.selectByTenantIdAndId(app.getTenantId(), app.getBatchExecutionId()))) continue;
            var item = read(app);
            if (stage == Stage.PQC || item.productionSignatureId() != null) result.add(item);
        }
        return result;
    }

    private List<MesProcessPoolActiveOrderReleaseApplicationDO> scopedApplications() {
        return applications.selectList(new LambdaQueryWrapper<MesProcessPoolActiveOrderReleaseApplicationDO>()
                .eq(MesProcessPoolActiveOrderReleaseApplicationDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .in(MesProcessPoolActiveOrderReleaseApplicationDO::getId, SCOPE.keySet())
                .orderByDesc(MesProcessPoolActiveOrderReleaseApplicationDO::getId))
                .stream().filter(MesReleaseRehearsalService::eligible).toList();
    }

    public record Completion(String workOrderCode, String batchCode, LocalDateTime productionAt,
                             LocalDateTime marketAt, Long marketSignerId) {}

    private List<MesProcessPoolActiveOrderReleaseApplicationDO> completionCandidates() {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        var tenant = tenants.getTenant(tenantId);
        if (tenant == null) throw invalidParamException("无法核对当前租户");
        return "测试A".equals(tenant.getName()) ? scopedApplications() : List.of();
    }

    public Set<Long> completedActiveOrderIds() {
        return completedIds(MesProcessPoolActiveOrderReleaseApplicationDO::getActiveOrderId);
    }

    public Set<Long> completedPqcTaskIds() {
        return completedIds(MesProcessPoolActiveOrderReleaseApplicationDO::getPqcReleaseWorkTaskId);
    }

    public Set<Long> completedBatchExecutionIds() {
        return completedIds(MesProcessPoolActiveOrderReleaseApplicationDO::getBatchExecutionId);
    }

    public Set<Long> completedApplicationIds() {
        return completedIds(MesProcessPoolActiveOrderReleaseApplicationDO::getId);
    }

    // 各待办只认当前轮次的双签，不随入口开关变化；同一订单的新申请不能沿用旧签名。
    private Set<Long> completedIds(java.util.function.Function<MesProcessPoolActiveOrderReleaseApplicationDO, Long> key) {
        var scoped = completionCandidates();
        if (scoped.isEmpty()) return Set.of();
        var orderIds = scoped.stream().map(MesProcessPoolActiveOrderReleaseApplicationDO::getActiveOrderId)
                .filter(Objects::nonNull).distinct().toList();
        Map<Long, Long> latest = new HashMap<>();
        for (var row : applications.selectLatestByActiveOrderIds(orderIds)) {
            latest.merge(row.getActiveOrderId(), row.getId(), Long::max);
        }
        Set<Long> completed = new HashSet<>();
        for (var app : scoped) {
            if (app.getActiveOrderId() != null && app.getId().equals(latest.get(app.getActiveOrderId()))
                    && verifiedCompletion(app) != null) {
                completed.add(key.apply(app));
            }
        }
        return completed;
    }

    // 历史只认同轮两份已验证的签名；关闭入口后仍可追溯。不生成正式放行事务、许可或出货记录。
    public Map<Long, Completion> completedFlows() {
        Map<Long, Completion> result = new HashMap<>();
        for (var app : completionCandidates()) {
            var completion = verifiedCompletion(app);
            if (completion == null) continue;
            if (result.putIfAbsent(app.getBatchExecutionId(), completion) != null) {
                throw new IllegalStateException("同一批次存在多份签名流程");
            }
        }
        return result;
    }

    private Completion verifiedCompletion(MesProcessPoolActiveOrderReleaseApplicationDO app) {
        var market = verifiedRecord(app, Stage.MARKET);
        if (market == null) return null;
        var production = verifiedRecord(app, Stage.PQC);
        if (production == null || market.getActorId() == null || production.getSignedAt() == null || market.getSignedAt() == null
                || market.getSignedAt().isBefore(production.getSignedAt())
                || !production.getId().toString().equals(JsonUtils.parseTree(market.getCanonicalContentJson())
                        .path("application").path("productionSignatureId").asText())) {
            throw new IllegalStateException("两阶段签名记录不一致");
        }
        return new Completion(app.getWorkOrderCode(), app.getBatchCode(),
                production.getSignedAt(), market.getSignedAt(), market.getActorId());
    }

    public static boolean eligible(MesProcessPoolActiveOrderReleaseApplicationDO app) {
        return app != null && app.getId() != null && app.getVersion() != null && app.getVersion() > 0
                && TenantContextHolder.getRequiredTenantId().equals(app.getTenantId())
                && MesReleaseFlowStatus.PQC_RELEASE_PENDING.equals(app.getApplicationStatus())
                && app.getPqcReleaseWorkTaskId() != null && app.getBatchExecutionId() != null
                && app.getPqcDecision() == null && app.getReleaseTransactionId() == null
                && (app.getWorkOrderCode() + "/" + app.getBatchCode()).equals(SCOPE.get(app.getId()));
    }

    private boolean available(MesProcessPoolActiveOrderReleaseApplicationDO app, MesProEdhrBatchExecutionDO batch) {
        if (batch == null || !app.getTenantId().equals(batch.getTenantId())
                || !app.getBatchExecutionId().equals(batch.getId()) || !app.getWorkOrderCode().equals(batch.getWorkOrderCode())
                || !app.getBatchCode().equals(batch.getBatchCode()) || !Objects.equals(app.getWorkOrderId(), batch.getWorkOrderId())) {
            throw invalidParamException("申请与批次信息不一致，请核对放行记录");
        }
        return batch.getSupersededByBatchExecutionId() == null && batch.getStatus() != null
                && Set.of(BATCH_STATUS_CREATED, BATCH_STATUS_IN_PROGRESS, BATCH_STATUS_READY_TO_CLOSE,
                          BATCH_STATUS_CLOSED).contains(batch.getStatus())
                && !reviews.isBatchFrozen(batch.getId())
                && !changes.exists(new LambdaQueryWrapper<MesProEdhrRecordChangeEventDO>()
                    .eq(MesProEdhrRecordChangeEventDO::getBatchExecutionId, batch.getId())
                    .eq(MesProEdhrRecordChangeEventDO::getTargetScope, "BATCH")
                    .eq(MesProEdhrRecordChangeEventDO::getChangeType, "VOID")
                    .eq(MesProEdhrRecordChangeEventDO::getChangeStatus, "SUBMITTED"));
    }

    private boolean assigned(Long actor, MesProcessPoolActiveOrderReleaseApplicationDO app) {
        var page = pqc.getPqcReleasePage(actor, new MesPqcProductionReleasePageQuery().setPageNo(1).setPageSize(1)
                .setViewStatus("PENDING").setApplicationId(app.getId()).setPqcReleaseWorkTaskId(app.getPqcReleaseWorkTaskId()));
        return page.getList().stream().anyMatch(row -> app.getId().equals(row.getApplicationId())
                && app.getPqcReleaseWorkTaskId().equals(row.getPqcReleaseWorkTaskId())
                && app.getBatchExecutionId().equals(row.getBatchExecutionId())
                && app.getVersion().equals(row.getVersion()) && Boolean.TRUE.equals(row.getApprovalReady())
                && Boolean.FALSE.equals(row.getUnderReview()));
    }

    public boolean hasPqcSignature(MesProcessPoolActiveOrderReleaseApplicationDO app) {
        return eligible(app) && verifiedRecord(app, Stage.PQC) != null;
    }

    private Item read(MesProcessPoolActiveOrderReleaseApplicationDO app) {
        var issues = exceptions.read(app.getBatchExecutionId(), app.getActiveOrderId(), app.getWorkOrderId());
        String production = verifiedId(app, Stage.PQC);
        String market = verifiedId(app, Stage.MARKET);
        if (market != null && production == null) throw new IllegalStateException("上市演练缺少生产演练签名");
        return new Item(app.getId(), app.getPqcReleaseWorkTaskId().toString(), app.getBatchExecutionId().toString(),
                app.getWorkOrderCode(), app.getBatchCode(), app.getVersion(), issues, production, market);
    }

    private String verifiedId(MesProcessPoolActiveOrderReleaseApplicationDO app, Stage stage) {
        var record = verifiedRecord(app, stage);
        return record == null ? null : record.getId().toString();
    }

    private ElectronicSignatureRecordDO verifiedRecord(MesProcessPoolActiveOrderReleaseApplicationDO app, Stage stage) {
        var record = signatures.selectOne(new LambdaQueryWrapper<ElectronicSignatureRecordDO>()
                .eq(ElectronicSignatureRecordDO::getTenantId, app.getTenantId())
                .eq(ElectronicSignatureRecordDO::getIdempotencyKey, key(app, stage))
                .eq(ElectronicSignatureRecordDO::getSubjectType, SUBJECT)
                .eq(ElectronicSignatureRecordDO::getActionCode, stage.action())
                .eq(ElectronicSignatureRecordDO::getSubjectId, app.getId().toString())
                .eq(ElectronicSignatureRecordDO::getSubjectVersion, app.getVersion().toString()));
        if (record == null) return null;
        verifier.requireVerifiedFact(record.getId());
        var content = JsonUtils.parseTree(record.getCanonicalContentJson());
        var signed = content.path("application");
        if (!content.path("rehearsalOnly").asBoolean() || !stage.name().equals(content.path("stage").asText())
                || !app.getId().toString().equals(signed.path("applicationId").asText())
                || !app.getVersion().toString().equals(signed.path("version").asText())
                || !app.getPqcReleaseWorkTaskId().toString().equals(signed.path("pqcReleaseWorkTaskId").asText())
                || !app.getBatchExecutionId().toString().equals(signed.path("batchExecutionId").asText())
                || !app.getWorkOrderCode().equals(signed.path("workOrderCode").asText())
                || !app.getBatchCode().equals(signed.path("batchCode").asText())) {
            throw new IllegalStateException("签名内容与当前申请、任务或批次不一致");
        }
        return record;
    }

    private String key(MesProcessPoolActiveOrderReleaseApplicationDO app, Stage stage) {
        return stage.action() + ":" + app.getTenantId() + ":" + app.getId() + ":" + app.getVersion();
    }

    public Item sign(Long actor, Stage stage, Long applicationId, Integer version,
                     Long taskId, Long batchId, String password, String opinion) {
        authorize(actor, stage);
        if (!SCOPE.containsKey(applicationId)) throw invalidParamException("不在本轮演练范围内");
        Long tenant = TenantContextHolder.getRequiredTenantId();
        var auth = authentication.authenticate(new SignatureAuthenticationRequest(tenant, "SYSTEM_USER", actor, actor,
                UUID.randomUUID().toString(), password));
        if (auth.signer() == null) throw invalidParamException("演练签名认证失败：{}", auth.rejectionCode());
        return new TransactionTemplate(transactionManager).execute(status -> {
            audit.acquireLedgerLock();
            authority.lockTenantApprovalAuthority(tenant);
            var app = applications.selectByIdForUpdate(applicationId);
            authorize(actor, stage);
            if (!eligible(app) || !app.getVersion().equals(version) || (stage == Stage.PQC && !assigned(actor, app))) {
                throw invalidParamException("演练申请已变化或不可处理，请刷新");
            }
            if (!app.getPqcReleaseWorkTaskId().equals(taskId) || !app.getBatchExecutionId().equals(batchId)
                    || !available(app, batches.selectByTenantIdAndIdForUpdate(tenant, batchId))) {
                throw invalidParamException("放行任务或批次状态已变化，请刷新");
            }
            if (stage == Stage.MARKET) marketAccess.requireWritable(batchId);
            Item item = read(app);
            if (stage == Stage.MARKET && item.productionSignatureId() == null) throw invalidParamException("请先完成生产放行演练");
            if ((stage == Stage.PQC && item.productionSignatureId() != null) || item.marketSignatureId() != null) {
                throw invalidParamException("该阶段已签名，请刷新演练记录");
            }
            Long signatureId = record(auth.signer(), stage, app, item, opinion);
            Item receipt = read(app);
            if (!signatureId.toString().equals(stage == Stage.PQC ? receipt.productionSignatureId() : receipt.marketSignatureId())) {
                throw new IllegalStateException("演练签名回执与当前申请不匹配");
            }
            return receipt;
        });
    }

    private Long record(AuthenticatedSigner signer, Stage stage, MesProcessPoolActiveOrderReleaseApplicationDO app, Item item, String opinion) {
        authorization.validateElectronicSignatureEnabledLocked(signer.actorId());
        var user = users.getUser(signer.actorId());
        var action = stage.signatureAction();
        var cmd = new ElectronicSignatureCommand("MES", stage.action(), SUBJECT, app.getId().toString(),
                app.getVersion().toString(), null, action.meaningLabel(), key(app, stage), null, null);
        var content = Map.of("rehearsalOnly", true, "stage", stage.name(), "application", item,
                "batchExecutionId", app.getBatchExecutionId().toString(), "inspectionRequired", false,
                "settingKey", ConfigApi.RELEASE_REHEARSAL_INSPECTION_REQUIRED, "approvalOpinion", Objects.toString(opinion, ""));
        var snapshot = new SignatureSubjectSnapshot(SUBJECT, cmd.subjectId(), cmd.expectedSubjectVersion(),
                ElectronicSignatureV2Protocol.canonical(content), null, null, null, null, null, null, null);
        var request = new AuthenticatedSignatureRequest(cmd, snapshot, action,
                JsonUtils.parseTree(JsonUtils.toJsonString(Map.of("rehearsal", key(app, stage)))), user.getNickname(),
                JsonUtils.parseTree("{\"state\":\"NOT_REQUIRED\",\"snapshot\":null}"));
        return writer.executeAuthenticated(request, signer).signatureId();
    }
}
