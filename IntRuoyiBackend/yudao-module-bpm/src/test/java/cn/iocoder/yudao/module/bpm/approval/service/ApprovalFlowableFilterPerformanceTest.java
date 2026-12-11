package cn.iocoder.yudao.module.bpm.approval.service;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.core.*;
import cn.iocoder.yudao.module.bpm.approval.service.ownership.ApprovalProcessOwnershipService;
import cn.iocoder.yudao.module.bpm.dal.mysql.approval.ApprovalFlowableTaskQueryMapper;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import org.flowable.engine.*;
import org.junit.jupiter.api.*;
import org.mockito.ArgumentCaptor;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class ApprovalFlowableFilterPerformanceTest {
    private final ApprovalFlowableTaskQueryMapper mapper = mock(ApprovalFlowableTaskQueryMapper.class);
    private ApprovalFlowableTaskQueryService service;
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(91L);
        var configuration = mock(ProcessEngineConfiguration.class);
        when(configuration.getDatabaseType()).thenReturn("mysql");
        when(mapper.ownerships(anyMap())).thenReturn(List.of());
        service = new ApprovalFlowableTaskQueryService(mapper, mock(TaskService.class), mock(HistoryService.class),
                configuration, mock(PermissionApi.class), mock(ManagementService.class), mock(ApprovalProcessOwnershipService.class));
    }
    @AfterEach void cleanup() { TenantContextHolder.clear(); }
    private ApprovalTaskQueryContext context(String key) {
        return ApprovalTaskQueryContext.of(100L,ApprovalTaskViewType.TODO,ApprovalModuleCode.BPM,null,1,20,true)
                .setListFilters("[{\"key\":\""+key+"\",\"operator\":\"contains\",\"value\":\"NO_MATCH_1211 nv. n_title.\"}]");
    }
    @Test void sourceFilterSkipsNativeCalculationsAndPreservesBoundValues() {
        for (boolean done : List.of(false,true)) {
            if(done) service.done(context("source"),"BPM"); else service.todo(context("source"),"BPM");
        }
        ArgumentCaptor<Map<String,Object>> capture = ArgumentCaptor.forClass(Map.class);
        verify(mapper,times(2)).count(capture.capture());
        for (var parameters : capture.getAllValues()) {
            assertEquals("",parameters.get("nativeVariablesSql"));
            assertEquals("",parameters.get("nativeExtraSql"));
            assertEquals(91L,parameters.get("tenant"));
            var wrapper=(com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<?>)parameters.get("ew");
            assertFalse(wrapper.getSqlSegment().contains("NO_MATCH_1211"));
            assertTrue(wrapper.getParamNameValuePairs().containsValue("%no!_match!_1211 nv. n!_title.%"));
        }
        verify(mapper,never()).window(anyMap());
    }
    @Test void onlyReferencedProjectionsAndTheirDependenciesAreJoined() {
        var projections = new LinkedHashMap<String,String>();
        projections.put("domain_file", "'file'");
        projections.put("domain_summary", "CONCAT(domain_file.value, n_current_node.value)");
        projections.put("unused_title", "n_title.resolved_title");
        var projection = new NativeApprovalListFilterSql.Projection(Map.of(),projections);
        assertEquals("",projection.joinsFor("'source'"));
        String extra=projection.joinsFor("domain_summary.value");
        assertTrue(extra.contains(" domain_file ON TRUE"));
        assertTrue(extra.contains(" domain_summary ON TRUE"));
        assertFalse(extra.contains("unused_title"));
        String nativeSql=NativeApprovalListFilterSql.variablesJoin("t.PROC_INST_ID_",true,extra);
        assertTrue(nativeSql.contains("ACT_RU_VARIABLE"));
        assertTrue(nativeSql.contains("n_current_node ON TRUE"));
        assertFalse(nativeSql.contains("n_title ON TRUE"));
        assertFalse(nativeSql.contains("n_tags ON TRUE"));
    }
    @Test void summaryFilterRetainsTitleTagsVariablesAndCountOnlyDoesNotReadWindow() {
        service.done(context("businessSummary"),"BPM");
        verify(mapper).count(argThat(p -> ((String)p.get("nativeVariablesSql")).contains("n_title ON TRUE")
                && ((String)p.get("nativeVariablesSql")).contains("n_tags ON TRUE")
                && ((String)p.get("nativeVariablesSql")).contains("ACT_HI_VARINST")));
        verify(mapper,never()).window(anyMap());
        reset(mapper);
        when(mapper.ownerships(anyMap())).thenReturn(List.of());
        when(mapper.count(anyMap())).thenReturn(2L);
        assertEquals(2L,service.done(context("source").withWindow(new ApprovalQueryWindow(0,0)),"BPM").getTotal());
        verify(mapper,never()).window(anyMap());
    }
    @Test void initiatedEmptyResultStopsBeforeWindowAndInvalidFiltersStillFail() {
        assertEquals(0L,service.initiated(context("source")).getTotal());
        verify(mapper).countInitiated(argThat(p -> "".equals(p.get("nativeVariablesSql"))));
        verify(mapper,never()).windowInitiated(anyMap());
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.done(context("unknown"),"BPM"));
    }
}
