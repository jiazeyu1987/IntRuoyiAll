package cn.iocoder.yudao.module.system.service.permission;

import cn.hutool.core.util.StrUtil;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.system.dal.dataobject.permission.PermissionCommandReceiptDO;
import cn.iocoder.yudao.module.system.dal.dataobject.logger.OperateLogDO;
import cn.iocoder.yudao.module.system.dal.mysql.logger.OperateLogMapper;
import cn.iocoder.yudao.module.system.dal.mysql.user.AdminUserMapper;
import cn.iocoder.yudao.module.system.dal.mysql.permission.RoleMapper;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.common.util.servlet.ServletUtils;
import cn.iocoder.yudao.module.system.dal.mysql.permission.PermissionCommandReceiptMapper;
import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.*;
import jakarta.annotation.Resource;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.nio.CharBuffer;
import java.nio.charset.*;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.*;

/** Closed permission commands. No issuance endpoint or historical repair path. */
@Component
@Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
public class PermissionCommandProtocol {
    private static final ObjectMapper JSON = new ObjectMapper()
            .enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION)
            .enable(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS);
    private static final String RESULT = canonical(Map.of("schemaVersion", "system.permission.result.v1", "kind", "VOID"));
    @Resource private PermissionCommandReceiptMapper receipts;
    @Resource private OperateLogMapper operateLogs;
    @Resource private AdminUserMapper users;
    @Resource private RoleMapper roles;

    public record Command(PermissionCommandReceiptDO receipt, String key, String reason, boolean replayed,
                          Long tenantId, boolean tenantAdministration) {
    }

    public Command begin(String operation, Long subject, String reason, String sourceKey, Map<String, Object> data) {
        return beginInternal(operation, subject, reason, sourceKey, data, TenantContextHolder.getRequiredTenantId(), false);
    }

    // Only PermissionService's authorized tenant-management entry calls this protocol path.
    Command beginTenantAdministration(String operation, Long subject, String reason, String sourceKey,
                                       Map<String, Object> data, Long targetTenant, String managementPermission) {
        var actor = SecurityFrameworkUtils.getLoginUser();
        require(actor != null && actor.getTenantId() != null, "authenticated-actor-required");
        require(Objects.equals(targetTenant, TenantContextHolder.getRequiredTenantId()), "target-tenant-context-required");
        Map<String, Object> managementData = new TreeMap<>(data);
        managementData.put("targetTenantId", targetTenant.toString());
        managementData.put("managementPermission", managementPermission);
        return TenantUtils.execute(actor.getTenantId(), () ->
                beginInternal(operation, subject, reason, sourceKey, managementData, targetTenant, true));
    }

    private Command beginInternal(String operation, Long subject, String reason, String sourceKey,
                                  Map<String, Object> data, Long targetTenant, boolean management) {
        byte[] originalKey = validateKey(sourceKey);
        require(!StrUtil.isBlank(reason), "reason-required");
        utf8(reason);
        require(subject != null && subject > 0, "subject-required");
        boolean user = "system.permission.user-role.assign".equals(operation);
        String subjectType = "system.permission.tenant-common-menu.assign".equals(operation) ? "SYSTEM_TENANT" : user ? "SYSTEM_USER" : "SYSTEM_ROLE";
        Map<String, Object> domainData = new TreeMap<>(data);
        if (management) {
            domainData.remove("targetTenantId");
            domainData.remove("managementPermission");
        }
        validateData(operation, subject, domainData);
        var actor = SecurityFrameworkUtils.getLoginUser();
        Long tenant = TenantContextHolder.getRequiredTenantId();
        require(actor != null && actor.getId() != null && actor.getId() > 0
                && Objects.equals(tenant, actor.getTenantId()), "authenticated-tenant-actor-required");
        String identity = canonical(List.of(subjectType, subject.toString(), sourceKey));
        String key = hash(canonical(Map.of("identity", List.of(subjectType, subject.toString(), sourceKey),
                "operationId", operation, "tenantId", tenant.toString())));
        Map<String, Object> input = new TreeMap<>(data);
        input.put("reason", reason);
        String inputHash = hash(canonical(Map.of("actorId", actor.getId().toString(), "input", input)));
        String source = canonical(Map.of("schemaVersion", "system.permission.command.v1",
                "sourceKey", sourceKey, "sourceKeySha256", hex(digest(originalKey)),
                "actorId", actor.getId().toString(), "input", input, "inputSha256", inputHash));

        // Serialize permission requests independently of the GxP ledger, including retries.
        require(receipts.lockTenant(tenant) != null, "permission-tenant-not-found");
        var saved = receipts.selectForUpdate(tenant, operation, digest(originalKey));
        PermissionCommandReceiptDO draft = new PermissionCommandReceiptDO();
        draft.setTenantId(tenant); draft.setOperationId(operation); draft.setSubjectId(subjectType + ":" + subject);
        draft.setSourceKey(originalKey); draft.setSourceKeySha256(digest(originalKey));
        draft.setSourcePayloadHash(unhex(inputHash)); draft.setIdentityJson(identity); draft.setSourceJson(source);
        draft.setResultJson(RESULT);
        if (saved != null) {
            validateReplay(saved, draft);
            return new Command(saved, key, reason, true, targetTenant, management);
        }
        draft.setId(IdWorker.getId());
        draft.setCreatedAtUtc(LocalDateTime.now(ZoneOffset.UTC).truncatedTo(ChronoUnit.MILLIS));
        return new Command(draft, key, reason, false, targetTenant, management);
    }

    public void finish(Command command, Map<String, Object> before, Map<String, Object> after) {
        long started = System.nanoTime();
        Map<String, Object> beforeState = new TreeMap<>(before), afterState = new TreeMap<>(after);
        if (command.tenantAdministration()) {
            beforeState.put("targetTenantId", command.tenantId().toString());
            afterState.put("targetTenantId", command.tenantId().toString());
        }
        TenantUtils.execute(command.receipt().getTenantId(), () -> finishInternal(command, beforeState, afterState));
        if ("system.permission.role-menu.assign".equals(command.receipt().getOperationId()))
            RoleMenuTiming.mark("audit-and-receipt", started, command.tenantId(),
                    Long.valueOf(command.receipt().getSubjectId().substring(command.receipt().getSubjectId().indexOf(':') + 1)), command.key());
    }

    private void finishInternal(Command command, Map<String, Object> before, Map<String, Object> after) {
        require(!command.replayed(), "replay-cannot-write");
        var receipt = command.receipt();
        var source = tree(receipt.getSourceJson());
        String operation = receipt.getOperationId();
        Long subjectId = Long.valueOf(receipt.getSubjectId().substring(receipt.getSubjectId().indexOf(':') + 1));
        String subType = switch (operation) {
            case "system.permission.user-role.assign" -> "用户角色分配";
            case "system.permission.role-department.assign" -> "角色部门分配";
            case "system.permission.role-menu.assign" -> "角色菜单分配";
            case "system.permission.tenant-common-menu.assign" -> "租户通用权限分配";
            case "system.permission.role-data-scope.assign" -> "角色数据范围分配";
            default -> throw new IllegalArgumentException("Unsupported permission operation");
        };
        Map<String, Object> detail = new TreeMap<>();
        detail.put("operationId", operation);
        detail.put("requestId", command.key());
        detail.put("targetTenantId", command.tenantId().toString());
        detail.put("subjectId", receipt.getSubjectId());
        detail.put("reason", command.reason());
        detail.put("before", before);
        detail.put("after", after);
        String subjectLabel = TenantUtils.execute(command.tenantId(), () -> {
            if ("system.permission.user-role.assign".equals(operation)) {
                var user = users.selectById(subjectId);
                require(user != null, "permission-user-not-found");
                return user.getUsername() + "（" + user.getNickname() + "，用户ID：" + subjectId + "）";
            }
            if ("system.permission.tenant-common-menu.assign".equals(operation)) return "本租户全体用户（租户ID：" + subjectId + "）";
            var role = roles.selectById(subjectId);
            require(role != null, "permission-role-not-found");
            return role.getName() + "（角色ID：" + subjectId + "）";
        });
        detail.put("subjectLabel", subjectLabel);
        String action = subType + "；对象：" + subjectLabel;
        if (!"system.permission.role-data-scope.assign".equals(operation)) {
            String field = switch (operation) {
                case "system.permission.user-role.assign" -> "roleIds";
                case "system.permission.role-department.assign" -> "deptIds";
                default -> "menuIds";
            };
            var previous = new TreeSet<>((List<String>) before.get(field));
            var current = new TreeSet<>((List<String>) after.get(field));
            var added = new TreeSet<>(current); added.removeAll(previous);
            var removed = new TreeSet<>(previous); removed.removeAll(current);
            detail.put("addedIds", added);
            detail.put("removedIds", removed);
            if (before.containsKey("excludedUserIds")) {
                var exclusions = new TreeSet<>((List<String>) after.get("excludedUserIds"));
                var restored = new TreeSet<>((List<String>) before.get("excludedUserIds"));
                exclusions.removeAll(restored);
                restored.removeAll((List<String>) after.get("excludedUserIds"));
                detail.put("excludedUserIds", exclusions);
                detail.put("restoredUserIds", restored);
                action += "；排除 " + exclusions.size() + " 人，恢复 " + restored.size() + " 人";
            }
            if (before.containsKey("registrationTypes") || after.containsKey("registrationTypes")) {
                action += "；注册证审批范围 " + before.getOrDefault("registrationTypes", List.of())
                        + " → " + after.getOrDefault("registrationTypes", List.of());
            }
            action += "；新增 " + added.size() + " 项，解除 " + removed.size() + " 项";
        }
        OperateLogDO log = new OperateLogDO();
        log.setUserId(Long.valueOf(source.path("actorId").asText()));
        log.setUserType(UserTypeEnum.ADMIN.getValue());
        log.setType("权限分配");
        log.setSubType(subType);
        log.setBizId(subjectId);
        log.setAction(action);
        log.setSuccess(true);
        log.setTraceId(command.key());
        log.setExtra(canonical(detail));
        var request = ServletUtils.getRequest();
        if (request != null) {
            log.setRequestMethod(request.getMethod());
            log.setRequestUrl(request.getRequestURI());
            log.setUserIp(ServletUtils.getClientIP(request));
            log.setUserAgent(ServletUtils.getUserAgent(request));
        }
        long insertStarted = System.nanoTime();
        require(operateLogs.insert(log) == 1 && log.getId() != null, "operate-log-insert-failed");
        if ("system.permission.role-menu.assign".equals(operation))
            insertStarted = RoleMenuTiming.mark("audit-insert", insertStarted, command.tenantId(), subjectId, command.key());
        receipt.setOperateLogId(log.getId());
        require(receipts.insert(receipt) == 1, "receipt-insert-failed");
        if ("system.permission.role-menu.assign".equals(operation))
            RoleMenuTiming.mark("receipt-insert", insertStarted, command.tenantId(), subjectId, command.key());
    }

    private static void validateReplay(PermissionCommandReceiptDO saved, PermissionCommandReceiptDO expected) {
        require(saved.getId() != null && saved.getId() > 0 && saved.getCreatedAtUtc() != null, "receipt-metadata");
        require(Objects.equals(saved.getTenantId(), expected.getTenantId())
                && Objects.equals(saved.getOperationId(), expected.getOperationId())
                && Objects.equals(saved.getSubjectId(), expected.getSubjectId())
                && Arrays.equals(saved.getSourceKey(), expected.getSourceKey())
                && Arrays.equals(saved.getSourceKeySha256(), expected.getSourceKeySha256())
                && Arrays.equals(saved.getSourcePayloadHash(), expected.getSourcePayloadHash())
                && tree(saved.getIdentityJson()).equals(tree(expected.getIdentityJson()))
                && tree(saved.getSourceJson()).equals(tree(expected.getSourceJson()))
                && tree(saved.getResultJson()).equals(tree(RESULT)), "receipt-binding-conflict");
    }

    /** Closed domain data. Collection IDs are numeric-sorted decimal strings, not JSON numbers. */
    static void validateData(String operation, Long id, Map<String, Object> data) {
        Set<String> fields = switch (operation) {
            case "system.permission.role-department.assign" -> Set.of("roleId", "deptIds", "expectedDeptIds",
                    "excludedUserIds", "expectedExcludedUserIds");
            case "system.permission.role-menu.assign" -> Set.of("roleId", "menuIds");
            case "system.permission.tenant-common-menu.assign" -> Set.of("tenantId", "menuIds");
            case "system.permission.user-role.assign" -> {
                if (!data.containsKey("registrationTypes")) yield Set.of("userId", "roleIds");
                require(data.get("registrationTypes") instanceof List<?> types && !types.isEmpty()
                        && PermissionServiceImpl.REGISTRATION_TYPES.containsAll(types), "registration-types");
                yield Set.of("userId", "roleIds", "registrationTypes");
            }
            case "system.permission.role-data-scope.assign" -> Set.of("roleId", "dataScope", "dataScopeDeptIds");
            default -> throw new IllegalArgumentException("Unsupported permission operation");
        };
        require(data.keySet().equals(fields), "domain-fields");
        require(id.toString().equals(data.get(fields.contains("tenantId") ? "tenantId" : fields.contains("userId") ? "userId" : "roleId")), "domain-subject");
    }

    static List<String> ids(Collection<Long> values) {
        if (values == null) return List.of(); // Existing assign semantics: null requests clear the set.
        TreeSet<Long> sorted = new TreeSet<>();
        for (Long value : values) {
            require(value != null && value > 0, "invalid-domain-id");
            sorted.add(value);
        }
        return sorted.stream().map(Object::toString).toList();
    }

    public static byte[] validateKey(String key) {
        require(!StrUtil.isBlank(key), "source-key-required");
        byte[] bytes = utf8(key);
        require(bytes.length >= 1 && bytes.length <= 1024, "source-key-utf8-length");
        return bytes;
    }

    private static byte[] utf8(String text) {
        try {
            var buffer = StandardCharsets.UTF_8.newEncoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).encode(CharBuffer.wrap(text));
            byte[] result = new byte[buffer.remaining()]; buffer.get(result); return result;
        } catch (CharacterCodingException e) {
            throw new IllegalArgumentException("Invalid UTF-8 permission input", e);
        }
    }
    private static byte[] digest(byte[] bytes) {
        try { return MessageDigest.getInstance("SHA-256").digest(bytes); }
        catch (NoSuchAlgorithmException e) { throw new IllegalStateException("SHA-256 unavailable", e); }
    }
    private static String hex(byte[] bytes) { return HexFormat.of().formatHex(bytes); }
    private static String hash(String text) { return hex(digest(utf8(text))); }
    private static byte[] unhex(String hash) {
        require(hash != null && hash.matches("[0-9a-f]{64}"), "invalid-sha256");
        return HexFormat.of().parseHex(hash);
    }
    private static JsonNode tree(String text) {
        require(text != null, "missing-json");
        try { JsonNode node = JSON.readTree(text); require(node != null, "missing-json"); return node; }
        catch (JsonProcessingException e) { throw new IllegalArgumentException("Invalid permission receipt JSON", e); }
    }
    private static String canonical(Object value) {
        try {
            // Conversion through maps also sorts fields read from MySQL's reordered JSON representation.
            return JSON.writeValueAsString(value instanceof JsonNode node ? JSON.convertValue(node, Object.class) : value);
        } catch (JsonProcessingException e) { throw new IllegalArgumentException("Invalid permission canonical data", e); }
    }
    private static void require(boolean valid, String reason) {
        if (!valid) throw new IllegalStateException("Permission command rejected: " + reason);
    }
}
