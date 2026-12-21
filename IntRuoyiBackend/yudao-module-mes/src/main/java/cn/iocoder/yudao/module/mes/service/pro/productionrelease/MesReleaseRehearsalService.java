package cn.iocoder.yudao.module.mes.service.pro.productionrelease;

import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.service.file.DccElectronicSignatureAuthorizationService;
import cn.iocoder.yudao.module.infra.api.config.ConfigApi;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowStatus;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesFixedTestOrderModeGuard;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesOrderException;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleasePageQuery;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.pqc.MesPqcProductionReleaseService;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRequiredCandidateResolver;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.role.MesProductionReleaseRoleCodes;
import cn.iocoder.yudao.module.signature.api.dto.*;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.signature.service.ElectronicSignatureTransactionExecutor;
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
    }

    public record Item(Long applicationId, String workOrderCode, String batchCode, Integer version,
                       List<MesOrderException> exceptions, String productionSignatureId, String marketSignatureId) {}

    private final ConfigApi config;
    private final TenantService tenants;
    private final MesFixedTestOrderModeGuard testMode;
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
    private final ElectronicSignatureTransactionExecutor writer;
    private final ElectronicSignatureVerifiedFactService verifier;
    private final PlatformTransactionManager transactionManager;

    public boolean enabled(Long actor) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        if (!testMode.isEnabledFor(actor)) return false;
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
        var role = candidates.resolveRequiredCandidates(TenantContextHolder.getRequiredTenantId(), stage.role);
        if (!role.candidateUserIds().contains(actor)) throw invalidParamException("当前账号不是该阶段的放行候选人");
    }

    public List<Item> list(Long actor, Stage stage) {
        authorize(actor, stage);
        List<Item> result = new ArrayList<>();
        for (var app : applications.selectList(new LambdaQueryWrapper<MesProcessPoolActiveOrderReleaseApplicationDO>()
                .eq(MesProcessPoolActiveOrderReleaseApplicationDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .in(MesProcessPoolActiveOrderReleaseApplicationDO::getId, SCOPE.keySet())
                .orderByDesc(MesProcessPoolActiveOrderReleaseApplicationDO::getId))) {
            if (!eligible(app) || (stage == Stage.PQC && !assigned(actor, app))) continue;
            var item = read(app);
            if (stage == Stage.PQC || item.productionSignatureId() != null) result.add(item);
        }
        return result;
    }

    static boolean eligible(MesProcessPoolActiveOrderReleaseApplicationDO app) {
        return app != null && app.getId() != null && app.getVersion() != null && app.getVersion() > 0
                && TenantContextHolder.getRequiredTenantId().equals(app.getTenantId())
                && MesReleaseFlowStatus.PQC_RELEASE_PENDING.equals(app.getApplicationStatus())
                && app.getPqcReleaseWorkTaskId() != null && app.getBatchExecutionId() != null
                && (app.getWorkOrderCode() + "/" + app.getBatchCode()).equals(SCOPE.get(app.getId()));
    }

    private boolean assigned(Long actor, MesProcessPoolActiveOrderReleaseApplicationDO app) {
        var page = pqc.getPqcReleasePage(actor, new MesPqcProductionReleasePageQuery().setPageNo(1).setPageSize(1)
                .setViewStatus("PENDING").setApplicationId(app.getId()).setPqcReleaseWorkTaskId(app.getPqcReleaseWorkTaskId()));
        return page.getList().stream().anyMatch(row -> app.getId().equals(row.getApplicationId())
                && app.getVersion().equals(row.getVersion()) && Boolean.TRUE.equals(row.getApprovalReady())
                && Boolean.FALSE.equals(row.getUnderReview()));
    }

    private Item read(MesProcessPoolActiveOrderReleaseApplicationDO app) {
        var issues = exceptions.read(app.getBatchExecutionId(), app.getActiveOrderId(), app.getWorkOrderId());
        String production = verifiedId(app, Stage.PQC);
        String market = verifiedId(app, Stage.MARKET);
        if (market != null && production == null) throw new IllegalStateException("上市演练缺少生产演练签名");
        return new Item(app.getId(), app.getWorkOrderCode(), app.getBatchCode(), app.getVersion(), issues, production, market);
    }

    private String verifiedId(MesProcessPoolActiveOrderReleaseApplicationDO app, Stage stage) {
        var record = signatures.selectOne(new LambdaQueryWrapper<ElectronicSignatureRecordDO>()
                .eq(ElectronicSignatureRecordDO::getTenantId, app.getTenantId())
                .eq(ElectronicSignatureRecordDO::getIdempotencyKey, key(app, stage))
                .eq(ElectronicSignatureRecordDO::getSubjectType, SUBJECT)
                .eq(ElectronicSignatureRecordDO::getActionCode, stage.action())
                .eq(ElectronicSignatureRecordDO::getSubjectId, app.getId().toString())
                .eq(ElectronicSignatureRecordDO::getSubjectVersion, app.getVersion().toString()));
        if (record == null) return null;
        verifier.requireVerifiedFact(record.getId());
        return record.getId().toString();
    }

    private String key(MesProcessPoolActiveOrderReleaseApplicationDO app, Stage stage) {
        return stage.action() + ":" + app.getTenantId() + ":" + app.getId() + ":" + app.getVersion();
    }

    public Item sign(Long actor, Stage stage, Long applicationId, Integer version, String password) {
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
            Item item = read(app);
            if (stage == Stage.MARKET && item.productionSignatureId() == null) throw invalidParamException("请先完成生产放行演练");
            if ((stage == Stage.PQC && item.productionSignatureId() != null) || item.marketSignatureId() != null) {
                throw invalidParamException("该阶段已签名，请刷新演练记录");
            }
            Long signatureId = record(auth.signer(), stage, app, item);
            Item receipt = read(app);
            if (!signatureId.toString().equals(stage == Stage.PQC ? receipt.productionSignatureId() : receipt.marketSignatureId())) {
                throw new IllegalStateException("演练签名回执与当前申请不匹配");
            }
            return receipt;
        });
    }

    private Long record(AuthenticatedSigner signer, Stage stage, MesProcessPoolActiveOrderReleaseApplicationDO app, Item item) {
        authorization.validateElectronicSignatureEnabledLocked(signer.actorId());
        var user = users.getUser(signer.actorId());
        String reason = stage.label + "，仅供测试，不构成产品放行";
        var action = new SignatureActionDefinition("MES", stage.action(), SUBJECT, stage.action(), reason, "rehearsal-v1");
        var cmd = new ElectronicSignatureCommand("MES", stage.action(), SUBJECT, app.getId().toString(),
                app.getVersion().toString(), null, reason, key(app, stage), null, null);
        var content = Map.of("rehearsalOnly", true, "stage", stage.name(), "application", item,
                "batchExecutionId", app.getBatchExecutionId().toString(), "inspectionRequired", false);
        var snapshot = new SignatureSubjectSnapshot(SUBJECT, cmd.subjectId(), cmd.expectedSubjectVersion(),
                ElectronicSignatureV2Protocol.canonical(content), null, null, null, null, null, null, null);
        var request = new AuthenticatedSignatureRequest(cmd, snapshot, action,
                JsonUtils.parseTree(JsonUtils.toJsonString(Map.of("rehearsal", key(app, stage)))), user.getNickname(),
                JsonUtils.parseTree("{\"state\":\"NOT_REQUIRED\",\"snapshot\":null}"));
        return writer.executeAuthenticated(request, signer).signatureId();
    }
}
