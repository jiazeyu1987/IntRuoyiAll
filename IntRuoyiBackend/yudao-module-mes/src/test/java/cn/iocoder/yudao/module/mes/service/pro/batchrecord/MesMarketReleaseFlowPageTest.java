package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionPageReqVO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchSearchMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchVisibilityQuery;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrBatchExecutionOriginMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.batchrecord.MesProEdhrReleaseTransactionMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.framework.security.core.LoginUser;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import static org.springframework.test.util.ReflectionTestUtils.setField;
import static org.mockito.Mockito.*;
import java.time.LocalDateTime;
import java.util.Map;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import javax.sql.DataSource;
import java.util.List;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class MesMarketReleaseFlowPageTest extends BaseDbUnitTest {
    @Resource DataSource dataSource;
    @Resource MesProEdhrBatchExecutionMapper batches;
    @Resource MesProEdhrBatchSearchMapper search;
    @Resource MesProEdhrReleaseTransactionMapper transactions;
    @Resource MesProEdhrBatchExecutionOriginMapper origins;
    @Resource MesProcessPoolActiveOrderReleaseApplicationMapper applications;
    private JdbcTemplate jdbc;

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(1L);
        jdbc = new JdbcTemplate(dataSource);
    }

    @AfterEach void clear() {
        TenantContextHolder.clear();
        SecurityContextHolder.clearContext();
    }

    @Test
    @org.springframework.transaction.annotation.Transactional
    void marketSignatureMovesTheBatchFromPendingToDatedHistoryWithoutFormalRelease() {
        jdbc.execute("CREATE LOCAL TEMPORARY TABLE mes_pro_process_pool_active_order "
                + "(id BIGINT,tenant_id BIGINT,work_order_id BIGINT,joined_at TIMESTAMP)");
        try {
            jdbc.update("INSERT INTO mes_pro_process_pool_active_order VALUES (33,1,90,'2026-12-20 08:00:00')");
            jdbc.update("INSERT INTO mes_pro_edhr_batch_execution_origin "
                    + "(tenant_id,batch_execution_id,entry_type,origin_key,active_order_id,work_order_id,source_snapshot_hash,"
                    + "batch_provision_receipt_id,batch_provision_status,source_bundle_hash,idempotency_key,relation_status,captured_at)"
                    + " VALUES (1,90,'ACTIVE_ORDER','FLOW90',33,90,'hash',1,'SUCCESS','bundle','key90','ACTIVE',CURRENT_TIMESTAMP)");
            checkMarketHistory();
        } finally {
            jdbc.execute("DROP TABLE mes_pro_process_pool_active_order");
        }
    }

    private void checkMarketHistory() {
        var user = new LoginUser();
        user.setId(8L);
        user.setTenantId(1L);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, List.of()));
        jdbc.update("INSERT INTO mes_pro_edhr_batch_execution "
                + "(id,tenant_id,batch_execution_code,work_order_id,work_order_code,batch_code,route_id,status) "
                + "VALUES (90,1,'FLOW-90',90,'881MO008486','20191211',1,0)");
        var service = new MesProEdhrBatchExecutionServiceImpl();
        var flows = mock(MesReleaseRehearsalService.class);
        var permissions = mock(PermissionApi.class);
        var access = mock(MesMarketReleaseAccess.class);
        var orders = mock(MesProWorkOrderMapper.class);
        var visibility = mock(MesProEdhrBatchVisibilityQueryService.class);
        setField(service, "releaseRehearsals", flows);
        setField(service, "permissionApi", permissions);
        setField(service, "marketReleaseAccess", access);
        setField(service, "workOrderMapper", orders);
        setField(service, "batchVisibilityQueryService", visibility);
        setField(service, "traceSearchScopeService", new MesProEdhrTraceSearchScopeService(null));
        setField(service, "batchLookupService", mock(MesProEdhrBatchLookupService.class));
        setField(service, "batchSummaryReader", mock(MesProEdhrBatchSummaryReader.class));
        setField(service, "operationAuditService", mock(MesProEdhrOperationAuditService.class));
        setField(service, "batchExecutionMapper", batches);
        setField(service, "batchSearchMapper", search);
        setField(service, "releaseTransactionMapper", transactions);
        setField(service, "batchExecutionOriginMapper", origins);
        when(visibility.prepare(any(), eq(8L), any())).thenReturn(new MesProEdhrBatchVisibilityQuery(1L,8L,true,List.of()));
        when(permissions.hasAnyPermissions(8L, "mes:pro-edhr-release:approve")).thenReturn(true);
        when(access.get(90L,8L)).thenReturn(new MesMarketReleaseAccess.Access(true,true,false,false,null,null,null,null));
        var order = new MesProWorkOrderDO();
        order.setId(90L);
        order.setTenantId(1L);
        when(orders.selectBatchIds(List.of(90L))).thenReturn(List.of(order));
        var pending = new EdhrBatchExecutionPageReqVO();
        pending.setIncludeReleaseRehearsals(true);
        pending.setSummaryOnly(true);
        pending.setExcludeReleased(true);
        var history = new EdhrBatchExecutionPageReqVO();
        history.setIncludeReleaseRehearsals(true);
        history.setWorkOrderCode("881MO008486");
        history.setBatchCode("20191211");
        var start = LocalDateTime.of(2026,12,21,9,0);
        history.setReleaseApprovedTime(new LocalDateTime[]{start, start.plusHours(2)});
        var before = new MesReleaseRehearsalService.Item(90L,"854","90","881MO008486","20191211",2,List.of(),"8588",null);
        var after = new MesReleaseRehearsalService.Item(90L,"854","90","881MO008486","20191211",2,List.of(),"8588","9001");
        when(flows.list(8L, MesReleaseRehearsalService.Stage.MARKET)).thenReturn(List.of(before),List.of(after));
        assertEquals(before, service.getPage(pending).getList().get(0).getReleaseRehearsal());
        assertEquals(0L, service.getHistoryPage(history).getTotal());
        when(flows.completedFlows()).thenReturn(Map.of(90L, new MesReleaseRehearsalService.Completion(
                "881MO008486","20191211",start,start.plusHours(1),8L)));
        when(flows.completedBatchExecutionIds()).thenReturn(Set.of(90L));
        assertEquals(0L, service.getPage(pending).getTotal());
        when(flows.list(8L, MesReleaseRehearsalService.Stage.MARKET)).thenReturn(List.of());
        assertEquals(0L, service.getPage(pending).getTotal());
        var row = service.getHistoryPage(history).getList().get(0);
        assertEquals("SIGNATURE_FLOW_COMPLETED", row.getReleaseStatus());
        assertEquals(LocalDateTime.of(2026,12,20,8,0), row.getStartedAt());
        assertEquals(start, row.getFlowProductionAt());
        assertEquals(start.plusHours(1), row.getFlowMarketAt());
        assertNull(row.getReleaseTransactionId());
        assertNull(row.getReleaseApprovedAt());
        history.setReleaseApprovedTime(new LocalDateTime[]{start.minusDays(1), start});
        assertEquals(0L, service.getHistoryPage(history).getTotal());
    }

    @Test void signedBatchesAreSearchableWithoutCreatingReleasedTransactions() {
        for (long id : List.of(84L, 86L, 87L, 88L, 89L, 90L, 91L)) {
            jdbc.update("INSERT INTO mes_pro_edhr_batch_execution "
                    + "(id,tenant_id,batch_execution_code,work_order_id,work_order_code,batch_code,route_id,status) "
                    + "VALUES (?,?,?,?,?,?,1,0)", id, id == 91 ? 2 : 1, "FLOW-" + id, id, "WO-" + id, "LOT-" + id);
        }
        var request = new EdhrBatchExecutionPageReqVO();
        request.setCompletedTraceOnly(true);
        var ids = Set.of(84L, 86L, 87L, 88L, 89L, 90L, 91L);
        var query = batches.buildPageQuery(request, ids);
        query.getExpression().getOrderBy().clear();
        assertEquals(6L, search.selectSearchCount(1L, query));
        assertEquals(88L, search.selectSearchPage(1L, query, 2, 1).get(0).getId());
        request.setWorkOrderCode("WO-89");
        var exact = batches.buildPageQuery(request, ids);
        exact.getExpression().getOrderBy().clear();
        assertEquals(1L, search.selectSearchCount(1L, exact));
        assertEquals(89L, search.selectSearchPage(1L, exact, 0, 1).get(0).getId());
        var formal = batches.buildPageQuery(request);
        formal.getExpression().getOrderBy().clear();
        assertEquals(0L, search.selectSearchCount(1L, formal));
    }

    @Test void pendingCountExcludesSignedApplicationsBeforePaging() {
        for (long id : List.of(84L, 86L, 87L, 88L, 89L, 90L)) {
            jdbc.update("INSERT INTO mes_pro_process_pool_active_order_release_application "
                    + "(id,tenant_id,active_order_id,work_order_id,route_id,route_version_id,pqc_release_work_task_id,"
                    + "application_status,source_snapshot_hash,request_idempotency_key,business_idempotency_key) "
                    + "VALUES (?,1,?,?,1,1,?,'PQC_RELEASE_PENDING','source',?,?)", id,id,id,id+764,"REQ-"+id,"BUS-"+id);
            jdbc.update("INSERT INTO mes_pro_edhr_work_task "
                    + "(id,tenant_id,task_code,task_type,business_scope_type,business_scope_id,candidate_user_snapshot,status,action_url)"
                    + " VALUES (?,1,?,'PQC_PRODUCTION_RELEASE','RELEASE_APPLICATION',?,'8,9','TODO','/pqc')",
                    id+764,"TASK-"+id,id);
        }
        var page = new PageParam();
        page.setPageSize(2);
        var pending = applications.selectPqcReleasePageWithSignatures(page,1L,8L,"PENDING",null,null,
                null,null,null,List.of(89L,90L));
        assertEquals(4L,pending.getTotal());
        assertEquals(88L,pending.getList().get(0).getId());
        assertEquals(6L,applications.selectPqcReleasePage(page,1L,8L,"PENDING",null,null,null,null,null).getTotal());
    }
}
