package cn.iocoder.yudao.module.signature.service;

import cn.iocoder.yudao.module.system.service.signature.SignatureCredentialPolicy;
import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureService;
import cn.iocoder.yudao.module.signature.api.ElectronicSignatureSubjectAdapter;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureCommand;
import cn.iocoder.yudao.module.signature.api.dto.AuthorizedSignatureIdentity;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.signature.api.dto.ElectronicSignatureResult;
import cn.iocoder.yudao.module.signature.api.dto.SignatureActionDefinition;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectCommand;
import cn.iocoder.yudao.module.signature.api.dto.SignatureSubjectSnapshot;
import cn.iocoder.yudao.module.signature.dal.dataobject.ElectronicSignatureRecordDO;
import cn.iocoder.yudao.module.signature.dal.mysql.ElectronicSignatureRecordMapper;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.signature.api.dto.AuthenticatedSignatureRequest;
import cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi;
import cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner;
import com.fasterxml.jackson.databind.JsonNode;
import java.time.Clock;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import org.springframework.transaction.annotation.Propagation;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpAuditService;
import cn.iocoder.yudao.module.system.service.gxpaudit.GxpWriteOperation;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.iocoder.yudao.module.signature.enums.SignatureErrorCodeConstants.*;

@Service
public class ElectronicSignatureServiceImpl implements ElectronicSignatureService {

    private static final ZoneId BEIJING = ZoneId.of("Asia/Shanghai");
    private final Clock clock;

    public ElectronicSignatureServiceImpl(Clock clock) {
        this.clock = Objects.requireNonNull(clock);
    }

    @Resource private List<SignatureAuthenticationApi> authenticationProviders;

    private SignatureAuthenticationApi provider(String domain) {
        var candidates = authenticationProviders.stream().filter(p -> domain.equals(p.identityDomain())).toList();
        if (candidates.size() != 1) throw new IllegalStateException("SIGNATURE_IDENTITY_PROVIDER_NOT_UNIQUE");
        return candidates.get(0);
    }

    @Resource
    private AdminUserApi adminUserApi;
    @Resource
    private cn.iocoder.yudao.module.signature.api.SignatureImageProvider signatureImages;
    @Resource
    private ElectronicSignatureRecordMapper signatureRecordMapper;
    @Resource
    private GxpAuditService gxpAuditService;
    @Resource
    private List<ElectronicSignatureSubjectAdapter> subjectAdapters;

