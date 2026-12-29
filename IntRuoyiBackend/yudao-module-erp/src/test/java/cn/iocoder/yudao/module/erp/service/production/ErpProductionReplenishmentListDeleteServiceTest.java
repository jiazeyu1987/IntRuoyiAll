package cn.iocoder.yudao.module.erp.service.production;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.production.ErpProductionReplenishmentListController;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.*;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings({"rawtypes", "unchecked"})
class ErpProductionReplenishmentListDeleteServiceTest {
    private static final long ID = 2126986184304096439L;
    @Mock private ErpKingdeeProductionReplenishmentListMapper headers;
    @Mock private ErpKingdeeProductionReplenishmentListItemMapper items;
    @Mock private ErpProductionReplenishmentListDeleteReferenceMapper references;
    @InjectMocks private ErpProductionReplenishmentListDeleteService service;

    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(7L);
        var metadata = new MapperBuilderAssistant(new MybatisConfiguration(), "replenish-delete-test");
        TableInfoHelper.initTableInfo(metadata, ErpKingdeeProductionReplenishmentListDO.class);
        TableInfoHelper.initTableInfo(metadata, ErpKingdeeProductionReplenishmentListItemDO.class);
    }
    @AfterEach void tearDown() { TenantContextHolder.clear(); }

    @Test void deletionSeparatesVersionsOfTheSameDocumentNumber() {
        before(null);
        when(items.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(headers.update(isNull(), any(Wrapper.class))).thenReturn(1);
        service.delete(ID);
        var lineWrite = ArgumentCaptor.forClass(Wrapper.class);
        var headerWrite = ArgumentCaptor.forClass(Wrapper.class);
        verify(items).update(isNull(), lineWrite.capture());
        verify(headers).update(isNull(), headerWrite.capture());
        assertTrue(lineWrite.getValue().getSqlSet().contains("source_line_key = CONCAT('DELETED:', id)"));
        assertTrue(headerWrite.getValue().getSqlSet().contains("source_form_id = CONCAT(source_form_id, ':D:', id)"));
        assertTrue(lineWrite.getValue().getSqlSet().contains("deleted"));
        assertTrue(headerWrite.getValue().getSqlSet().contains("deleted"));
    }
    private ErpKingdeeProductionReplenishmentListDO header() {
        var header = new ErpKingdeeProductionReplenishmentListDO();
        header.setId(ID); header.setTenantId(7L); return header;
    }
    private ErpKingdeeProductionReplenishmentListItemDO line(String orderCode) {
        var line = new ErpKingdeeProductionReplenishmentListItemDO();
        line.setId(ID + 1); line.setTenantId(7L);
        line.setProductionReplenishmentListId(ID); line.setProductionOrderNo(orderCode); return line;
    }
    private void before(String code) {
        when(headers.selectOne(any(Wrapper.class))).thenReturn(header());
        when(items.selectList(any(Wrapper.class))).thenReturn(List.of(line(code)));
    }
    @Test void deletesOnlyCurrentTenantHeaderAndDetailsWithLongIdAndLocks() {
        before(null);
        when(items.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(headers.update(isNull(), any(Wrapper.class))).thenReturn(1);
        service.delete(ID);
        var sequence = inOrder(headers, items);
        sequence.verify(headers).selectOne(any(Wrapper.class));
        sequence.verify(items).selectList(any(Wrapper.class));
        sequence.verify(headers).selectOne(any(Wrapper.class));
        sequence.verify(items).selectList(any(Wrapper.class));
        sequence.verify(items).update(isNull(), any(Wrapper.class));
        sequence.verify(headers).update(isNull(), any(Wrapper.class));
        var captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(headers, times(2)).selectOne(captor.capture());
        assertTrue(captor.getAllValues().get(1).getSqlSegment().contains("FOR UPDATE"));
        assertTrue(((com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper) captor.getValue()).getParamNameValuePairs().containsValue(ID));
        verifyNoInteractions(references);
        verify(headers, never()).hardDeleteById(anyLong());
    }
    @Test void refusesMissingOrForeignTenantWithoutWrites() {
        var foreign = header(); foreign.setTenantId(8L);
        when(headers.selectOne(any(Wrapper.class))).thenReturn(foreign);
        assertThrows(ServiceException.class, () -> service.delete(ID));
        verifyNoInteractions(items, references);
        verify(headers, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void locksProductionOrderBeforeSourceRows() {
        before("MO-001");
        when(references.lockActiveOrders(7L, List.of("MO-001"))).thenReturn(List.of(99L));
        when(items.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(headers.update(isNull(), any(Wrapper.class))).thenReturn(1);
        service.delete(ID);
        var sequence = inOrder(headers, items, references);
        sequence.verify(headers).selectOne(any(Wrapper.class));
        sequence.verify(items).selectList(any(Wrapper.class));
        sequence.verify(references).lockActiveOrders(7L, List.of("MO-001"));
        sequence.verify(headers).selectOne(any(Wrapper.class));
        sequence.verify(items).selectList(any(Wrapper.class));
        sequence.verify(references).countSignedBindings(7L, 99L, List.of(ID + 1));
        sequence.verify(references).countCompletionSources(7L, 99L, ID);
        sequence.verify(items).update(isNull(), any(Wrapper.class));
        sequence.verify(headers).update(isNull(), any(Wrapper.class));
    }
    @Test void referenceMapperLocksActiveOrdersThenWorkOrdersInStableIdOrder() {
        doCallRealMethod().when(references).lockActiveOrders(7L, List.of("MO-001"));
        when(references.selectWorkOrderIds(7L, List.of("MO-001"))).thenReturn(List.of(20L, 10L));
        when(references.selectActiveOrderIds(7L, List.of(20L, 10L))).thenReturn(List.of(90L, 80L));
        when(references.lockActiveOrder(7L, 80L)).thenReturn(80L);
        when(references.lockActiveOrder(7L, 90L)).thenReturn(90L);
        when(references.lockWorkOrder(7L, 10L)).thenReturn(10L);
        when(references.lockWorkOrder(7L, 20L)).thenReturn(20L);
        assertEquals(List.of(90L, 80L), references.lockActiveOrders(7L, List.of("MO-001")));
        var sequence = inOrder(references);
        sequence.verify(references).selectWorkOrderIds(7L, List.of("MO-001"));
        sequence.verify(references).selectActiveOrderIds(7L, List.of(20L, 10L));
        sequence.verify(references).lockActiveOrder(7L, 80L);
        sequence.verify(references).lockActiveOrder(7L, 90L);
        sequence.verify(references).lockWorkOrder(7L, 10L);
        sequence.verify(references).lockWorkOrder(7L, 20L);
    }
    @Test void refusesChangedSourceAfterLocking() {
        when(headers.selectOne(any(Wrapper.class))).thenReturn(header());
        when(items.selectList(any(Wrapper.class))).thenReturn(List.of(line(null)), List.of(line("MO-NEW")));
        assertThrows(ServiceException.class, () -> service.delete(ID));
        verify(items, never()).update(isNull(), any(Wrapper.class));
        verify(headers, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void refusesSignedBindingBeforeDeleting() {
        before("MO-001");
        when(references.lockActiveOrders(7L, List.of("MO-001"))).thenReturn(List.of(99L));
        when(references.countSignedBindings(7L, 99L, List.of(ID + 1))).thenReturn(1L);
        assertThrows(ServiceException.class, () -> service.delete(ID));
        verify(items, never()).update(isNull(), any(Wrapper.class));
        verify(headers, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void refusesCompletionSourceBeforeDeleting() {
        before("MO-001");
        when(references.lockActiveOrders(7L, List.of("MO-001"))).thenReturn(List.of(99L));
        when(references.countCompletionSources(7L, 99L, ID)).thenReturn(1L);
        assertThrows(ServiceException.class, () -> service.delete(ID));
        verify(items, never()).update(isNull(), any(Wrapper.class));
        verify(headers, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void detailDeleteFailurePropagatesAndDeclaresRollback() throws Exception {
        before(null);
        when(items.update(isNull(), any(Wrapper.class))).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> service.delete(ID));
        verify(headers, never()).update(isNull(), any(Wrapper.class));
        assertArrayEquals(new Class<?>[]{Exception.class}, service.getClass().getMethod("delete", Long.class)
                .getAnnotation(Transactional.class).rollbackFor());
    }
    @Test void invalidIdOrMissingTenantFailsBeforeDatabase() {
        assertThrows(ServiceException.class, () -> service.delete(null));
        TenantContextHolder.clear();
        assertThrows(RuntimeException.class, () -> service.delete(ID));
        verifyNoInteractions(headers, items, references);
    }
    @Test void deleteEndpointRequiresOperationPermission() throws Exception {
        var method = ErpProductionReplenishmentListController.class.getMethod("delete", Long.class);
        assertEquals("@ss.hasPermission('erp:data-replenishment:operate')", method.getAnnotation(PreAuthorize.class).value());
    }
}
