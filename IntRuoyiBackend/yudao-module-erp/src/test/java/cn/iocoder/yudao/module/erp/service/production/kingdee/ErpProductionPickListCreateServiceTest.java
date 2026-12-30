package cn.iocoder.yudao.module.erp.service.production.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.springframework.dao.DuplicateKeyException;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentCreateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ErpProductionPickListCreateServiceTest {
    @Mock private ErpKingdeeProductionPickListMapper productionPickListMapper;
    @Mock private ErpKingdeeProductionPickListItemMapper productionPickListItemMapper;
    @InjectMocks private ErpProductionPickListCreateService service;
    @BeforeEach void tenant() { TenantContextHolder.setTenantId(12L); }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    private ErpProductionMaterialDocumentCreateReqVO request() {
        var req = new ErpProductionMaterialDocumentCreateReqVO();
        req.setSourceBillNo(" LOCAL-PICK-1 ");
        req.setBillDate(LocalDateTime.of(2026, 12, 29, 9, 0));
        var line = new ErpProductionMaterialDocumentCreateReqVO.Item();
        line.setMaterialNumber("MAT-1");
        line.setMaterialName("物料1");
        line.setUnitName("个");
        line.setRequestedQuantity(BigDecimal.ONE);
        line.setActualQuantity(BigDecimal.ZERO);
        req.setItems(List.of(line));
        return req;
    }

    @Test void createsLocalHeaderAndLinkedItemsWithoutSyncIdentity() {
        when(productionPickListMapper.insert(any(ErpKingdeeProductionPickListDO.class))).thenAnswer(call -> {
            call.<ErpKingdeeProductionPickListDO>getArgument(0).setId(23L);
            return 1;
        });
        when(productionPickListItemMapper.insert(any(ErpKingdeeProductionPickListItemDO.class))).thenReturn(1);
        assertEquals(23L, service.create(request()));
        var header = ArgumentCaptor.forClass(ErpKingdeeProductionPickListDO.class);
        verify(productionPickListMapper).insert(header.capture());
        assertEquals("LOCAL_MANUAL", header.getValue().getSourceFormId());
        assertEquals("LOCAL-PICK-1", header.getValue().getSourceBillNo());
        assertEquals("A", header.getValue().getDocumentStatus());
        assertEquals(12L, header.getValue().getTenantId());
        assertNotNull(header.getValue().getSourceFid());
        assertNull(header.getValue().getLastSyncTime());
        assertNull(header.getValue().getSourceModifyTime());
        var line = ArgumentCaptor.forClass(ErpKingdeeProductionPickListItemDO.class);
        verify(productionPickListItemMapper).insert(line.capture());
        assertEquals(23L, line.getValue().getProductionPickListId());
        assertEquals("LOCAL_MANUAL", line.getValue().getSourceFormId());
        assertEquals(header.getValue().getSourceFid(), line.getValue().getSourceFid());
        assertEquals(12L, line.getValue().getTenantId());
        assertNull(line.getValue().getLastSyncTime());
        verify(productionPickListMapper, never()).updateById(any(ErpKingdeeProductionPickListDO.class));
    }

    @Test void requestCannotSupplySourceIdentityAndCreateRequiresOperatePermission() throws Exception {
        var forbidden = List.of("id", "sourceFormId", "sourceFid", "sourceEntryId", "sourceLineKey", "documentStatus", "lastSyncTime", "sourceModifyTime");
        for (var field : ErpProductionMaterialDocumentCreateReqVO.class.getDeclaredFields()) {
            assertFalse(forbidden.contains(field.getName()));
        }
        for (var field : ErpProductionMaterialDocumentCreateReqVO.Item.class.getDeclaredFields()) {
            assertFalse(forbidden.contains(field.getName()));
        }
        var endpoint = cn.iocoder.yudao.module.erp.controller.admin.production.ErpProductionPickListController.class
                .getMethod("create", ErpProductionMaterialDocumentCreateReqVO.class);
        assertEquals("@ss.hasPermission('erp:data-pick:operate')", endpoint.getAnnotation(
                org.springframework.security.access.prepost.PreAuthorize.class).value());
    }

    @Test void rejectsExistingBillWithoutWriting() {
        when(productionPickListMapper.selectCount(any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), eq("LOCAL-PICK-1"))).thenReturn(1L);
        assertThrows(ServiceException.class, () -> service.create(request()));
        verify(productionPickListMapper, never()).insert(any(ErpKingdeeProductionPickListDO.class));
        verifyNoInteractions(productionPickListItemMapper);
    }

    @Test void rejectsInvalidItemsBeforePersistence() {
        var req = request();
        req.getItems().get(0).setRequestedQuantity(BigDecimal.ZERO);
        assertThrows(ConstraintViolationException.class, () -> service.create(req));
        var nullItemRequest = request();
        nullItemRequest.setItems(Arrays.asList((ErpProductionMaterialDocumentCreateReqVO.Item) null));
        assertThrows(ConstraintViolationException.class, () -> service.create(nullItemRequest));
        verifyNoInteractions(productionPickListMapper, productionPickListItemMapper);
    }

    @Test void detailFailureIsSurfacedAndMethodDeclaresRollback() throws Exception {
        when(productionPickListMapper.insert(any(ErpKingdeeProductionPickListDO.class))).thenAnswer(call -> {
            call.<ErpKingdeeProductionPickListDO>getArgument(0).setId(23L);
            return 1;
        });
        when(productionPickListItemMapper.insert(any(ErpKingdeeProductionPickListItemDO.class))).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> service.create(request()));
        var tx = ErpProductionPickListCreateService.class.getMethod("create", ErpProductionMaterialDocumentCreateReqVO.class).getAnnotation(Transactional.class);
        assertNotNull(tx);
        assertTrue(Arrays.asList(tx.rollbackFor()).contains(Exception.class));
    }

    @Test void concurrentDuplicateReportsBillConflictWithoutWritingLines() {
        when(productionPickListMapper.insert(any(ErpKingdeeProductionPickListDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));
        var failure = assertThrows(ServiceException.class, () -> service.create(request()));
        assertTrue(failure.getMessage().contains("单号已存在"));
        verifyNoInteractions(productionPickListItemMapper);
    }
}
