package cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import java.util.*;
import static cn.iocoder.yudao.framework.common.exception.util.ServiceExceptionUtil.invalidParamException;

/** Validates stable catalog detail identities without inventing project bindings. */
@Service
public class DccRegistrationCertificateCatalogSelectionService {
    private final JdbcTemplate jdbc;
    @jakarta.annotation.Resource private cn.iocoder.yudao.module.system.api.permission.PermissionApi permissions;

    public List<Long> boundIds(Long tenant, Long certificateId) {
        return jdbc.queryForList("""
                SELECT DISTINCT p.id FROM dcc_registration_certificate_product b
                  JOIN dcc_product_catalog p ON p.tenant_id=b.tenant_id AND p.id=b.product_catalog_id AND p.deleted=0
                 WHERE b.tenant_id=? AND b.certificate_id=? AND b.state='BOUND' ORDER BY p.id
                """, Long.class, tenant, certificateId);
    }

    public boolean canRead(Long actor) {
        return actor != null && permissions.hasAnyPermissions(actor, "dcc:project-code:query");
    }

    public List<Long> validateForActor(Long tenant, Long actor, Object value, boolean required) {
        if (!canRead(actor))
            throw invalidParamException("无权选择产品目录明细，请联系管理员授权");
        return validate(tenant, value, required);
    }
    public DccRegistrationCertificateCatalogSelectionService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public List<Long> validate(Long tenant, Object value, boolean required) {
        if (value == null && !required) return null;
        if (!(value instanceof List<?> values) || required && values.isEmpty())
            throw invalidParamException("请至少选择一条关联产品明细");
        Set<Long> ids = new TreeSet<>();
        for (Object raw : values) {
            Long id;
            try { id = Long.valueOf(String.valueOf(raw)); }
            catch (NumberFormatException e) { throw invalidParamException("关联产品明细ID无效"); }
            if (id <= 0) throw invalidParamException("关联产品明细ID无效");
            ids.add(id);
        }
        for (Long id : ids) {
            var rows = jdbc.queryForList("SELECT c.id FROM dcc_product_catalog c JOIN dcc_product_catalog_node n4 ON n4.id=c.directory_node_id AND n4.tenant_id=c.tenant_id AND n4.depth=4 JOIN dcc_product_catalog_node n3 ON n3.id=n4.parent_id AND n3.tenant_id=c.tenant_id AND n3.depth=3 JOIN dcc_product_catalog_node n2 ON n2.id=n3.parent_id AND n2.tenant_id=c.tenant_id AND n2.depth=2 JOIN dcc_product_catalog_node n1 ON n1.id=n2.parent_id AND n1.tenant_id=c.tenant_id AND n1.depth=1 AND n1.parent_id=0 WHERE c.tenant_id=? AND c.id=? AND c.deleted=0 FOR UPDATE", Long.class, tenant, id);
            if (rows.size() != 1) throw invalidParamException("关联产品明细「" + id + "」已失效或无权选择，请重新选择");
        }
        return List.copyOf(ids);
    }
}
