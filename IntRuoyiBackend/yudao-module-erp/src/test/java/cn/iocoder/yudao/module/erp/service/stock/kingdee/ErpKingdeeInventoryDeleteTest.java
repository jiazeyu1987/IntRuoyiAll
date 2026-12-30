package cn.iocoder.yudao.module.erp.service.stock.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.stock.ErpKingdeeInventoryListController;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.kingdee.ErpKingdeeInventoryListDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee.ErpKingdeeInventoryListMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.aop.framework.ProxyFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.interceptor.TransactionInterceptor;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ErpKingdeeInventoryDeleteTest {
    private final ErpKingdeeInventoryListMapper mapper = mock(ErpKingdeeInventoryListMapper.class);
    private final DataSyncEditHistoryService history = mock(DataSyncEditHistoryService.class);
    private final ErpKingdeeInventoryListServiceImpl service = new ErpKingdeeInventoryListServiceImpl();

    @BeforeEach
    void setup() {
        TenantContextHolder.setTenantId(9L);
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        ReflectionTestUtils.setField(service, "historyService", history);
    }

    @AfterEach
    void cleanup() { TenantContextHolder.clear(); }

    @Test
    void manualAndSyncedRowsDeleteOnlySelectedTenantRowAndLeaveHistoryUntouched() {
        for (String source : new String[]{"LOCAL_MANUAL", "STK_Inventory"}) {
            reset(mapper, history);
            var row = ErpKingdeeInventoryListDO.builder().id(17L).sourceFormId(source).build();
            when(mapper.selectForEdit(17L, 9L, true)).thenReturn(row);
            when(mapper.deleteSelected(17L, 9L)).thenReturn(1);
            service.delete(17L);
            var order = inOrder(mapper);
            order.verify(mapper).selectForEdit(17L, 9L, true);
            order.verify(mapper).deleteSelected(17L, 9L);
            verifyNoMoreInteractions(mapper);
            verifyNoInteractions(history);
        }
    }

    @Test
    void missingDeletedOrOtherTenantRowRejectsBeforeDelete() {
        when(mapper.selectForEdit(17L, 9L, true)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.delete(17L));
        verify(mapper, never()).deleteSelected(any(), any());
        verifyNoInteractions(history);
    }

    @Test
    void missingTenantRejectsWithoutMapperAccess() {
        TenantContextHolder.clear();
        assertThrows(RuntimeException.class, () -> service.delete(17L));
        verifyNoInteractions(mapper, history);
    }

    @Test
    void deleteUsesTransactionAndZeroAffectedRowsRollBack() throws Exception {
        var row = ErpKingdeeInventoryListDO.builder().id(17L).build();
        when(mapper.selectForEdit(17L, 9L, true)).thenReturn(row);
        when(mapper.deleteSelected(17L, 9L)).thenReturn(0);
        var manager = mock(PlatformTransactionManager.class);
        var status = mock(TransactionStatus.class);
        when(manager.getTransaction(any(TransactionDefinition.class))).thenReturn(status);
        var factory = new ProxyFactory(service);
        factory.setProxyTargetClass(true);
        factory.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        var proxy = (ErpKingdeeInventoryListService) factory.getProxy();
        assertThrows(IllegalStateException.class, () -> proxy.delete(17L));
        verify(manager).rollback(status);
        verify(manager, never()).commit(any());
        verifyNoInteractions(history);
        var transaction = service.getClass().getMethod("delete", Long.class).getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[]{Exception.class}, transaction.rollbackFor());
    }

    @Test
    void persistenceFailurePropagatesWithoutChangingHistory() {
        when(mapper.selectForEdit(17L, 9L, true))
                .thenReturn(ErpKingdeeInventoryListDO.builder().id(17L).build());
        doThrow(new IllegalStateException("delete failed")).when(mapper).deleteSelected(17L, 9L);
        assertThrows(IllegalStateException.class, () -> service.delete(17L));
        verifyNoInteractions(history);
    }

    @Test
    @SuppressWarnings("unchecked")
    void mapperDeleteReleasesUniqueKeyAndPreservesAllBusinessFieldsWithinTenant() {
        var table = TableInfoHelper.initTableInfo(
                new MapperBuilderAssistant(new MybatisConfiguration(), "inventory-delete"),
                ErpKingdeeInventoryListDO.class);
        assertTrue(table.isWithLogicDelete());
        assertEquals("deleted", table.getLogicDeleteFieldInfo().getColumn());
        var scopedMapper = mock(ErpKingdeeInventoryListMapper.class, CALLS_REAL_METHODS);
        doReturn(1).when(scopedMapper).update(isNull(), any(Wrapper.class));
        assertEquals(1, scopedMapper.deleteSelected(17L, 9L));
        var captor = org.mockito.ArgumentCaptor.forClass(Wrapper.class);
        verify(scopedMapper).update(isNull(), captor.capture());
        var query = (com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper<ErpKingdeeInventoryListDO>) captor.getValue();
        String sqlSet = query.getSqlSet();
        assertTrue(sqlSet.contains("source_line_key="));
        assertTrue(sqlSet.contains("deleted="));
        assertEquals(2, sqlSet.split(",").length);
        assertFalse(sqlSet.contains("stock_org_number"));
        assertFalse(sqlSet.contains("warehouse_number"));
        assertFalse(sqlSet.contains("material_number"));
        assertFalse(sqlSet.contains("lot_number"));
        assertTrue(query.getParamNameValuePairs().containsValue("DELETED:17"));
        assertTrue(query.getParamNameValuePairs().containsValue(Boolean.TRUE));
        assertTrue(query.getSqlSegment().contains("id ="));
        assertTrue(query.getSqlSegment().contains("tenant_id ="));
        assertEquals(4, query.getParamNameValuePairs().size());
        assertTrue(query.getParamNameValuePairs().containsValue(17L));
        assertTrue(query.getParamNameValuePairs().containsValue(9L));
    }

    @Test
    void controllerReusesExistingOperatePermission() throws Exception {
        var method = ErpKingdeeInventoryListController.class.getMethod("delete", Long.class);
        assertEquals("@ss.hasPermission('erp:data-inventory:operate')",
                method.getAnnotation(PreAuthorize.class).value());
    }
}
