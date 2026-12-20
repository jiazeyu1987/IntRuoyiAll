package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.system.controller.admin.tenant.vo.tenant.TenantSaveReqVO;
import cn.iocoder.yudao.module.system.service.tenant.TenantPackageService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/** Only for a new, same-package business tenant. Existing tenants cannot receive mirrored accounts. */
@Service
@RequiredArgsConstructor
@PreAuthorize("@ss.hasRole('super_admin') and @ss.hasPermission('system:tenant:create') and @ss.hasPermission('system:tenant:update')")
@Transactional(propagation = Propagation.MANDATORY)
public class BusinessTenantProvisioner {
    private final TenantCloneService clones;
    private final TenantCloneOrganization organization;
    private final TenantService tenants;
    private final TenantPackageService packages;
    private final ErpKingdeeConfigService kingdee;
    private final JdbcTemplate jdbc;

    private static final Set<TenantCloneScope> ORGANIZATION = EnumSet.of(TenantCloneScope.DEPARTMENTS,
            TenantCloneScope.POSTS, TenantCloneScope.ROLES, TenantCloneScope.USERS);

    public record Plan(long source, String sourceName, long packageId, String name, long operator, long platform, int users, String fingerprint) {}
    public record Destination(long tenant, Map<String, Map<Long, Long>> identities) {}

    public Plan inspect(long source, String name, boolean execute) {
        var actor = clones.operator(execute);
        if (name == null || name.isBlank() || !name.equals(name.strip()) || name.length() > 30
                || name.chars().anyMatch(Character::isISOControl))
            throw new ErpOperationRejectedException("请填写 1 至 30 个字符的新租户名称，不允许首尾空白或控制字符");
        if (execute && jdbc.queryForList("SELECT id FROM system_tenant WHERE id=? AND deleted=0 FOR UPDATE", source).isEmpty())
            throw new ErpOperationRejectedException("来源租户不存在");
        tenants.validTenant(source);
        var from = tenants.getTenant(source);
        if (from.getPackageId() == null || from.getPackageId() <= 0 || source == actor.getTenantId())
            throw new ErpOperationRejectedException("只能复制已启用且未过期的业务租户");
        if (tenants.getTenantByName(name) != null)
            throw new ErpOperationRejectedException("新租户名称已存在，请更换名称");
        var menus = packages.validTenantPackage(from.getPackageId()).getMenuIds();
        var data = organization.read(source, ORGANIZATION, menus);
        if (data.users().size() > from.getAccountCount() || data.excludedGrants() != 1 || !Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS(SELECT 1 FROM system_user_role ur JOIN system_role r ON r.id=ur.role_id AND r.tenant_id=ur.tenant_id
                  WHERE ur.tenant_id=? AND ur.user_id=? AND ur.deleted=0 AND r.deleted=0 AND r.status=0 AND r.code='tenant_admin')""",
                Boolean.class, source, from.getContactUserId())))
            throw new ErpOperationRejectedException("账号额度不足或来源不是唯一联系人管理员，不能镜像授权");
        String fingerprint = DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(source,from.getName(),name,from.getContactUserId(),from.getContactName(),from.getContactMobile(),
                from.getPackageId(),from.getAccountCount(),from.getExpireTime(),new TreeSet<>(menus),data)));
        return new Plan(source,from.getName(),from.getPackageId(),name,actor.getId(),actor.getTenantId(),data.users().size(),fingerprint);
    }

    public Destination create(Plan plan) {
        if (!plan.equals(inspect(plan.source,plan.name,true))) throw new ErpOperationRejectedException("组织已发生变化，请重新预览");
        var from = tenants.getTenant(plan.source);
        var data = organization.read(plan.source, ORGANIZATION, packages.validTenantPackage(from.getPackageId()).getMenuIds());
        var contact = data.users().stream().filter(u -> from.getContactUserId().equals(u.id())).findFirst().orElseThrow();
        var form = new TenantSaveReqVO();
        form.setName(plan.name); form.setStatus(0); form.setPackageId(from.getPackageId());
        form.setExpireTime(from.getExpireTime()); form.setAccountCount(from.getAccountCount());
        form.setContactName(from.getContactName()); form.setContactMobile(from.getContactMobile());
        form.setUsername(contact.username());
        // Never take a replacement password from the requester or return one. Replaced before commit.
        form.setPassword("Az9!" + UUID.randomUUID().toString().substring(0, 20));
        long target = tenants.createTenant(form);
        if (target <= 0 || target == plan.source) throw new IllegalStateException("新租户编号无效");
        return ErpTenantCopyService.inTenant(target, () -> {
            kingdee.updateExternalWriteEnabled(false);
            if (kingdee.isExternalWriteEnabled()) throw new IllegalStateException("副本 ERP 外部写入未关闭");
            long admin = tenants.getTenant(target).getContactUserId();
            var ids = organization.write(data,plan.source,target,Long.toString(plan.operator),contact.id(),admin);
            mirrorAccounts(plan.source,target,ids.get("system_users").size());
            return new Destination(target,ids);
        });
    }

    // Verification values stay in MySQL: no raw credentials in Java, logs, preview, browser or Redis.
    private void mirrorAccounts(long source, long target, int expected) {
        jdbc.update("""
                UPDATE system_users d JOIN system_users s ON s.canonical_username=d.canonical_username AND s.tenant_id=? AND s.deleted=0
                SET d.password=s.password,d.password_update_time=s.password_update_time,d.password_credential_status=s.password_credential_status,
                    d.status=s.status,d.login_locked=s.login_locked,d.login_locked_time=s.login_locked_time,
                    d.login_failure_count=s.login_failure_count,d.login_failure_window_start_time=s.login_failure_window_start_time,
                    d.signature_pin_hash=s.signature_pin_hash,d.signature_credential_type=s.signature_credential_type
                WHERE d.tenant_id=? AND d.deleted=0""", source,target);
        Integer matched = jdbc.queryForObject("""
                SELECT COUNT(*) FROM system_users d JOIN system_users s ON s.canonical_username=d.canonical_username AND s.tenant_id=? AND s.deleted=0
                WHERE d.tenant_id=? AND d.deleted=0 AND d.status=s.status AND BINARY d.password=BINARY s.password
                  AND d.password_update_time <=> s.password_update_time AND d.password_credential_status=s.password_credential_status
                  AND BINARY d.signature_pin_hash <=> BINARY s.signature_pin_hash AND d.signature_credential_type=s.signature_credential_type
                  AND d.signature_credential_generation<>s.signature_credential_generation""", Integer.class,source,target);
        if (!Objects.equals(matched,expected)) throw new ErpOperationRejectedException("账号身份和验证配置核对失败");
        jdbc.update("""
                UPDATE system_tenant d JOIN system_tenant s ON s.id=? SET
                  d.frontline_process_sequence_enabled=s.frontline_process_sequence_enabled,
                  d.production_leader_entry_signature_required=s.production_leader_entry_signature_required,
                  d.packaging_leader_entry_signature_required=s.packaging_leader_entry_signature_required WHERE d.id=?""",source,target);
    }
}
