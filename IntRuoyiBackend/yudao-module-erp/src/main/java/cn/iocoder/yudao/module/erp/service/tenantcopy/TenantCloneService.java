package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.framework.common.enums.UserTypeEnum;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock;
import cn.iocoder.yudao.module.system.controller.admin.tenant.vo.tenant.TenantSaveReqVO;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.service.tenant.TenantPackageService;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import cn.iocoder.yudao.module.system.service.user.AdminUserPasswordPolicy;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.*;

import static cn.iocoder.yudao.module.erp.service.tenantcopy.ErpTenantCopyService.inTenant;
import static cn.iocoder.yudao.module.erp.service.tenantcopy.TenantCloneScope.*;

@Service
@RequiredArgsConstructor
@PreAuthorize("@ss.hasRole('super_admin') and @ss.hasPermission('system:tenant:update') and @ss.hasPermission('system:tenant:create')")
public class TenantCloneService {
    private final JdbcTemplate jdbc;
    private final TenantService tenants;
    private final TenantPackageService packages;
    private final ErpTenantCopyService erp;
    private final ErpKingdeeConfigService config;
    private final ErpKingdeeSourceLock sourceLock;
    private final TenantCloneOrganization organization;
    private final StringRedisTemplate redis;

    public record Request(@NotNull @Positive Long sourceTenantId, @Positive Long targetTenantId,
                          @Valid TenantSaveReqVO newTenant, @NotEmpty List<@NotBlank String> scopes,
                          @Size(max=36) String previewId) {
        @Override public String toString() { return "Tenant clone from " + sourceTenantId + " to " + targetTenantId; }
    }
    public record SaveTemplate(@NotBlank @Size(max=60) String name, @NotEmpty List<@NotBlank String> scopes) {}
    public record Template(long id, String name, List<String> scopes) {}
    public record Target(long id, String name) {}
    public record Catalog(List<Option> options, List<Template> templates, List<Target> targets) {}
    public record Result(long sourceTenantId, String sourceName, Long targetTenantId, String targetName,
                         Set<TenantCloneScope> scopes, List<ErpTenantCopyService.TableCount> tables, long total,
                         List<String> notices, String previewId, boolean copied) {}

    // A switched visit context, a temporary role or an identically named role in a business tenant is not enough.
    private LoginUser operator(boolean executing) {
        var actor = SecurityFrameworkUtils.getLoginUser();
        if (actor == null || actor.getId() == null || actor.getTenantId() == null || TenantContextHolder.isIgnore()
                || !Objects.equals(actor.getUserType(), UserTypeEnum.ADMIN.getValue())
                || !actor.getTenantId().equals(TenantContextHolder.getTenantId())
                || actor.getVisitTenantId() != null && !actor.getTenantId().equals(actor.getVisitTenantId())) {
            throw new AccessDeniedException("只有平台超级管理员可以克隆租户");
        }
        // Take the platform lock before the first consistent read. A queued clone must see its predecessor's commit.
        if (executing && jdbc.queryForList("SELECT id FROM system_tenant WHERE id=? AND package_id=0 AND deleted=0 AND status=0 FOR UPDATE",
                actor.getTenantId()).isEmpty()) {
            throw new AccessDeniedException("只有平台超级管理员可以克隆租户");
        }
        if (jdbc.queryForList("""
                   SELECT u.id FROM system_users u JOIN system_tenant t ON t.id=u.tenant_id
                   JOIN system_user_role ur ON ur.user_id=u.id AND ur.tenant_id=u.tenant_id AND ur.deleted=0
                   JOIN system_role r ON r.id=ur.role_id AND r.tenant_id=u.tenant_id AND r.deleted=0 AND r.status=0
                   WHERE u.id=? AND u.tenant_id=? AND u.status=0 AND u.deleted=0 AND t.deleted=0 AND t.status=0
                     AND t.package_id=0 AND t.expire_time>CURRENT_TIMESTAMP AND r.code='super_admin' LIMIT 1""", actor.getId(), actor.getTenantId()).isEmpty()) {
            throw new AccessDeniedException("只有平台超级管理员可以克隆租户");
        }
        return actor;
    }

    public Catalog catalog() {
        var actor = operator(false);
        return new Catalog(options(), jdbc.query("""
                SELECT id,name,scope_codes FROM system_tenant_clone_template
                WHERE tenant_id=? AND creator=? ORDER BY id DESC""", (rs,i) -> new Template(rs.getLong(1),
                rs.getString(2), List.of(rs.getString(3).split(",",-1))), actor.getTenantId(), actor.getId()),
                jdbc.query("SELECT id,name FROM system_tenant WHERE package_id>0 AND deleted=0 AND status=0 AND expire_time>CURRENT_TIMESTAMP ORDER BY name",
                        (rs,i) -> new Target(rs.getLong(1),rs.getString(2))));
    }

