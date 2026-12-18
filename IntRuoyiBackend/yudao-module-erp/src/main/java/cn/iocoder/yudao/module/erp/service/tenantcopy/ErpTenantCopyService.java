package cn.iocoder.yudao.module.erp.service.tenantcopy;

import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeSourceLock;
import cn.iocoder.yudao.module.system.dal.dataobject.tenant.TenantDO;
import cn.iocoder.yudao.module.system.service.tenant.TenantService;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RLock;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
public class ErpTenantCopyService {
    private final JdbcTemplate jdbc;
    private final TenantService tenantService;
    private final ErpKingdeeConfigService configService;
    private final ErpKingdeeSourceLock sourceLock;
    private final PlatformTransactionManager transactionManager;

    public record TableCount(String table, String label, long count) { }
    public record Result(long sourceTenantId, long targetTenantId, String sourceTenantName,
                         String targetTenantName, List<TableCount> tables, long total, boolean copied) { }

    @PreAuthorize("@ss.hasPermission('system:tenant:update') and @ss.hasRole('super_admin')")
    public Result preview(long source, long target) {
        requirePlatformOperator();
        return locked(source, target, false);
    }

    @PreAuthorize("@ss.hasPermission('system:tenant:update') and @ss.hasRole('super_admin')")
    public Result copy(long source, long target) {
        requirePlatformOperator();
        return locked(source, target, true);
    }

    private void requirePlatformOperator() {
        var login = SecurityFrameworkUtils.getLoginUser();
        TenantDO owner = login == null ? null : tenantService.getTenant(login.getTenantId());
        if (owner == null || !TenantDO.PACKAGE_ID_SYSTEM.equals(owner.getPackageId()))
            throw new org.springframework.security.access.AccessDeniedException("只有平台租户管理员可以执行跨租户ERP复制");
    }

    private Result locked(long source, long target, boolean copy) {
        if (source <= 0 || target <= 0 || source == target) throw new IllegalStateException("请选择两个不同的有效租户");
        tenantService.validTenant(source);
        tenantService.validTenant(target);
        List<RLock> locks = new ArrayList<>();
        try {
            // Use the same distributed locks as ERP sync/config changes. Ordered acquisition avoids deadlock.
            for (long tenant : new TreeSet<>(List.of(source, target)))
                locks.add(inTenant(tenant, () -> sourceLock.acquire()));
            TransactionTemplate transaction = new TransactionTemplate(transactionManager);
            transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            transaction.setIsolationLevel(TransactionDefinition.ISOLATION_REPEATABLE_READ);
            // The 7.35M-row test import outlasted 600s; keep one atomic transaction and
            // bound it separately from preview. Both HTTP layers allow extra time for rollback.
            transaction.setTimeout(copy ? 7200 : 600);
            transaction.setReadOnly(!copy);
            return Objects.requireNonNull(transaction.execute(status -> execute(source, target, copy)));
        } finally {
            for (int i = locks.size() - 1; i >= 0; i--) locks.get(i).unlock();
        }
    }

    private Result execute(long source, long target, boolean copy) {
        validateTarget(source, target, copy);
        var tables = ErpTenantCopyCatalog.tables();
        var engine = new ErpTenantCopyEngine(jdbc, tables);
        Map<String, Long> counts = engine.counts(source);
        if (counts.values().stream().mapToLong(Long::longValue).sum() == 0)
            throw new IllegalStateException("来源租户没有可复制的ERP数据");
        if (copy) {
            counts = engine.copy(source, target, String.valueOf(SecurityFrameworkUtils.getLoginUserId()));
            // No watermark, run, checkpoint, callback, credentials or job configuration is copied.
        }
        List<TableCount> results = new ArrayList<>();
        for (var table : tables) results.add(new TableCount(table.table(), table.label(), counts.get(table.table())));
        return new Result(source, target, tenantService.getTenant(source).getName(), tenantService.getTenant(target).getName(),
            results, counts.values().stream().mapToLong(Long::longValue).sum(), copy);
    }

    void validateTarget(long source, long target, boolean copy) {
        var from = inTenant(source, () -> configService.getEffectiveProperties());
        var to = inTenant(target, () -> configService.getEffectiveProperties());
        from.validateBaseConfig();
        to.validateBaseConfig();
        if (!Objects.equals(from.getBaseUrl(), to.getBaseUrl()) || !Objects.equals(from.getAcctId(), to.getAcctId()))
            throw new ErpOperationRejectedException("来源与目标必须配置相同的ERP地址和账套；请先在目标租户配置自己的连接");
        requireEmptyTarget(target, copy);
    }

    private void requireEmptyTarget(long target, boolean copy) {
        // Includes deleted history and ERP tables outside the copy scope: never merge or overwrite.
        List<String> erpTables = jdbc.queryForList("SELECT TABLE_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE()"
            + " AND COLUMN_NAME='tenant_id' AND LEFT(TABLE_NAME,4)='erp_'", String.class);
        Set<String> checked = new LinkedHashSet<>(erpTables);
        for (var table : ErpTenantCopyCatalog.tables()) checked.add(table.table());
        checked.addAll(List.of("mes_pro_schedule_order", "mes_pro_process_pool_active_order"));
        // These are target-owned settings, not imported business data.
        checked.remove("erp_kingdee_table_auto_sync_plan");
        checked.remove("erp_kingdee_table_auto_sync_plan_item");
        for (String table : checked) {
            if (!table.matches("[a-z_]+")) throw new IllegalStateException("无效的ERP表名");
            // InnoDB next-key locks also stop manual writes racing the empty-target check.
            // Some ERP history tables use composite keys and have no id column.
            if (!jdbc.queryForList("SELECT 1 FROM " + table + " WHERE tenant_id=? LIMIT 1" + (copy ? " FOR UPDATE" : ""), target).isEmpty())
                throw new ErpOperationRejectedException("目标租户已有数据或同步历史，不能复制: " + table);
        }
    }

    static <T> T inTenant(long tenant, Supplier<T> action) {
        Long previous = TenantContextHolder.getTenantId();
        boolean ignored = TenantContextHolder.isIgnore();
        try {
            TenantContextHolder.setTenantId(tenant);
            TenantContextHolder.setIgnore(false);
            return action.get();
        } finally {
            TenantContextHolder.setTenantId(previous);
            TenantContextHolder.setIgnore(ignored);
        }
    }
}
