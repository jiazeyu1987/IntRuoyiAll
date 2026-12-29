package cn.iocoder.yudao.module.showroom.approval;

import cn.iocoder.yudao.framework.test.core.ut.BaseDbUnitTest;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.core.*;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalTaskQueryContext;
import cn.iocoder.yudao.module.showroom.dal.dataobject.workflow.ShowroomChangeRequestDO;
import cn.iocoder.yudao.module.showroom.dal.mysql.workflow.*;
import jakarta.annotation.Resource;
import org.junit.jupiter.api.*;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

@org.springframework.context.annotation.Import(cn.iocoder.yudao.module.showroom.support.ShowroomMysqlTextTestConfiguration.class)
class ShowroomApprovalQueryMapperTest extends BaseDbUnitTest {
    @Resource private ShowroomApprovalQueryMapper query;
    @Resource private ShowroomChangeRequestMapper requests;
    @Resource private ShowroomChangeRequestSignatureMapper signatures;
    @Resource private javax.sql.DataSource dataSource;

    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void displayedNodeResultAndCapabilityFilterAuthorizedSourceBeforeCountAndWindow() {
        TenantContextHolder.setTenantId(122L);
        Long first=insert(122L,100L,"PENDING_SUPERVISOR_REVIEW");
        Long second=insert(122L,100L,"PENDING_SUPERVISOR_REVIEW");
        insert(122L,101L,"PENDING_SUPERVISOR_REVIEW");
        insert(122L,100L,"PUBLISHED");
        insert(123L,100L,"PENDING_SUPERVISOR_REVIEW");
        var context=ApprovalTaskQueryContext.of(100L,ApprovalTaskViewType.TODO,ApprovalModuleCode.SHOWROOM,null,1,1)
                .setListFilters("[{\"key\":\"node\",\"operator\":\"contains\",\"value\":\"主管审核\"},{\"key\":\"approvalResult\",\"operator\":\"contains\",\"value\":\"决定未知\"},{\"key\":\"capabilities\",\"operator\":\"eq\",\"value\":\"SIGNATURE_AUTHORIZATION\"}]");
        assertEquals(2L,query.count(query.query(context)));
        var firstWindow=query.query(context);firstWindow.last("ORDER BY c.id ASC LIMIT 1");
        assertEquals(List.of(first),query.window(firstWindow));
        var next=query.query(context);next.last("ORDER BY c.id ASC LIMIT 1 OFFSET 1");
        assertEquals(List.of(second),query.window(next));
        context.setListFilters("[{\"key\":\"node\",\"operator\":\"eq\",\"value\":\"已驳回 未配置中文状态\"}]");
        assertEquals(0L,query.count(query.query(context)));
    }
    @Test void readsOnlyValidSignaturesForTheExactRequestAndTenant() {
        TenantContextHolder.setTenantId(122L);
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(dataSource);
        for (long tenant : List.of(122L, 123L)) {
            for (String status : List.of("VALID", "INVALID")) {
                jdbc.update("""
                    INSERT INTO system_electronic_signature
                    (tenant_id,module_code,subject_type,subject_id,node_code,action_code,actor_id,reason,
                     authentication_method,verification_status,signed_at,business_occurred_at)
                    VALUES (?,'SHOWROOM','SHOWROOM_CHANGE_REQUEST','12345','SUPERVISOR','REJECT',100,'核对文案',
                            'SESSION_PLUS_PIN',?,'2026-12-24 01:02:03','2026-12-23 22:10:09')
                    """, tenant, status);
            }
        }
        assertTrue(signatures.selectListByChangeRequestId(1234L).isEmpty());
        var rows = signatures.selectListByChangeRequestId(12345L);
        assertEquals(1, rows.size());
        var row = rows.get(0);
        assertEquals(12345L, row.getChangeRequestId());
        assertEquals("REJECT", row.getActionType());
        assertEquals("核对文案", row.getComment());
        assertEquals("PIN", row.getSignatureMode());
        assertEquals(LocalDateTime.of(2026,12,23,22,10,9), row.getBusinessOccurredAt());
        assertEquals(LocalDateTime.of(2026,12,24,1,2,3), row.getSignedAt());
    }

    private Long insert(Long tenant,Long supervisor,String status) {
        var row=ShowroomChangeRequestDO.builder().targetType("PRODUCT").targetId(1L).targetRevisionId(1L)
                .moduleCode("SHOWROOM").requestType("CONTENT_UPDATE").submissionSource("MANUAL")
                .status(status).submittedBy(200L).submittedAt(LocalDateTime.of(2026,1,1,10,0))
                .supervisorUserId(supervisor).gaoxinUserId(300L).build();
        row.setTenantId(tenant);requests.insert(row);return row.getId();
    }
}