    public void saveTemplate(SaveTemplate request) {
        var actor = operator(false);
        var selected = validate(request.scopes);
        tables(selected);
        String codes = String.join(",", selected.stream().map(Enum::name).toList());
        try {
            if (jdbc.update("INSERT INTO system_tenant_clone_template(tenant_id,creator,name,scope_codes) VALUES (?,?,?,?)",
                    actor.getTenantId(),actor.getId(),request.name.strip(),codes) != 1)
                throw new ErpOperationRejectedException("克隆模板保存失败");
        } catch (DuplicateKeyException ex) {
            throw new ErpOperationRejectedException("模板名已存在，请使用其他名称", ex);
        }
    }

    public void deleteTemplate(long id) {
        var actor = operator(false);
        if (jdbc.update("DELETE FROM system_tenant_clone_template WHERE tenant_id=? AND creator=? AND id=?",
                actor.getTenantId(),actor.getId(),id) != 1) throw new ErpOperationRejectedException("克隆模板不存在或不属于当前管理员");
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ, readOnly = true, timeout = 600)
    public Result preview(Request request) {
        return run(request, false);
    }

    @Transactional(isolation = Isolation.REPEATABLE_READ, rollbackFor = Exception.class, timeout = 7200)
    public Result execute(Request request) {
        return run(request, true);
    }

    private Result run(Request request, boolean execute) {
        var actor = operator(execute);
        long source = request.sourceTenantId;
        Long target = request.targetTenantId;
        var form = request.newTenant;
        if ((form == null) == (target == null) || Objects.equals(source, target))
            throw new ErpOperationRejectedException("请选择不同的来源和目标，且只能选择一种创建方式");
        var scopes = validate(request.scopes);
        var selected = tables(scopes);
        boolean withErp = !selected.isEmpty();
        boolean withOrg = scopes.contains(DEPARTMENTS) || scopes.contains(POSTS);
        if (execute && (request.previewId == null || !request.previewId.matches("[a-f0-9-]{36}")))
            throw new ErpOperationRejectedException("执行前必须先预检查");
        if (withErp) {
            var ordered = new TreeSet<>(Set.of(source));
            if (target != null) ordered.add(target);
            for (long id : ordered) sourceLock.releaseAfterTransaction(inTenant(id, sourceLock::acquire));
        }
        if (execute) {
            // Lock the business tenants in a fixed order, after the platform tenant.
            var ids = new TreeSet<>(List.of(source));
            if (target != null) ids.add(target);
            for (long id : ids) {
                if (jdbc.queryForList("SELECT id FROM system_tenant WHERE id=? AND deleted=0 AND status=0 FOR UPDATE", id).isEmpty())
                    throw new ErpOperationRejectedException("租户不存在或已停用，请重新检查");
            }
        }
        var from = businessTenant(source);
        TenantDO existing = null;
        String targetName;
        long packageId;
        int quota;
        if (form != null) {
            validateNew(form);
            targetName = form.getName();
            packageId = form.getPackageId();
            quota = form.getAccountCount();
        } else {
            existing = businessTenant(target);
            targetName = existing.getName();
            packageId = existing.getPackageId();
            quota = existing.getAccountCount();
        }
        var targetPackage = packages.validTenantPackage(packageId);
        var allowed = targetPackage.getMenuIds();
        if (scopes.contains(ROLES) && allowed == null) throw new ErpOperationRejectedException("目标套餐缺少菜单范围");
        var snapshot = organization.read(source,scopes,allowed);
        if (form != null) TenantCloneOrganization.validateAdmin(snapshot,quota,form.getUsername(),form.getContactMobile(),null);
        else if (withOrg) organization.checkTarget(target,existing.getContactUserId(),scopes,snapshot,quota,execute);

        List<String> notices = new ArrayList<>();
        if (scopes.contains(ROLES)) notices.add("不复制管理员角色（" + snapshot.excludedRoles() + " 个）及其用户授权（"
                + snapshot.excludedGrants() + " 条），保留目标独立管理员。");
        if (scopes.contains(USERS)) notices.add("所有复制的账号均停用，需单独重置密码并启用；不复制密码、PIN、头像、签名或临时授权。");
        else if (scopes.contains(DEPARTMENTS)) notices.add("未选择用户，不设置部门负责人。");
        var counts = snapshot.counts(scopes);
        var engine = new ErpTenantCopyEngine(jdbc,selected);
        Map<String,Long> erpCounts = Map.of();
        if (withErp) {
            if (target == null) {
                var properties = inTenant(source,config::getEffectiveProperties);
                properties.validateBaseConfig();
                config.validateNewTenantSource(properties.getBaseUrl(),properties.getAcctId());
            } else {
                validateErpTarget(source,target,execute);
            }
            engine.validateSchema();
            erpCounts = engine.counts(source);
            for (var table : selected) counts.add(new ErpTenantCopyService.TableCount(table.table(),table.label(),erpCounts.get(table.table())));
            notices.add("仅复制选中数据及其来源关联，不复制连接、同步任务和进度；金蝶订单不带本地执行、审批或放行记录。");
        }
        if (form != null) notices.add("按平台标准初始化新租户，关闭 ERP 外部写入。未选业务数据不从来源复制。");
        long total = counts.stream().mapToLong(ErpTenantCopyService.TableCount::count).sum();
        if (total == 0) throw new ErpOperationRejectedException("所选范围没有可复制的数据");
        String previewId = execute ? request.previewId : UUID.randomUUID().toString();
        String key = "tenant:clone:preview:" + actor.getTenantId() + ":" + actor.getId() + ":" + previewId;
        // Store only a digest. Credentials never go into a template, preview response or approval cache.
        String digest = cn.hutool.crypto.digest.DigestUtil.sha256Hex(JsonUtils.toJsonString(Arrays.asList(
                source,from.getName(),target,targetName,packageId,quota,scopes,counts,snapshot,
                form == null ? null : Arrays.asList(form.getUsername(),form.getContactName(),form.getContactMobile(),form.getExpireTime()))));
        if (!execute) {
            redis.opsForValue().set(key,digest, Duration.ofMinutes(15));
            return new Result(source,from.getName(),target,targetName,scopes,counts,total,notices,previewId,false);
        }
        if (!digest.equals(redis.opsForValue().getAndDelete(key)))
            throw new ErpOperationRejectedException("预检查已失效、已使用或数据发生变化，请重新预检查");
        if (form != null) {
            target = tenants.createTenant(form);
            if (target == null || target <= 0 || target == source) throw new ErpOperationRejectedException("新租户编号无效");
            TenantUtils.execute(target, () -> config.updateExternalWriteEnabled(false));
            if (withOrg) organization.checkTarget(target,tenants.getTenant(target).getContactUserId(),scopes,snapshot,quota,true);
            if (withErp) validateErpTarget(source,target,true);
        }
        String operator = actor.getId().toString();
        if (withErp && !engine.copy(source,target,operator).equals(erpCounts)) throw new ErpOperationRejectedException("ERP 克隆数量与预检查不一致");
        long destination = target;
        if (withOrg) TenantUtils.execute(destination, () -> organization.write(snapshot,source,destination,operator));
        return new Result(source,from.getName(),target,targetName,scopes,counts,total,notices,null,true);
    }

