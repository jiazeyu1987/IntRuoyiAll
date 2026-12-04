package cn.iocoder.yudao.module.dcc.service.projectcode;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.tenant.TenantCreatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** Creates independent libraries synchronously inside the tenant creation transaction. */
@Component
@RequiredArgsConstructor
public class DccTenantLibraryInitializer {
    private final JdbcTemplate jdbc;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void initialize(TenantCreatedEvent event) {
        Long tenantId = TenantContextHolder.getRequiredTenantId();
        if (!tenantId.equals(event.tenantId())) {
            throw new IllegalStateException("DCC_LIBRARY_TENANT_CONTEXT_MISMATCH");
        }
        // All initializers serialize on the tenant row, including repeated event delivery.
        jdbc.queryForObject("SELECT id FROM system_tenant WHERE id=? AND deleted=0 FOR UPDATE",
                Long.class, tenantId);
        initializeLibrary(tenantId, "QMS", "QMS文件夹");
        initializeLibrary(tenantId, "GENERAL", "通用文件夹");
    }

    private void initializeLibrary(Long tenantId, String scope, String name) {
        var libraries = jdbc.query("""
                SELECT id,project_code,status,deleted FROM dcc_project_code
                WHERE tenant_id=? AND library_scope=? FOR UPDATE
                """, (rs, row) -> new Library(rs.getLong("id"), rs.getString("project_code"),
                rs.getString("status"), rs.getBoolean("deleted")), tenantId, scope);
        String code = "DCC-LIBRARY-" + scope;
        if (libraries.isEmpty()) {
            requireSingleInsert(jdbc.update("""
                    INSERT INTO dcc_project_code
                    (project_name,project_code,status,library_scope,tenant_id,creator,updater,create_time,update_time,deleted)
                    VALUES (?,?,'ENABLE',?,?,'tenant-create','tenant-create',NOW(),NOW(),0)
                    """, name, code, scope, tenantId));
        } else if (libraries.size() != 1 || libraries.get(0).deleted()
                || !"ENABLE".equals(libraries.get(0).status()) || !code.equals(libraries.get(0).code())) {
            throw new IllegalStateException("DCC_LIBRARY_CONFIGURATION_CONFLICT: " + scope);
        }
        Long libraryId = jdbc.queryForObject("""
                SELECT id FROM dcc_project_code WHERE tenant_id=? AND library_scope=? AND deleted=0
                """, Long.class, tenantId, scope);
        var roots = jdbc.query("""
                SELECT active,deleted FROM dcc_project_folder
                WHERE tenant_id=? AND project_code_id=? AND parent_id=0 FOR UPDATE
                """, (rs, row) -> rs.getBoolean("active") && !rs.getBoolean("deleted"), tenantId, libraryId);
        if (roots.isEmpty()) {
            requireSingleInsert(jdbc.update("""
                    INSERT INTO dcc_project_folder
                    (project_code_id,parent_id,name,sort_order,active,tenant_id,creator,updater,create_time,update_time,deleted)
                    VALUES (?,0,?,0,1,?,'tenant-create','tenant-create',NOW(),NOW(),0)
                    """, libraryId, name, tenantId));
        } else if (roots.size() != 1 || !roots.get(0)) {
            throw new IllegalStateException("DCC_LIBRARY_ROOT_CONFIGURATION_CONFLICT: " + scope);
        }
    }

    private static void requireSingleInsert(int affected) {
        if (affected != 1) throw new IllegalStateException("DCC_LIBRARY_INITIALIZATION_INSERT_FAILED");
    }

    private record Library(long id, String code, String status, boolean deleted) { }
}
