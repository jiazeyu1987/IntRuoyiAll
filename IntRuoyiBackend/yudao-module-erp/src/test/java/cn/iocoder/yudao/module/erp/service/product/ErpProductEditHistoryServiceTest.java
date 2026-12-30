package cn.iocoder.yudao.module.erp.service.product;

import cn.iocoder.yudao.module.erp.controller.admin.product.vo.product.ProductSaveReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductCategoryDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.product.ErpProductUnitDO;
import cn.iocoder.yudao.module.erp.dal.mysql.product.ErpProductMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ErpProductEditHistoryServiceTest {
    @Mock private ErpProductMapper productMapper;
    @Mock private ErpProductCategoryService productCategoryService;
    @Mock private ErpProductUnitService productUnitService;
    @Mock private DataSyncEditHistoryService historyService;
    @InjectMocks private ErpProductServiceImpl service;

    @Test
    void locksUpdatesOnlySelectedRowAndRecordsActualPersistedBusinessFields() {
        ErpProductDO before = ErpProductDO.builder().id(7L).name("原物料").barCode("SYNC-7")
                .categoryId(2L).unitId(3L).status(0).remark("待清空").build();
        ErpProductDO after = ErpProductDO.builder().id(7L).name("数据库实际值").barCode("SYNC-7")
                .categoryId(2L).unitId(3L).status(0).remark(null).build();
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(before, after);
        validReferences();
        when(productMapper.updateBusinessFields(any())).thenReturn(1);

        service.updateProduct(request());

        ArgumentCaptor<ErpProductDO> update = ArgumentCaptor.forClass(ErpProductDO.class);
        var order = inOrder(productMapper, historyService);
        order.verify(productMapper).selectByIdForUpdate(7L);
        order.verify(productMapper).updateBusinessFields(update.capture());
        order.verify(productMapper).selectByIdForUpdate(7L);
        order.verify(historyService).record(eq("product"), eq("7"), argThat(value -> {
            Map<?, ?> snapshot = (Map<?, ?>) value;
            return "原物料".equals(snapshot.get("name")) && "待清空".equals(snapshot.get("remark"));
        }), argThat(value -> {
            Map<?, ?> snapshot = (Map<?, ?>) value;
            return "数据库实际值".equals(snapshot.get("name")) && snapshot.containsKey("remark")
                    && snapshot.get("remark") == null && !snapshot.containsKey("id")
                    && !snapshot.containsKey("createTime") && !snapshot.containsKey("creator");
        }));
        assertEquals(7L, update.getValue().getId());
        assertEquals("新物料", update.getValue().getName());
        assertNull(update.getValue().getRemark());
        verify(productMapper, never()).updateById(any(ErpProductDO.class));
    }

    @Test
    void missingOrOtherTenantRowCannotBeUpdated() {
        assertThrows(RuntimeException.class, () -> service.updateProduct(request()));
        verify(productMapper, never()).updateBusinessFields(any());
        verifyNoInteractions(historyService, productCategoryService, productUnitService);
    }

    @Test
    void rejectsMissingIdBeforeReadingOrWriting() {
        ProductSaveReqVO request = request();
        request.setId(null);
        assertThrows(RuntimeException.class, () -> service.updateProduct(request));
        verifyNoInteractions(productMapper, historyService);
    }

    @Test
    void rejectsInvalidCategoryBeforeWriting() {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        assertThrows(RuntimeException.class, () -> service.updateProduct(request()));
        verify(productMapper, never()).updateBusinessFields(any());
        verifyNoInteractions(historyService);
    }

    @Test
    void rejectsInvalidUnitBeforeWriting() {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        when(productCategoryService.getProductCategory(2L)).thenReturn(new ErpProductCategoryDO());
        assertThrows(RuntimeException.class, () -> service.updateProduct(request()));
        verify(productMapper, never()).updateBusinessFields(any());
        verifyNoInteractions(historyService);
    }

    @Test
    void rejectsInvalidStatusBeforeWriting() {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        validReferences();
        ProductSaveReqVO request = request();
        request.setStatus(2);
        assertThrows(RuntimeException.class, () -> service.updateProduct(request));
        verify(productMapper, never()).updateBusinessFields(any());
        verifyNoInteractions(historyService);
    }

    @Test
    void failedUpdateNeverRecordsSuccess() {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        validReferences();
        assertThrows(RuntimeException.class, () -> service.updateProduct(request()));
        verifyNoInteractions(historyService);
    }

    @Test
    void historyFailurePropagatesAndTransactionDeclaresRollbackForEveryException() throws Exception {
        when(productMapper.selectByIdForUpdate(7L)).thenReturn(ErpProductDO.builder().id(7L).build());
        validReferences();
        when(productMapper.updateBusinessFields(any())).thenReturn(1);
        IllegalStateException failure = new IllegalStateException("history unavailable");
        doThrow(failure).when(historyService).record(eq("product"), eq("7"), any(), any());
        assertSame(failure, assertThrows(IllegalStateException.class, () -> service.updateProduct(request())));
        Transactional transaction = ErpProductServiceImpl.class
                .getMethod("updateProduct", ProductSaveReqVO.class).getAnnotation(Transactional.class);
        assertNotNull(transaction);
        assertArrayEquals(new Class<?>[]{Exception.class}, transaction.rollbackFor());
    }

    private void validReferences() {
        when(productCategoryService.getProductCategory(2L)).thenReturn(new ErpProductCategoryDO());
        when(productUnitService.getProductUnit(3L)).thenReturn(new ErpProductUnitDO());
    }

    @Test
    void localCreateMarksSourceAndRejectsDuplicateCodeBeforeInsert() {
        var request = request();
        request.setId(null);
        request.setBarCode(" LOCAL-001 ");
        service.createProduct(request);
        var saved = ArgumentCaptor.forClass(ErpProductDO.class);
        verify(productMapper).insert(saved.capture());
        assertEquals("LOCAL-001", saved.getValue().getBarCode());
        assertEquals(Boolean.TRUE, saved.getValue().getManualCreated());
        when(productMapper.selectByBarCode("LOCAL-001")).thenReturn(saved.getValue());
        assertThrows(cn.iocoder.yudao.framework.common.exception.ServiceException.class,
                () -> service.createProduct(request));
        verify(productMapper, times(1)).insert(any(ErpProductDO.class));
    }

    private ProductSaveReqVO request() {
        ProductSaveReqVO request = new ProductSaveReqVO();
        request.setId(7L);
        request.setName("新物料");
        request.setBarCode("SYNC-7");
        request.setCategoryId(2L);
        request.setUnitId(3L);
        request.setStatus(0);
        request.setRemark(null);
        return request;
    }
}
