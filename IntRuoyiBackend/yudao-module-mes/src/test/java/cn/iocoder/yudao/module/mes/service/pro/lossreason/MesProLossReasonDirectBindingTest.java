package cn.iocoder.yudao.module.mes.service.pro.lossreason;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesRouteStartProductionLeaderAuthorizationService;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.route.MesProRouteProcessDO;
import org.junit.jupiter.api.*;
import org.mockito.MockedStatic;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesProLossReasonDirectBindingTest {
    JdbcTemplate jdbc;
    TransactionTemplate tx;
    MesProLossReasonBindingService service;
    MesProLossReasonService catalog;
    MesRouteStartProductionLeaderAuthorizationService auth;
    MockedStatic<SecurityFrameworkUtils> login;
    @BeforeEach void setup() {
        var ds = new DriverManagerDataSource("jdbc:h2:mem:"+UUID.randomUUID()+";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE mes_pro_loss_reason_sequence(tenant_id BIGINT PRIMARY KEY,next_number BIGINT NOT NULL)");
        jdbc.execute("CREATE TABLE mes_pro_loss_reason(id BIGINT PRIMARY KEY,tenant_id BIGINT,reason_number BIGINT,reason_code VARCHAR(40),reason_name VARCHAR(128),creator VARCHAR(64),create_time TIMESTAMP DEFAULT CURRENT_TIMESTAMP)");
        jdbc.execute("CREATE TABLE mes_pro_loss_reason_direct_binding(id BIGINT PRIMARY KEY,tenant_id BIGINT,route_id BIGINT,route_process_id BIGINT,process_id BIGINT,reason_id BIGINT,creator VARCHAR(64),UNIQUE(tenant_id,route_id,route_process_id,process_id,reason_id))");
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        catalog = new MesProLossReasonService();
        ReflectionTestUtils.setField(catalog,"jdbc",jdbc);
        service = new MesProLossReasonBindingService();
        auth = mock(MesRouteStartProductionLeaderAuthorizationService.class);
        ReflectionTestUtils.setField(service,"jdbc",jdbc);
        ReflectionTestUtils.setField(service,"reasons",catalog);
        ReflectionTestUtils.setField(service,"authorization",auth);
        when(auth.listAuthorizedRouteProcesses(12L)).thenReturn(List.of(MesProRouteProcessDO.builder().id(2L).routeId(1L).processId(3L).build()));
        login = mockStatic(SecurityFrameworkUtils.class);
        login.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(12L);
        TenantContextHolder.setTenantId(1L);
    }
    @AfterEach void cleanup() { login.close(); TenantContextHolder.clear(); }
    @Test void immediateBindingIsVisibleWithoutAnyRouteVersionAndIsScoped() {
        tx.execute(s -> service.bind(2L,null,"新原因"));
        assertEquals("新原因",service.available(1L,2L,3L).get(0).reasonName());
        assertTrue(service.available(9L,2L,3L).isEmpty());
        assertTrue(service.available(1L,9L,3L).isEmpty());
        assertTrue(service.available(1L,2L,9L).isEmpty());
        TenantContextHolder.setTenantId(2L);
        assertTrue(service.available(1L,2L,3L).isEmpty());
    }
    @Test void duplicateRejectedAndUnauthorizedCreationHasNoSideEffects() {
        tx.execute(s -> service.bind(2L,null,"新原因"));
        Long id = catalog.list(null).get(0).id();
        assertThrows(RuntimeException.class,()->tx.execute(s -> service.bind(2L,id,null)));
        doThrow(MesProLossReasonService.invalid("无权维护")).when(auth).assertCanMaintainRouteProcess(12L,9L);
        assertThrows(RuntimeException.class,()->tx.execute(s -> service.bind(9L,null,"越权原因")));
        assertEquals(1,catalog.list(null).size());
        assertEquals(1,service.available(1L,2L,3L).size());
    }
}
