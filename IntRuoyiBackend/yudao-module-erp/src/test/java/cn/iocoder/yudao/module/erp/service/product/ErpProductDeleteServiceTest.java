package cn.iocoder.yudao.module.erp.service.product;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ErpProductDeleteServiceTest {
    @Mock private ErpProductMapper productMapper;
    @Mock private DataSyncEditHistoryService historyService;
    @InjectMocks private ErpProductServiceImpl service;

    @BeforeEach void setTenant() { TenantContextHolder.setTenantId(123L); }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Test
    void deletesOnlyLockedTargetWithoutDeletingHistory() {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        when(productMapper.deleteSelectedProduct(7L)).thenReturn(1);
        service.deleteProduct(7L);
        var order = inOrder(productMapper);
        order.verify(productMapper).selectByIdForUpdate(7L);
        order.verify(productMapper).hasBusinessReferences(7L, 123L);
        order.verify(productMapper).deleteSelectedProduct(7L);
        verifyNoMoreInteractions(productMapper);
        verifyNoInteractions(historyService);
    }

    @Test
    void missingIdDoesNotReadOrDelete() {
        assertThrows(RuntimeException.class, () -> service.deleteProduct(null));
        verifyNoInteractions(productMapper, historyService);
    }

    @Test
    void missingOrOtherTenantRowDoesNotDelete() {
        assertThrows(RuntimeException.class, () -> service.deleteProduct(7L));
        verify(productMapper).selectByIdForUpdate(7L);
        verifyNoMoreInteractions(productMapper);
        verifyNoInteractions(historyService);
    }

    @Test
    void rejectsReferencedProductWithoutDeletingOrRemovingHistory() {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        when(productMapper.hasBusinessReferences(7L, 123L)).thenReturn(true);
        RuntimeException error = assertThrows(RuntimeException.class, () -> service.deleteProduct(7L));
        assertTrue(error.getMessage().contains("不能删除"));
        verify(productMapper, never()).deleteSelectedProduct(anyLong());
        verifyNoInteractions(historyService);
    }

    @Test
    void failedDeleteDoesNotReturnSuccess() {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        assertThrows(RuntimeException.class, () -> service.deleteProduct(7L));
        verifyNoInteractions(historyService);
    }

    @Test
    void referenceCheckFailurePropagatesWithoutDelete() {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        IllegalStateException failure = new IllegalStateException("reference check unavailable");
        when(productMapper.hasBusinessReferences(7L, 123L)).thenThrow(failure);
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.deleteProduct(7L)));
        verify(productMapper, never()).deleteSelectedProduct(anyLong());
    }

    @Test
    void deletionTransactionRollsBackEveryException() throws Exception {
        Transactional transaction = ErpProductServiceImpl.class.getMethod("deleteProduct", Long.class)
                .getAnnotation(Transactional.class);
        assertNotNull(transaction);
        assertArrayEquals(new Class<?>[]{Exception.class}, transaction.rollbackFor());
    }
}
