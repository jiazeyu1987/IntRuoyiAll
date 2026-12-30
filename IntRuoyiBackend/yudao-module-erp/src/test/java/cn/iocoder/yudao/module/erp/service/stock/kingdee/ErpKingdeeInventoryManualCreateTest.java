package cn.iocoder.yudao.module.erp.service.stock.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListCreateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.kingdee.ErpKingdeeInventoryListDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee.ErpKingdeeInventoryListMapper;
import cn.iocoder.yudao.module.erp.service.purchase.sync.ErpKingdeeInventoryRow;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncDataException;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncItemExecutor;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ErpKingdeeInventoryManualCreateTest {
    private final ErpKingdeeInventoryListMapper mapper = mock(ErpKingdeeInventoryListMapper.class);
    private final ErpKingdeeInventoryListServiceImpl service = new ErpKingdeeInventoryListServiceImpl();

    private ErpKingdeeInventoryListCreateReqVO request() {
        ReflectionTestUtils.setField(service, "inventoryListMapper", mapper);
        var req = new ErpKingdeeInventoryListCreateReqVO();
        req.setStockOrgNumber("ORG"); req.setStockOrgName("组织");
        req.setWarehouseNumber("WH"); req.setWarehouseName("仓库");
        req.setMaterialNumber("MAT"); req.setMaterialName("物料");
        req.setLotNumber("LOT"); req.setUnitName("个"); req.setQuantity(new BigDecimal("1.250001"));
        return req;
    }

    @Test
    void createPersistsExactQuantityWithExplicitLocalSourceAndNoErpTimestamps() {
        var req = request();
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenAnswer(invocation -> {
            invocation.<ErpKingdeeInventoryListDO>getArgument(0).setId(17L); return 1;
        });
        assertEquals(17L, service.create(req));
        var record = ArgumentCaptor.forClass(ErpKingdeeInventoryListDO.class);
        verify(mapper).insert(record.capture());
        assertEquals("ORG|WH|MAT|LOT", record.getValue().getSourceLineKey());
        assertEquals("LOCAL_MANUAL", record.getValue().getSourceFormId());
        assertEquals(req.getQuantity(), record.getValue().getQuantity());
        assertNull(record.getValue().getSourceModifyTime());
        assertNull(record.getValue().getLastSyncTime());
        assertNull(record.getValue().getRawPayload());
    }

    @Test
    void rejectExistingAndConcurrentDuplicateWithoutUpdatingSyncedInventory() {
        var req = request();
        when(mapper.selectBySourceLine("ORG|WH|MAT|LOT")).thenReturn(new ErpKingdeeInventoryListDO());
        assertThrows(ServiceException.class, () -> service.create(req));
        verify(mapper, never()).insert(any(ErpKingdeeInventoryListDO.class));
        reset(mapper);
        when(mapper.insert(any(ErpKingdeeInventoryListDO.class))).thenThrow(new DuplicateKeyException("duplicate"));
        assertThrows(ServiceException.class, () -> service.create(req));
        verify(mapper, never()).updateById(any(ErpKingdeeInventoryListDO.class));
    }

    @Test
    void rejectInvalidQuantityBlankRequiredFieldsAndAmbiguousIdentity() {
        var req = request();
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(req).isEmpty());
            req.setQuantity(BigDecimal.ZERO);
            assertFalse(validator.validate(req).isEmpty());
            req.setQuantity(new BigDecimal("0.0000001"));
            assertFalse(validator.validate(req).isEmpty());
            req.setQuantity(BigDecimal.ONE); req.setWarehouseName(" ");
            assertFalse(validator.validate(req).isEmpty());
            req.setWarehouseName("仓库"); req.setMaterialNumber("A|B");
            assertFalse(validator.validate(req).isEmpty());
        }
    }

    @Test
    void syncRejectsManualConflictBeforeAnyUpdateEvenWhenSkippingExisting() {
        request();
        var row = new ErpKingdeeInventoryRow(); row.setQuantity(BigDecimal.TEN);
        var manual = ErpKingdeeInventoryListDO.builder().id(17L).sourceFormId("LOCAL_MANUAL").build();
        assertThrows(ErpKingdeeSyncDataException.class, () -> ReflectionTestUtils.invokeMethod(
                service, "upsert", row, LocalDateTime.now(), false, manual));
        assertThrows(ErpKingdeeSyncDataException.class, () -> ReflectionTestUtils.invokeMethod(
                service, "upsert", row, LocalDateTime.now(), true, manual));
        verifyNoInteractions(mapper);
    }

    @Test
    void fullSyncCleanupClearsOnlyMissingErpRowsAndPreservesManualQuantity() {
        request();
        var executor = mock(ErpKingdeeSyncItemExecutor.class);
        ReflectionTestUtils.setField(service, "itemExecutor", executor);
        when(executor.execute(anyString(), anyString(), anyString(), any(), any())).thenAnswer(invocation ->
                new ErpKingdeeSyncItemExecutor.ItemResult<>(true, invocation.<Supplier<?>>getArgument(3).get()));
        var manual = ErpKingdeeInventoryListDO.builder().id(17L).sourceFormId("LOCAL_MANUAL")
                .sourceLineKey("M").quantity(new BigDecimal("1.250001")).build();
        var synced = ErpKingdeeInventoryListDO.builder().id(18L).sourceFormId("STK_Inventory")
                .sourceLineKey("S").quantity(BigDecimal.TEN).build();
        when(mapper.selectList()).thenReturn(List.of(manual, synced));
        when(mapper.updateById(any(ErpKingdeeInventoryListDO.class))).thenReturn(1);
        ReflectionTestUtils.invokeMethod(service, "syncGrouped", List.of(), false, true);
        var update = ArgumentCaptor.forClass(ErpKingdeeInventoryListDO.class);
        verify(mapper).updateById(update.capture());
        assertEquals(18L, update.getValue().getId());
        assertEquals(BigDecimal.ZERO, update.getValue().getQuantity());
        assertEquals(new BigDecimal("1.250001"), manual.getQuantity());
    }
}
