package cn.iocoder.yudao.module.mes.service.md.autocode;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.system.api.tenant.TenantCreatedEvent;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/** 创建租户时一次初始化业务编号；与租户共用事务，已有配置不覆盖。 */
@Component
@RequiredArgsConstructor
public class MesTenantAutoCodeInitializer {
    private final JdbcTemplate jdbc;

    @EventListener
    @Transactional(propagation = Propagation.MANDATORY, rollbackFor = Exception.class)
    public void initialize(TenantCreatedEvent event) {
        Long tenant = TenantContextHolder.getRequiredTenantId();
        if (!tenant.equals(event.tenantId())) {
            throw new IllegalStateException("TENANT_INITIALIZATION_CONTEXT_MISMATCH");
        }
        jdbc.queryForObject("SELECT id FROM system_tenant WHERE id=? FOR UPDATE", Long.class, tenant);
        for (MesTenantAutoCodeCatalog.Rule definition : MesTenantAutoCodeCatalog.RULES) {
            initializeRule(tenant, definition);
        }
    }

    private void initializeRule(Long tenant, MesTenantAutoCodeCatalog.Rule definition) {
        Long count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM mes_md_auto_code_rule
                WHERE tenant_id=? AND code=? AND project_id IS NULL AND deleted=0
                """, Long.class, tenant, definition.code());
        if (count == null || count > 1) {
            throw new IllegalStateException("TENANT_CODE_RULE_COUNT_INVALID: " + definition.code());
        }
        if (count == 1) return;
        // 仅处理创建租户事件；新租户尚无业务历史，不在业务提交时补规则或重置流水。
        requireInserted(jdbc.update("""
                INSERT INTO mes_md_auto_code_rule (tenant_id,code,name,max_length,padded,status)
                VALUES (?,?,?,64,0,0)
                """, tenant, definition.code(), definition.name()));
        Long rule = jdbc.queryForObject("""
                SELECT id FROM mes_md_auto_code_rule
                WHERE tenant_id=? AND code=? AND project_id IS NULL AND deleted=0
                """, Long.class, tenant, definition.code());
        if (rule == null) throw new IllegalStateException("TENANT_CODE_RULE_ID_REQUIRED");
        requireInserted(jdbc.update("""
                INSERT INTO mes_md_auto_code_part (tenant_id,rule_id,sort,type,length,fix_character,cycle_flag)
                VALUES (?,?,1,3,?,?,0)
                """, tenant, rule, definition.prefix().length(), definition.prefix()));
        requireInserted(jdbc.update("""
                INSERT INTO mes_md_auto_code_part
                (tenant_id,rule_id,sort,type,length,serial_start_no,serial_step,cycle_flag)
                VALUES (?,?,2,4,?,1,1,0)
                """, tenant, rule, definition.serialWidth()));
    }

    private void requireInserted(int count) {
        if (count != 1) throw new IllegalStateException("TENANT_CODE_RULE_INSERT_ROW_COUNT_INVALID");
    }
}
