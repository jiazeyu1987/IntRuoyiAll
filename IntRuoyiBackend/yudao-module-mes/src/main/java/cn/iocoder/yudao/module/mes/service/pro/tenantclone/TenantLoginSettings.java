package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.hutool.crypto.digest.DigestUtil;
import cn.iocoder.yudao.framework.common.util.json.JsonUtils;
import cn.iocoder.yudao.module.infra.enums.config.PasswordMaxAgeConfig;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import static cn.iocoder.yudao.module.mes.service.pro.tenantclone.EdhrRecipe.require;

/** Login and signing settings belong to the account scope, even when no production order is selected. */
final class TenantLoginSettings {
    private final JdbcTemplate db;
    private final long source;
    final int authorizations;
    final String fingerprint;

    TenantLoginSettings(JdbcTemplate db, long source, int users) {
        this.db = db;
        this.source = source;
        var grants = db.queryForList("""
                SELECT a.user_id,a.electronic_signature_enabled,a.authorization_state,a.locked_until,a.lock_reason,
                       a.last_failure_at,a.failure_count,u.status,u.login_locked,u.password_update_time,
                       u.password_credential_status,u.signature_credential_version,u.update_time
                FROM dcc_electronic_signature_authorization a JOIN system_users u
                ON u.tenant_id=a.tenant_id AND u.id=a.user_id AND u.deleted=0
                WHERE a.tenant_id=? AND a.deleted=0 ORDER BY a.user_id""", source);
        authorizations = grants.size();
        require(authorizations == users && grants.stream().map(row -> row.get("user_id")).distinct().count() == users,
                "来源用户缺少唯一的签名授权记录");
        var settings = db.queryForList("SELECT value FROM infra_tenant_config WHERE tenant_id=? AND deleted=0 AND config_key=?",
                String.class, source, PasswordMaxAgeConfig.KEY);
        require(settings.size() == 1, "来源租户缺少密码有效期配置");
        PasswordMaxAgeConfig.parseRequired(settings.get(0));
        fingerprint = DigestUtil.sha256Hex(JsonUtils.toJsonString(List.of(grants, settings)));
    }

    void copy(long target) {
        db.update("""
                INSERT INTO infra_tenant_config(tenant_id,category,type,name,config_key,value,visible,remark,creator,updater)
                SELECT ?,s.category,s.type,s.name,s.config_key,s.value,s.visible,s.remark,s.creator,s.updater FROM infra_tenant_config s
                WHERE s.tenant_id=? AND s.deleted=0 AND s.config_key=? ON DUPLICATE KEY UPDATE value=s.value""",
                target, source, PasswordMaxAgeConfig.KEY);
        // Tenant creation already provisioned its contact. Never create two grants for one user.
        String matchingAccounts = """
                FROM dcc_electronic_signature_authorization a
                JOIN system_users s ON s.id=a.user_id AND s.tenant_id=a.tenant_id AND s.deleted=0
                JOIN system_users d ON d.tenant_id=? AND d.canonical_username=s.canonical_username AND d.deleted=0
                LEFT JOIN dcc_electronic_signature_authorization g ON g.tenant_id=d.tenant_id AND g.user_id=d.id AND g.deleted=0
                WHERE a.tenant_id=? AND a.deleted=0
                """;
        db.update("""
                UPDATE dcc_electronic_signature_authorization g
                JOIN system_users d ON d.tenant_id=g.tenant_id AND d.id=g.user_id AND d.deleted=0
                JOIN system_users s ON s.tenant_id=? AND s.canonical_username=d.canonical_username AND s.deleted=0
                JOIN dcc_electronic_signature_authorization a ON a.tenant_id=s.tenant_id AND a.user_id=s.id AND a.deleted=0
                SET g.electronic_signature_enabled=a.electronic_signature_enabled,g.authorization_state=a.authorization_state,
                    g.locked_until=a.locked_until,g.lock_reason=a.lock_reason,g.last_failure_at=a.last_failure_at,g.failure_count=a.failure_count
                WHERE g.tenant_id=? AND g.deleted=0
                """, source, target);
        db.update("""
                INSERT INTO dcc_electronic_signature_authorization(tenant_id,user_id,electronic_signature_enabled,authorization_state,
                    locked_until,lock_reason,last_failure_at,failure_count,creator,updater)
                SELECT d.tenant_id,d.id,a.electronic_signature_enabled,a.authorization_state,a.locked_until,a.lock_reason,a.last_failure_at,
                    a.failure_count,d.id,d.id
                """ + matchingAccounts + " AND g.id IS NULL", target, source);
        int matched = db.queryForObject("SELECT COUNT(*) " + matchingAccounts + """
                AND g.id IS NOT NULL AND g.electronic_signature_enabled=a.electronic_signature_enabled
                AND g.authorization_state=a.authorization_state AND g.locked_until <=> a.locked_until
                AND g.lock_reason <=> a.lock_reason AND g.last_failure_at <=> a.last_failure_at AND g.failure_count=a.failure_count
                """, Integer.class, target, source);
        require(matched == authorizations, "签名授权核验失败");
    }
}
