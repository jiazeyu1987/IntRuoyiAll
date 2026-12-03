package cn.iocoder.yudao.module.dcc.workbench;
import cn.iocoder.yudao.module.bpm.approval.service.ApprovalFlowableTaskQueryService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.workbench.*;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;
class DccApprovalWorkbenchSourceTest {
    private final DccApprovalWorkbenchMapper mapper=mock(DccApprovalWorkbenchMapper.class);
    private final ApprovalFlowableTaskQueryService queries=mock(ApprovalFlowableTaskQueryService.class);
    private final PermissionApi permissions=mock(PermissionApi.class);
    private final DccApprovalWorkbenchSource source=new DccApprovalWorkbenchSource(mapper,queries,permissions);
    private QueryContext query(){var q=new QueryContext();q.setTenantId(1L);q.setUserId(99L);q.setVisibility("visible");q.freezeVisibility(1);return q;}
    @Test void sameApprovalCenterPermissionAndExactActionContract() {
        when(permissions.hasAnyPermissions(99L,"bpm:task:query")).thenReturn(true);
        assertTrue(source.isAuthorized(99L,1L));assertFalse(source.isAuthorized(100L,1L));
        var row=new DccApprovalWorkbenchRow();row.setBusinessId("task");row.setControlledFileId("448");row.setProcessInstanceId("process");row.setProcessDefinitionKey("dcc-external-file-review");
        assertEquals("dcc.approval.open",source.action(row).actionKind());
        assertEquals(Map.of("taskId","task","controlledFileId","448","processInstanceId","process","processDefinitionKey","dcc-external-file-review"),source.action(row).payload());
        row.setControlledFileId(null);assertThrows(RuntimeException.class,()->source.action(row));
    }
    @Test void missingAuthorityOrBrokenFormalFileCannotProduceSuccessfulCount() {
        assertThrows(RuntimeException.class,()->source.count(query()));verifyNoInteractions(queries,mapper);
        when(permissions.hasAnyPermissions(99L,"bpm:task:query")).thenReturn(true);
        when(queries.dccWorkbenchParameters(1L,99L)).thenReturn(new HashMap<>());
        when(mapper.countBrokenDomain(anyMap())).thenReturn(1L);
        assertThrows(IllegalStateException.class,()->source.count(query()));verify(mapper,never()).count(anyMap());
    }
    @Test void visibilityIdentityLocksOnlyTheExactCurrentTask() {
        when(permissions.hasAnyPermissions(99L,"bpm:task:query")).thenReturn(true);
        when(queries.dccWorkbenchParameters(1L,99L)).thenReturn(new HashMap<>());
        when(mapper.rows(anyMap())).thenReturn(List.of());
        assertThrows(RuntimeException.class,()->source.resolveVisibilityIdentity(query(),"old-task"));
        verify(mapper).rows(argThat(p->"old-task".equals(p.get("taskId"))&&Boolean.TRUE.equals(p.get("lockIdentity"))));
    }
}
