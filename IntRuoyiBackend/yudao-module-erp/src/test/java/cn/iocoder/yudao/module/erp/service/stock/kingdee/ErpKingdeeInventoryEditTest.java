package cn.iocoder.yudao.module.erp.service.stock.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.stock.vo.kingdee.ErpKingdeeInventoryListUpdateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.stock.kingdee.ErpKingdeeInventoryListDO;
import cn.iocoder.yudao.module.erp.dal.mysql.stock.kingdee.ErpKingdeeInventoryListMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.annotation.AnnotationTransactionAttributeSource;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;
import org.springframework.aop.framework.ProxyFactory;

import java.math.BigDecimal;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ErpKingdeeInventoryEditTest {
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

    private ErpKingdeeInventoryListDO row(String source, String quantity) {
        return ErpKingdeeInventoryListDO.builder().id(17L).sourceFormId(source)
                .sourceLineKey("ORG|WH|MAT|LOT").stockOrgNumber("ORG").stockOrgName("组织")
                .warehouseNumber("WH").warehouseName("仓库").materialNumber("MAT").materialName("物料")
                .materialSpecification("原规格").lotNumber("LOT").unitName("个")
                .quantity(new BigDecimal(quantity)).build();
    }

    private ErpKingdeeInventoryListUpdateReqVO edit(ErpKingdeeInventoryListDO original) {
        when(mapper.selectForEdit(17L, 9L, false)).thenReturn(original);
        var req = new ErpKingdeeInventoryListUpdateReqVO();
        req.setId(17L); req.setEditVersion(service.get(17L).getEditVersion());
        req.setMaterialName("新名称"); req.setMaterialSpecification(null);
        req.setWarehouseName("仓库"); req.setStockOrgName("组织"); req.setUnitName(null);
        req.setQuantity(BigDecimal.ZERO);
        return req;
    }

    @Test
    void editSyncedRowLocksOnlySelectedTenantRowAndRecordsActualPersistedValues() {
        assertUpdateAndHistory("STK_Inventory");
    }

    @Test
    void editManualRowUsesSameAuditedWritePath() {
        assertUpdateAndHistory("LOCAL_MANUAL");
    }

    @SuppressWarnings("unchecked")
    private void assertUpdateAndHistory(String source) {
        var original = row(source, "1.250001");
        var req = edit(original);
        var saved = row(source, "0"); saved.setMaterialName("新名称");
        saved.setMaterialSpecification(null); saved.setUnitName(null);
        when(mapper.selectForEdit(17L, 9L, true)).thenReturn(original);
        when(mapper.updateBusinessFields(req, 9L)).thenReturn(1);
        when(mapper.selectForEdit(17L, 9L, false)).thenReturn(saved);
        clearInvocations(mapper);
        service.update(req);
        var order = inOrder(mapper, history);
        order.verify(mapper).selectForEdit(17L, 9L, true);
        order.verify(mapper).updateBusinessFields(req, 9L);
        order.verify(mapper).selectForEdit(17L, 9L, false);
        var before = org.mockito.ArgumentCaptor.forClass(Map.class);
        var after = org.mockito.ArgumentCaptor.forClass(Map.class);
        order.verify(history).record(eq("inventory"), eq("17"), before.capture(), after.capture());
        assertEquals("1.250001", before.getValue().get("quantity"));
        assertEquals("0", after.getValue().get("quantity"));
        assertTrue(after.getValue().containsKey("materialSpecification"));
        assertNull(after.getValue().get("materialSpecification"));
        assertNull(after.getValue().get("unitName"));
        assertFalse(after.getValue().containsKey("updateTime"));
        assertFalse(after.getValue().containsKey("lastSyncTime"));
        assertFalse(after.getValue().containsKey("sourceLineKey"));
        assertEquals("ORG|WH|MAT|LOT", saved.getSourceLineKey());
        assertEquals(source, saved.getSourceFormId());
    }

    @Test
    void staleQuantityOrOtherBusinessInformationRejectsBeforeWrite() {
        var req = edit(row("STK_Inventory", "1"));
        when(mapper.selectForEdit(17L, 9L, true)).thenReturn(row("STK_Inventory", "2"));
        assertThrows(ServiceException.class, () -> service.update(req));
        verify(mapper, never()).updateBusinessFields(any(), any());
        verifyNoInteractions(history);
    }

    @Test
    void missingOrOtherTenantRowRejectsWithoutWriteOrHistory() {
        var req = edit(row("LOCAL_MANUAL", "1"));
        when(mapper.selectForEdit(17L, 9L, true)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.update(req));
        verify(mapper, never()).updateBusinessFields(any(), any());
        verifyNoInteractions(history);
    }

    @Test
    void historyFailurePropagatesAndWriteMethodRequiresRollbackForAllExceptions() throws Exception {
        var original = row("STK_Inventory", "1");
        var req = edit(original);
        when(mapper.selectForEdit(17L, 9L, true)).thenReturn(original);
        when(mapper.updateBusinessFields(req, 9L)).thenReturn(1);
        doThrow(new IllegalStateException("audit failed")).when(history).record(anyString(), anyString(), any(), any());
        var manager = mock(PlatformTransactionManager.class);
        var status = mock(TransactionStatus.class);
        when(manager.getTransaction(any(TransactionDefinition.class))).thenReturn(status);
        var proxy = new ProxyFactory(service);
        proxy.setProxyTargetClass(true);
        proxy.addAdvice(new TransactionInterceptor(manager, new AnnotationTransactionAttributeSource()));
        var transactionalService = (ErpKingdeeInventoryListService) proxy.getProxy();
        assertThrows(IllegalStateException.class, () -> transactionalService.update(req));
        verify(manager).rollback(status);
        verify(manager, never()).commit(any());
        var transaction = ErpKingdeeInventoryListServiceImpl.class
                .getMethod("update", ErpKingdeeInventoryListUpdateReqVO.class).getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[]{Exception.class}, transaction.rollbackFor());
    }

    @Test
    void updateValidationAcceptsZeroAndClearingOptionalValuesButRejectsNegativeAndExcessPrecision() {
        var req = edit(row("LOCAL_MANUAL", "1"));
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            assertTrue(validator.validate(req).isEmpty());
            req.setQuantity(new BigDecimal("-1"));
            assertFalse(validator.validate(req).isEmpty());
            req.setQuantity(new BigDecimal("0.0000001"));
            assertFalse(validator.validate(req).isEmpty());
            req.setQuantity(BigDecimal.ZERO); req.setEditVersion("");
            assertFalse(validator.validate(req).isEmpty());
        }
    }
}
