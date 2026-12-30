package cn.iocoder.yudao.module.erp.service.production.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.*;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.*;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;
import static org.mockito.ArgumentMatchers.*;

@ExtendWith(MockitoExtension.class)
class ErpProductionPickListDeleteServiceTest {
    @Mock private ErpKingdeeProductionPickListMapper productionPickListMapper;
    @Mock private ErpKingdeeProductionPickListItemMapper productionPickListItemMapper;
    @Mock private ErpProductionPickListDeleteReferenceMapper references;
    @InjectMocks private ErpProductionPickListDeleteService service;
    private static final Long ID = 2137813626280419329L;
    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(12L);
        var metadata = new MapperBuilderAssistant(new MybatisConfiguration(), "pick-delete-test");
        TableInfoHelper.initTableInfo(metadata, ErpKingdeeProductionPickListDO.class);
        TableInfoHelper.initTableInfo(metadata, ErpKingdeeProductionPickListItemDO.class);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void deletionSeparatesVersionsOfTheSameDocumentNumber() {
        existing();
        when(productionPickListItemMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(productionPickListMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        service.delete(ID);
        var lineWrite = ArgumentCaptor.forClass(Wrapper.class);
        var headerWrite = ArgumentCaptor.forClass(Wrapper.class);
        verify(productionPickListItemMapper).update(isNull(), lineWrite.capture());
        verify(productionPickListMapper).update(isNull(), headerWrite.capture());
        assertTrue(lineWrite.getValue().getSqlSet().contains("source_line_key = CONCAT('DELETED:', id)"));
        assertTrue(headerWrite.getValue().getSqlSet().contains("source_form_id = CONCAT(source_form_id, ':D:', id)"));
        assertTrue(lineWrite.getValue().getSqlSet().contains("deleted"));
        assertTrue(headerWrite.getValue().getSqlSet().contains("deleted"));
    }
    private void existing() { existing(null); }
    private void existing(String orderNo) {
        // Mockito 对 Long 默认返回 0L，未命中 SQL 的实际语义是 null。
        lenient().when(references.lockBindingReference(12L, ID)).thenReturn(null);
        lenient().when(references.lockBindingItemReference(12L, ID)).thenReturn(null);
        lenient().when(references.lockBatchOriginReference(12L, ID)).thenReturn(null);
        when(references.selectItemIds(12L, ID)).thenReturn(List.of(ID + 1));
        var header = new ErpKingdeeProductionPickListDO(); header.setId(ID); header.setTenantId(12L);
        when(productionPickListMapper.selectOne(any(Wrapper.class))).thenReturn(header);
        var item = new ErpKingdeeProductionPickListItemDO(); item.setId(ID + 1); item.setTenantId(12L); item.setProductionPickListId(ID);
        item.setProductionOrderNo(orderNo);
        when(productionPickListItemMapper.selectList(any(Wrapper.class))).thenReturn(List.of(item));
    }
    @Test void locksAndSoftDeletesAllOwnedRowsWithLongId() {
        existing();
        when(productionPickListItemMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(productionPickListMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        service.delete(ID);
        var headerLock = ArgumentCaptor.forClass(Wrapper.class);
        verify(productionPickListMapper).selectOne(headerLock.capture());
        assertTrue(headerLock.getValue().getSqlSegment().contains("FOR UPDATE"));
        var itemLock = ArgumentCaptor.forClass(Wrapper.class);
        verify(productionPickListItemMapper).selectList(itemLock.capture());
        assertTrue(itemLock.getValue().getSqlSegment().contains("FOR UPDATE"));
        verify(references).lockBindingReference(12L, ID);
        verify(productionPickListItemMapper).update(isNull(), any(Wrapper.class));
        verify(productionPickListMapper).update(isNull(), any(Wrapper.class));
        verify(productionPickListMapper, never()).hardDeleteById(anyLong());
        verify(productionPickListItemMapper, never()).deleteByProductionPickListId(anyLong());
    }
    @Test void locksActiveOrdersBeforeWorkOrdersAndDocument() {
        existing("MO-1");
        when(references.selectOrderNumbers(12L, ID)).thenReturn(List.of("MO-1"));
        when(references.selectWorkOrderIds(12L, "MO-1")).thenReturn(List.of(20L));
        when(references.selectActiveOrderIds(12L, 20L)).thenReturn(List.of(31L, 30L));
        when(references.lockActiveOrder(eq(12L), anyLong())).thenAnswer(call -> call.getArgument(1));
        when(references.lockWorkOrder(12L, 20L)).thenReturn(20L);
        when(productionPickListItemMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(productionPickListMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        service.delete(ID);
        var order = inOrder(references, productionPickListMapper, productionPickListItemMapper);
        order.verify(references).lockActiveOrder(12L, 30L);
        order.verify(references).lockActiveOrder(12L, 31L);
        order.verify(references).lockWorkOrder(12L, 20L);
        order.verify(productionPickListMapper).selectOne(any(Wrapper.class));
        order.verify(productionPickListItemMapper).selectList(any(Wrapper.class));
        order.verify(references).lockBindingReference(12L, ID);
    }
    @Test void changedItemSetStopsDeletion() {
        existing();
        when(references.selectItemIds(12L, ID)).thenReturn(List.of(ID + 2));
        assertThrows(ServiceException.class, () -> service.delete(ID));
        verify(productionPickListItemMapper, never()).update(isNull(), any(Wrapper.class));
        verify(productionPickListMapper, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void changedOrderSetStopsDeletion() {
        existing();
        when(references.selectOrderNumbers(12L, ID)).thenReturn(List.of("MO-CHANGED"));
        assertThrows(ServiceException.class, () -> service.delete(ID));
        verify(productionPickListItemMapper, never()).update(isNull(), any(Wrapper.class));
        verify(productionPickListMapper, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void referencesBlockDeletion() {
        existing(); when(references.lockBindingReference(12L, ID)).thenReturn(99L);
        assertThrows(ServiceException.class, () -> service.delete(ID));
        verify(productionPickListMapper, never()).update(isNull(), any(Wrapper.class));
        verify(productionPickListItemMapper, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void absentAndForeignTenantCannotDelete() {
        assertThrows(ServiceException.class, () -> service.delete(ID));
        var header = new ErpKingdeeProductionPickListDO(); header.setTenantId(13L);
        when(productionPickListMapper.selectOne(any(Wrapper.class))).thenReturn(header);
        assertThrows(ServiceException.class, () -> service.delete(ID));
        verifyNoInteractions(productionPickListItemMapper);
        verify(productionPickListMapper, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void partialDetailFailureStopsHeaderDeleteAndDeclaresRollback() throws Exception {
        existing(); when(productionPickListItemMapper.update(isNull(), any(Wrapper.class))).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> service.delete(ID));
        verify(productionPickListMapper, never()).update(isNull(), any(Wrapper.class));
        var tx = ErpProductionPickListDeleteService.class.getMethod("delete", Long.class).getAnnotation(Transactional.class);
        assertTrue(Arrays.asList(tx.rollbackFor()).contains(Exception.class));
        var endpoint = cn.iocoder.yudao.module.erp.controller.admin.production.ErpProductionPickListController.class.getMethod("delete", Long.class);
        assertEquals("@ss.hasPermission('erp:data-pick:operate')", endpoint.getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class).value());
    }
}