    private void validateErpTarget(long source, long target, boolean lock) {
        erp.validateTarget(source,target,lock);
        if (!jdbc.queryForList("SELECT id FROM erp_kingdee_table_auto_sync_plan WHERE tenant_id=? AND enabled=1 AND deleted=0 LIMIT 1"
                + (lock ? " FOR UPDATE" : ""),target).isEmpty())
            throw new ErpOperationRejectedException("请先关闭目标租户的 ERP 自动同步计划");
        if (inTenant(target,config::isExternalWriteEnabled))
            throw new ErpOperationRejectedException("请先确认目标租户已关闭 ERP 外部写入");
    }

    private TenantDO businessTenant(long id) {
        tenants.validTenant(id);
        TenantDO tenant = tenants.getTenant(id);
        if (tenant == null || tenant.getPackageId() == null || tenant.getPackageId() <= 0)
            throw new ErpOperationRejectedException("不能以平台系统租户作为来源或目标");
        return tenant;
    }

    private void validateNew(TenantSaveReqVO form) {
        if (form.getId() != null || form.getPackageId() <= 0 || form.getStatus()!=0 || form.getAccountCount() < 1
                || form.getName().isBlank() || !form.getName().equals(form.getName().strip()) || form.getContactName().isBlank()
                || !form.getExpireTime().isAfter(LocalDateTime.now()) || form.getWebsites() != null && !form.getWebsites().isEmpty())
            throw new ErpOperationRejectedException("请填写有效的新租户名称、联系人、套餐、账号额度及未来的到期时间，不支持复制域名");
        if (!AdminUserPasswordPolicy.isStrong(form.getPassword()))
            throw new ErpOperationRejectedException("独立管理员密码至少 8 位，须含大小写字母、数字及特殊字符");
        if (tenants.getTenantByName(form.getName()) != null) throw new ErpOperationRejectedException("租户名已存在");
    }
}
