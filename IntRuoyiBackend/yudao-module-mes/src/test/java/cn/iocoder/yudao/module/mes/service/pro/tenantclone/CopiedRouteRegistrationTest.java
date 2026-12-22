package cn.iocoder.yudao.module.mes.service.pro.tenantclone;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.util.TenantUtils;
import cn.iocoder.yudao.module.erp.service.ErpOperationRejectedException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteVersionDO;
import cn.iocoder.yudao.module.mes.service.pro.route.MesProRouteControlledContentAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class CopiedRouteRegistrationTest {
    private final JdbcTemplate db = new JdbcTemplate(new DriverManagerDataSource(
            "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
    private final MesProRouteControlledContentAdapter content = mock(MesProRouteControlledContentAdapter.class);
    private final BusinessTenantCopyService service = new BusinessTenantCopyService(null, db, null, null, null, null, content, null);

    @BeforeEach void setUp() {
        db.execute("CREATE TABLE mes_pro_route(id BIGINT, tenant_id BIGINT, node_type VARCHAR, deleted INT)");
        db.execute("CREATE TABLE mes_pro_route_version(id BIGINT, tenant_id BIGINT, route_id BIGINT, version_no VARCHAR, "
                + "lifecycle_status VARCHAR, active INT, deleted INT)");
        db.update("INSERT INTO mes_pro_route VALUES (1,7,'FLOW',0),(2,8,'FLOW',0),(3,8,'GROUP',0),(4,8,'FLOW',1)");
        db.update("""
                INSERT INTO mes_pro_route_version VALUES (10,7,1,'V9','ACTIVE',1,0),(20,8,2,'V9','ACTIVE',1,0),
                (21,8,2,'V10','DRAFT',0,0),(22,8,2,'V8','ACTIVE',1,1),(30,8,3,'V1','ACTIVE',1,0),
                (40,8,4,'V1','ACTIVE',1,0)
                """);
    }

    @Test void registersOnlyTargetFlowUnderTargetTenant() {
        doAnswer(call -> {
            assertEquals(8L, TenantContextHolder.getTenantId());
            MesProRouteVersionDO version = call.getArgument(0);
            assertEquals(2L, version.getRouteId());
            assertEquals(20L, version.getId());
            assertEquals("V9", version.getVersionNo());
            assertEquals("ACTIVE", version.getLifecycleStatus());
            assertTrue(version.getActive());
            return null;
        }).when(content).recordActiveRegistered(any(), eq(91L), anyString());
        TenantUtils.execute(7L, () -> {
            service.registerCopiedRoutes(8, 91, 1);
            assertEquals(7L, TenantContextHolder.getTenantId());
        });
        verify(content).recordActiveRegistered(any(), eq(91L), anyString());
    }

    @Test void missingOrDuplicateVersionsBlockRegistration() {
        assertThrows(ErpOperationRejectedException.class, () -> service.registerCopiedRoutes(8, 91, 2));
        db.update("INSERT INTO mes_pro_route_version VALUES (23,8,2,'V11','ACTIVE',1,0)");
        assertThrows(ErpOperationRejectedException.class, () -> service.registerCopiedRoutes(8, 91, 2));
        verifyNoInteractions(content);
    }

    @Test void registrationFailurePropagatesToCopyTransaction() {
        doThrow(new IllegalStateException("登记失败")).when(content).recordActiveRegistered(any(), anyLong(), anyString());
        assertThrows(IllegalStateException.class, () -> service.registerCopiedRoutes(8, 91, 1));
    }
}
