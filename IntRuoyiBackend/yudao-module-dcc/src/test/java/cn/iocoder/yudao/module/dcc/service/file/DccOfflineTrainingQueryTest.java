package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.bpm.approval.core.*;
import cn.iocoder.yudao.module.bpm.approval.service.*;
import cn.iocoder.yudao.module.dcc.dal.mysql.file.DccControlledFileMapper;
import cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO;
import cn.iocoder.yudao.module.dcc.enums.DccFileCategoryPermissionActionEnum;
import cn.iocoder.yudao.module.dcc.service.projectcode.access.DccProjectAccessService;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import net.sf.jsqlparser.expression.LongValue;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.AfterEach;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

class DccOfflineTrainingQueryTest {
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test void effectiveEditorNeedsNoSeparateTrainingGrantOrAssignment() {
        TenantContextHolder.setTenantId(123L);
        var categories=mock(DccControlledFileCategoryPermissionSupport.class);
        var users=mock(AdminUserApi.class);
        var permissions=mock(PermissionApi.class);
        var fileScope=mock(DccControlledFileAssignmentScopeService.class);
        var account=new AdminUserRespDTO();account.setId(7L);account.setTenantId(123L);account.setStatus(0);
        when(users.getUser(7L)).thenReturn(account);
        when(permissions.hasAnyPermissions(7L,"dcc:controlled-file:query")).thenReturn(true);
        var file=new cn.iocoder.yudao.module.dcc.dal.dataobject.file.DccControlledFileDO();
        file.setId(30L);file.setTenantId(123L);file.setRequesterId(7L);file.setCategoryId(3L);file.setDccProjectCodeId(10L);
        when(categories.hasFilePermission(file,7L,DccFileCategoryPermissionActionEnum.EDIT)).thenReturn(true);
        var service=new DccOfflineTrainingRecordService();
        ReflectionTestUtils.setField(service,"users",users);ReflectionTestUtils.setField(service,"permissions",permissions);
        ReflectionTestUtils.setField(service,"categories",categories);ReflectionTestUtils.setField(service,"fileScope",fileScope);
        assertEquals(java.util.List.of(7L),service.requireConfiguredRecipients(file));
        verifyNoInteractions(fileScope);
        when(categories.hasFilePermission(file,7L,DccFileCategoryPermissionActionEnum.EDIT)).thenReturn(false);
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,()->service.requireConfiguredRecipients(file));
    }

    private static DccOfflineTrainingRecordService queryService(DccControlledFileMapper files) {
        TenantContextHolder.setTenantId(123L);
        var users=mock(AdminUserApi.class);
        var permissions=mock(PermissionApi.class);
        var categories=mock(DccControlledFileCategoryPermissionSupport.class);
        var fileScope=mock(DccControlledFileAssignmentScopeService.class);
        var projects=mock(DccProjectAccessService.class);
        var account=new AdminUserRespDTO();account.setId(7L);account.setTenantId(123L);account.setStatus(0);
        when(users.getUser(7L)).thenReturn(account);
        when(permissions.hasAnyPermissions(7L,"dcc:controlled-file:query")).thenReturn(true);
        when(categories.exactCategoryIds(7L,DccFileCategoryPermissionActionEnum.TRAINING_RECORD)).thenReturn(Set.of(2L));
        when(categories.editableCategoryIds(7L)).thenReturn(Set.of(3L));
        when(fileScope.resolveActiveAssignedControlledFileIds(7L)).thenReturn(Set.of(30L));
        when(projects.editorScope(7L)).thenReturn(new DccProjectAccessService.EditorScope(false,Set.of(10L),true,false));
        var service=new DccOfflineTrainingRecordService();
        ReflectionTestUtils.setField(service,"files",files);ReflectionTestUtils.setField(service,"users",users);
        ReflectionTestUtils.setField(service,"permissions",permissions);ReflectionTestUtils.setField(service,"categories",categories);
        ReflectionTestUtils.setField(service,"fileScope",fileScope);ReflectionTestUtils.setField(service,"projectAccess",projects);
        return service;
    }

    @Test void countOnlyAppliesActorAclAndColumnPredicatesWithoutLoadingAllCandidates() {
        var files=mock(DccControlledFileMapper.class);
        var service=queryService(files);
        when(files.selectCount(any())).thenReturn(70L);
        var context=ApprovalTaskQueryContext.of(7L,ApprovalTaskViewType.TODO,ApprovalModuleCode.DCC,null,1,20)
                .setListFilters("[{\"key\":\"source\",\"operator\":\"contains\",\"value\":\"文控' OR 1=1\"}]")
                .withWindow(new ApprovalQueryWindow(0,0));
        var result=service.pageForActor(context);
        assertEquals(70L,result.getTotal());assertTrue(result.getList().isEmpty());
        @SuppressWarnings("rawtypes") var captured=ArgumentCaptor.forClass(QueryWrapper.class);
        verify(files).selectCount(captured.capture());
        var query=captured.getValue();String sql=query.getSqlSegment();
        assertTrue(sql.contains("dcc_controlled_file.requester_id=7"));
        assertTrue(sql.contains("dcc_controlled_file.file_owner_user_id=7"));
        assertTrue(sql.contains("dcc_controlled_file.id IN (30)"));
        assertTrue(sql.contains("ep.tenant_id=123"));
        assertFalse(sql.contains("文控' OR 1=1"));
        assertTrue(query.getParamNameValuePairs().containsValue("%文控' or 1=1%"));
        verify(files,never()).selectOfflineTrainingCandidates(anyLong());
        verify(files,never()).selectList(any(com.baomidou.mybatisplus.core.conditions.Wrapper.class));
    }

    @ParameterizedTest
    @ValueSource(strings = {"businessSummary", "keyword", "node"})
    void tenantInterceptorParsesTrainingCountAndWindow(String key) {
        var files = mock(DccControlledFileMapper.class);
        var service = queryService(files);
        var context = ApprovalTaskQueryContext.of(7L, ApprovalTaskViewType.TODO, ApprovalModuleCode.DCC, null, 1, 20)
                .setListFilters("[{\"key\":\"" + key + "\",\"operator\":\"contains\",\"value\":\"LT-SIG01A2A766-A\"}]")
                .withWindow(new ApprovalQueryWindow(0, 20));
        var tenant = new TenantLineInnerInterceptor(() -> new LongValue(TenantContextHolder.getRequiredTenantId()));
        when(files.selectCount(any())).thenAnswer(call -> {
            QueryWrapper<DccControlledFileDO> query = call.getArgument(0);
            String predicate = boundSql(query);
            assertFalse(predicate.contains("LT-SIG01A2A766-A"));
            assertTrue(query.getParamNameValuePairs().containsValue("%lt-sig01a2a766-a%"));
            assertTrue(predicate.contains("组织培训并上传本次记录"));
            assertTrue(predicate.contains("上传本次线下培训记录"));
            assertTrue(predicate.contains("组织本轮文件培训"));
            if (!key.equals("node")) {
                assertTrue(predicate.contains("版本："));
                assertTrue(predicate.contains("文件编号"));
                assertTrue(predicate.contains("当前审批节点"));
            }
            String count = tenant.parserSingle("SELECT COUNT(*) FROM dcc_controlled_file WHERE deleted=0 AND "
                    + predicate, null);
            assertTrue(count.contains("tenant_id = 123"));
            assertFalse(count.contains(" LIMIT "));
            return 1L;
        });
        service.pageForActor(context);
        @SuppressWarnings("rawtypes") var page = ArgumentCaptor.forClass(QueryWrapper.class);
        verify(files).selectList(page.capture());
        String rows = tenant.parserSingle("SELECT * FROM dcc_controlled_file WHERE deleted=0 AND "
                + boundSql(page.getValue()), null);
        assertTrue(rows.contains("tenant_id = 123"));
        assertTrue(rows.contains("ORDER BY"));
        assertTrue(rows.contains("LIMIT 0, 20"));
    }

    private static String boundSql(QueryWrapper<?> query) {
        return query.getSqlSegment().replaceAll("#\\{[^}]+}", "?");
    }
}