    @Override
    @Transactional(rollbackFor = Exception.class)
    @GxpWriteOperation(operationId = "signature.record.create")
    public ElectronicSignatureResult sign(ElectronicSignatureCommand command) {
        return signInternal(command, null, null);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    @GxpWriteOperation(operationId = "signature.record.create")
    public ElectronicSignatureResult signAuthorized(ElectronicSignatureCommand command,
                                                     AuthorizedSignatureIdentity identity,
                                                     Runnable authenticateProfile) {
        if (identity == null) throw exception(ESIGN_COMMAND_INVALID, "签名身份不能为空");
        return signInternal(command, identity, authenticateProfile);
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    @GxpWriteOperation(operationId = "signature.record.create")
    public ElectronicSignatureResult executeAuthenticated(AuthenticatedSignatureRequest request, AuthenticatedSigner signer) {
        Objects.requireNonNull(request);
        Objects.requireNonNull(signer);
        gxpAuditService.assertLedgerLockHeld();
        var command = SignatureBusinessTime.bind(request.command());
        var subject = request.subject();
        var action = request.action();
        if (!Objects.equals(TenantContextHolder.getRequiredTenantId(), signer.tenantId())
                || !Objects.equals(command.moduleCode(), action.moduleCode())
                || !Objects.equals(command.subjectId(), subject.subjectId())
                || !Objects.equals(command.expectedSubjectVersion(), subject.subjectVersion())
                || !Objects.equals(command.subjectType(), subject.subjectType())
                || !Objects.equals(command.actionCode(), action.actionCode())
                || !Objects.equals(command.subjectType(), action.subjectType())
                || StrUtil.hasBlank(command.moduleCode(), command.actionCode(), command.subjectType(), command.subjectId(),
                        command.expectedSubjectVersion(), command.idempotencyKey(), request.displayName())
                || request.stableSubjectKey() == null || request.signatureImage() == null) {
            throw new IllegalArgumentException("SIGNATURE_LOCKED_REQUEST_INVALID");
        }
        var registered = findAction(command, true);
        if (!registered.definition().equals(action)) {
            throw exception(ESIGN_ACTION_NOT_REGISTERED, command.moduleCode(), command.actionCode());
        }
        if (registered.adapter().isReasonRequired(command.actionCode(), command.subjectType())
                && StrUtil.isBlank(command.reason())) {
            throw exception(ESIGN_COMMAND_INVALID, "当前正式签名动作要求填写原因");
        }
        String requestHash = ElectronicSignatureV2Protocol.requestHash(command, request.stableSubjectKey(),
                signer.tenantId(), signer.operatorId(), signer.domain(), signer.actorId());
        var existing = selectExisting(command.idempotencyKey());
        if (existing != null) {
            if (!"V2".equals(existing.getCommandHashVersion()) || !requestHash.equals(existing.getCommandHash())) {
                throw new IllegalArgumentException("SIGNATURE_IDEMPOTENCY_CONFLICT");
            }
            // A committed approval also needs its business receipt. Its owner checks that receipt first.
            throw new IllegalStateException("SIGNATURE_PARTIAL_COMMIT_WITHOUT_CENTER_RECEIPT");
        }
        var authentication = provider(signer.domain());
        var sampled = clock.instant().truncatedTo(ChronoUnit.SECONDS);
        if (!signer.equals(authentication.lockAndRevalidate(signer, sampled))) {
            throw new IllegalArgumentException("SIGNATURE_CREDENTIAL_VERSION_CHANGED");
        }
        var identity = new AuthorizedSignatureIdentity(signer.domain(), signer.actorId(), request.displayName());
        String method = SignatureCredentialPolicy.authenticationMethod(signer.domain(),
                !signer.actorId().equals(signer.operatorId()), authentication.credentialType(signer.actorId()));
        return issue(command, subject, action, identity, signer.operatorId(), method, request.signatureImage(),
                LocalDateTime.ofInstant(sampled, BEIJING), false, requestHash);
    }

    private ElectronicSignatureResult issue(ElectronicSignatureCommand command, SignatureSubjectSnapshot subject,
            SignatureActionDefinition action, AuthorizedSignatureIdentity identity, Long operatorId, String method,
            JsonNode lockedImage, LocalDateTime signedAt, boolean micros, String requestHash) {
        JsonNode image = lockedImage;
        if (AuthorizedSignatureIdentity.SYSTEM_USER.equals(identity.domain())) {
            if (image == null) image = signatureImages.capture(identity.signerId());
            else if ("NOT_REQUIRED".equals(image.path("state").asText())) image = signatureImages.captureLocked(identity.signerId());
        } else {
            if (image != null && !"NOT_REQUIRED".equals(image.path("state").asText())) {
                throw new IllegalArgumentException("SIGNATURE_IMAGE_DOMAIN_MISMATCH");
            }
            image = JsonUtils.parseTree("{\"state\":\"NOT_REQUIRED\",\"snapshot\":null}");
        }
        var signer = new ElectronicSignatureTransactionExecutor.Signer(identity, operatorId, method,
                Objects.requireNonNull(image, "SIGNATURE_IMAGE_STATE_MISSING"));
        return new ElectronicSignatureTransactionExecutor(signatureRecordMapper, gxpAuditService)
                .executeAuthenticated(command, subject, action, signer, signedAt, micros, requestHash);
    }

    private ElectronicSignatureResult signInternal(ElectronicSignatureCommand command,
                                                     AuthorizedSignatureIdentity identity,
                                                     Runnable authenticateProfile) {
        gxpAuditService.acquireLedgerLock();
        validateCommand(command);
        command = SignatureBusinessTime.bind(command);
        RegisteredAction registered = findAction(command, false);
        boolean reasonRequired = registered.adapter().isReasonRequired(command.actionCode(), command.subjectType());
        if (reasonRequired && StrUtil.isBlank(command.reason())) {
            throw exception(ESIGN_COMMAND_INVALID, "当前正式签名动作要求填写原因");
        }
        if (!reasonRequired && StrUtil.isBlank(command.reason())) {
            // Empty represents absence of an optional opinion; it is never fabricated receipt wording.
            command = new ElectronicSignatureCommand(command.moduleCode(), command.actionCode(), command.subjectType(),
                    command.subjectId(), command.expectedSubjectVersion(), command.credential(), "",
                    command.idempotencyKey(), command.businessOccurredAt(), command.businessTimeZone());
        }
        Long actorId = SecurityFrameworkUtils.getLoginUserId();
        if (actorId == null) {
            throw exception(ESIGN_LOGIN_REQUIRED);
        }
        Long operatorId = actorId;
        if (identity != null) actorId = identity.signerId();
        String domain = identity == null ? AuthorizedSignatureIdentity.SYSTEM_USER : identity.domain();
        String authenticationMethod = SignatureCredentialPolicy.authenticationMethod(
                domain, identity != null, provider(domain).credentialType(actorId));
        String commandHash = ElectronicSignatureV2Protocol.requestHash(command,
                com.fasterxml.jackson.databind.node.TextNode.valueOf(command.subjectId()),
                TenantContextHolder.getRequiredTenantId(), operatorId, domain, actorId);
        ElectronicSignatureRecordDO existingRecord = selectExisting(command.idempotencyKey());
        if (existingRecord != null) {
            if (!Objects.equals(existingRecord.getCommandHash(), commandHash)
                    || !Objects.equals(existingRecord.getAuthenticationMethod(), authenticationMethod)) {
                throw exception(ESIGN_DUPLICATE_IDEMPOTENCY_KEY);
            }
            return ElectronicSignatureTransactionExecutor.result(existingRecord);
        }

        if (identity != null && AuthorizedSignatureIdentity.EMPLOYEE_PROFILE.equals(identity.domain())) {
            if (authenticateProfile == null) throw exception(ESIGN_COMMAND_INVALID, "员工档案凭据验证器不能为空");
            authenticateProfile.run();
        } else {
            if (authenticateProfile != null) throw exception(ESIGN_COMMAND_INVALID, "系统用户不接受档案凭据验证器");
            adminUserApi.reauthenticateForSignature(actorId, command.credential());
        }
        SignatureActionDefinition actionDefinition = registered.definition();
        SignatureSubjectSnapshot snapshot = loadSnapshot(command, actorId, registered);
        var resolution=registered.adapter().serverTimeResolution(new SignatureSubjectCommand(actorId,command.moduleCode(),command.actionCode(),
                command.subjectType(),command.subjectId(),command.expectedSubjectVersion(),command.reason()),snapshot);
        if(resolution==null)throw new IllegalStateException("正式电子签名服务端时间精度策略缺失");
        boolean micros = resolution == ElectronicSignatureSubjectAdapter.ServerTimeResolution.MICROS;
        LocalDateTime signedAt = LocalDateTime.ofInstant(clock.instant(), BEIJING)
                .truncatedTo(micros ? ChronoUnit.MICROS : ChronoUnit.SECONDS);
        var authorizedSnapshot=snapshot;
        snapshot=registered.adapter().bindServerSignedAt(new SignatureSubjectCommand(actorId,command.moduleCode(),command.actionCode(),
                command.subjectType(),command.subjectId(),command.expectedSubjectVersion(),command.reason()),authorizedSnapshot,signedAt);
        if(snapshot==null || !Objects.equals(snapshot.subjectType(),authorizedSnapshot.subjectType()) || !Objects.equals(snapshot.subjectId(),authorizedSnapshot.subjectId())
                || !Objects.equals(snapshot.subjectVersion(),authorizedSnapshot.subjectVersion()) || !Objects.equals(snapshot.processInstanceId(),authorizedSnapshot.processInstanceId())
                || !Objects.equals(snapshot.taskId(),authorizedSnapshot.taskId()) || !Objects.equals(snapshot.nodeCode(),authorizedSnapshot.nodeCode())
                || !Objects.equals(snapshot.nodeOrder(),authorizedSnapshot.nodeOrder()) || !Objects.equals(snapshot.beforeContentJson(),authorizedSnapshot.beforeContentJson())
                || !Objects.equals(snapshot.afterContentJson(),authorizedSnapshot.afterContentJson()) || !Objects.equals(snapshot.fieldDiffJson(),authorizedSnapshot.fieldDiffJson()))
            throw new IllegalStateException("服务端签名时间绑定不得替换已授权subject或流程内容身份");
        if(!Objects.equals(snapshot.canonicalContentJson(),authorizedSnapshot.canonicalContentJson())) {
            var original=cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(authorizedSnapshot.canonicalContentJson(),Map.class);
            var boundContent=cn.iocoder.yudao.framework.common.util.json.JsonUtils.parseObject(snapshot.canonicalContentJson(),Map.class);
            if(original==null || boundContent==null || original.containsKey("serverSignedAt") || original.containsKey("derivedSignatureEvidence"))
                throw new IllegalStateException("签名时间绑定缺少完整已授权内容");
            boundContent=new LinkedHashMap<>(boundContent);boundContent.remove("serverSignedAt");boundContent.remove("derivedSignatureEvidence");
            if(!Objects.equals(original,boundContent))throw new IllegalStateException("签名时间绑定不得替换正文或用户所选业务内容");
        }
        if (identity == null) {
            var user = adminUserApi.getUser(actorId);
            if (user == null || StrUtil.isBlank(user.getNickname())) {
                throw exception(ESIGN_COMMAND_INVALID, "签名人姓名缺失");
            }
            identity = new AuthorizedSignatureIdentity(AuthorizedSignatureIdentity.SYSTEM_USER, actorId, user.getNickname());
        }
        return issue(command, snapshot, actionDefinition, identity, operatorId, authenticationMethod, null,
                signedAt, micros, commandHash);
    }

    private void validateCommand(ElectronicSignatureCommand command) {
        if (command == null) {
            throw exception(ESIGN_COMMAND_INVALID, "命令不能为空");
        }
        if (StrUtil.hasBlank(command.moduleCode(), command.actionCode(), command.subjectType(), command.subjectId(),
                command.expectedSubjectVersion(), command.idempotencyKey(), command.credential())) {
            throw exception(ESIGN_COMMAND_INVALID, "模块、动作、对象、版本、凭据和幂等键均不能为空");
        }
        if (command.reason() != null && command.reason().length() > 1000) {
            throw exception(ESIGN_COMMAND_INVALID, "签名理由不能超过1000个字符");
        }
        if (command.businessOccurredAt() != null && StrUtil.isBlank(command.businessTimeZone())) {
            throw exception(ESIGN_COMMAND_INVALID, "业务发生时间存在时业务时区不能为空");
        }
    }

    private ElectronicSignatureRecordDO selectExisting(String idempotencyKey) {
        return signatureRecordMapper.selectOne(new LambdaQueryWrapper<ElectronicSignatureRecordDO>()
                .eq(ElectronicSignatureRecordDO::getTenantId, TenantContextHolder.getRequiredTenantId())
                .eq(ElectronicSignatureRecordDO::getIdempotencyKey, idempotencyKey));
    }

    private RegisteredAction findAction(ElectronicSignatureCommand command, boolean authenticated) {
        if (CollUtil.isEmpty(subjectAdapters)) {
            throw exception(ESIGN_ACTION_NOT_REGISTERED, command.moduleCode(), command.actionCode());
        }
        var adapters = subjectAdapters.stream().filter(Objects::nonNull)
                .filter(adapter -> Objects.equals(adapter.moduleCode(), command.moduleCode())).toList();
        if (adapters.size() != 1)
            throw exception(ESIGN_ACTION_NOT_REGISTERED, command.moduleCode(), command.actionCode());
        var adapter = adapters.get(0);
        var definitions = authenticated ? adapter.authenticatedActions() : adapter.supportedActions();
        if (CollUtil.isEmpty(definitions))
            throw exception(ESIGN_ACTION_NOT_REGISTERED, command.moduleCode(), command.actionCode());
        var actions = definitions.stream().filter(Objects::nonNull)
                .filter(action -> Objects.equals(action.moduleCode(), command.moduleCode())
                        && Objects.equals(action.actionCode(), command.actionCode())
                        && Objects.equals(action.subjectType(), command.subjectType())).toList();
        if (actions.size() != 1)
            throw exception(ESIGN_ACTION_NOT_REGISTERED, command.moduleCode(), command.actionCode());
        return new RegisteredAction(adapters.get(0), actions.get(0));
    }

    private record RegisteredAction(ElectronicSignatureSubjectAdapter adapter, SignatureActionDefinition definition) {}

    private SignatureSubjectSnapshot loadSnapshot(ElectronicSignatureCommand command, Long actorId,
                                                  RegisteredAction registered) {
        SignatureActionDefinition actionDefinition = registered.definition();
        ElectronicSignatureSubjectAdapter adapter = registered.adapter();
        SignatureSubjectSnapshot snapshot = adapter.loadAndAuthorize(new SignatureSubjectCommand(actorId,
                command.moduleCode(), command.actionCode(), command.subjectType(), command.subjectId(),
                command.expectedSubjectVersion(), command.reason()));
        if (snapshot == null) {
            throw exception(ESIGN_SUBJECT_NOT_SIGNABLE, "签名主题快照不能为空");
        }
        if (StrUtil.hasBlank(snapshot.subjectType(), snapshot.subjectId(), snapshot.subjectVersion(),
                snapshot.canonicalContentJson())) {
            throw exception(ESIGN_SUBJECT_NOT_SIGNABLE, "签名主题类型、编号、版本和规范化内容不能为空");
        }
        if (!Objects.equals(snapshot.subjectType(), actionDefinition.subjectType())
                || !Objects.equals(snapshot.subjectId(), command.subjectId())
                || !Objects.equals(snapshot.subjectVersion(), command.expectedSubjectVersion())) {
            throw exception(ESIGN_SUBJECT_NOT_SIGNABLE, "签名主题与请求版本不一致");
        }
        return snapshot;
    }
}
