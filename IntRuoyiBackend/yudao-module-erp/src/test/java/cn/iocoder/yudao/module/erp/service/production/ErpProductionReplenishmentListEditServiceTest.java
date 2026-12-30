package cn.iocoder.yudao.module.erp.service.production;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.production.ErpProductionReplenishmentListController;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentUpdateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import jakarta.validation.ConstraintViolationException;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@SuppressWarnings({"rawtypes", "unchecked"})
class ErpProductionReplenishmentListEditServiceTest {
    @Mock private ErpKingdeeProductionReplenishmentListMapper headers;
    @Mock private ErpKingdeeProductionReplenishmentListItemMapper items;
    @Mock private DataSyncEditHistoryService historyService;
    @InjectMocks private ErpProductionReplenishmentListEditService service;

    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(7L);
        var metadata = new MapperBuilderAssistant(new MybatisConfiguration(), "replenish-edit-test");
        TableInfoHelper.initTableInfo(metadata, ErpKingdeeProductionReplenishmentListDO.class);
        TableInfoHelper.initTableInfo(metadata, ErpKingdeeProductionReplenishmentListItemDO.class);
    }
    @AfterEach void tearDown() { TenantContextHolder.clear(); }

    private ErpKingdeeProductionReplenishmentListDO header() {
        var header = new ErpKingdeeProductionReplenishmentListDO();
        header.setId(42L);
        header.setTenantId(7L);
        header.setSourceFormId("PRD_FeedMtrl");
        header.setSourceFid("ERP-42");
        header.setSourceBillNo("BL-042");
        header.setDescription("旧备注");
        return header;
    }
    private ErpKingdeeProductionReplenishmentListItemDO item() {
        var item = new ErpKingdeeProductionReplenishmentListItemDO();
        item.setId(81L);
        item.setTenantId(7L);
        item.setProductionReplenishmentListId(42L);
        item.setMaterialNumber("MAT-001");
        item.setMaterialName("原物料名");
        item.setProductionOrderNo("MO-001");
        item.setRequestedQuantity(BigDecimal.ONE);
        item.setActualQuantity(BigDecimal.ZERO);
        return item;
    }
    private ErpProductionMaterialDocumentUpdateReqVO request() {
        var request = new ErpProductionMaterialDocumentUpdateReqVO();
        request.setId(42L);
        var line = new ErpProductionMaterialDocumentUpdateReqVO.Item();
        line.setId(81L);
        line.setMaterialNumber("MAT-001");
        line.setMaterialName("新物料名");
        line.setProductionOrderNo("MO-001");
        line.setRequestedQuantity(BigDecimal.ONE);
        line.setActualQuantity(BigDecimal.ZERO);
        request.setItems(List.of(line));
        return request;
    }
    private void stubBefore() {
        when(headers.selectOne(any(Wrapper.class))).thenReturn(header());
        when(items.selectList(any(Wrapper.class))).thenReturn(List.of(item()));
    }
    private void stubWrites() {
        when(headers.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(items.update(isNull(), any(Wrapper.class))).thenReturn(1);
    }

    @Test void updateLocksRowsClearsNullableFieldsAndAuditsActualReadback() {
        var beforeHeader = header();
        var afterHeader = header();
        afterHeader.setDescription(null);
        var afterItem = item();
        afterItem.setMaterialName("数据库实际保存名");
        when(headers.selectOne(any(Wrapper.class))).thenReturn(beforeHeader, afterHeader);
        when(items.selectList(any(Wrapper.class))).thenReturn(List.of(item()), List.of(afterItem));
        stubWrites();
        service.update(request());
        ArgumentCaptor<Wrapper> headerQueries = ArgumentCaptor.forClass(Wrapper.class);
        verify(headers, times(2)).selectOne(headerQueries.capture());
        assertTrue(headerQueries.getAllValues().get(0).getSqlSegment().contains("FOR UPDATE"));
        ArgumentCaptor<Wrapper> itemQueries = ArgumentCaptor.forClass(Wrapper.class);
        verify(items, times(2)).selectList(itemQueries.capture());
        assertTrue(itemQueries.getAllValues().get(0).getSqlSegment().contains("FOR UPDATE"));
        ArgumentCaptor<Wrapper> updates = ArgumentCaptor.forClass(Wrapper.class);
        verify(headers).update(isNull(), updates.capture());
        var headerUpdate = (LambdaUpdateWrapper) updates.getValue();
        assertTrue(headerUpdate.getSqlSet().contains("description="));
        assertTrue(headerUpdate.getParamNameValuePairs().containsValue(null));
        assertFalse(headerUpdate.getSqlSet().contains("source_"));
        assertFalse(headerUpdate.getSqlSet().contains("document_status"));
        ArgumentCaptor<Map> before = ArgumentCaptor.forClass(Map.class);
        ArgumentCaptor<Map> after = ArgumentCaptor.forClass(Map.class);
        verify(historyService).record(eq("replenish"), eq("42"), before.capture(), after.capture());
        assertEquals("旧备注", before.getValue().get("description"));
        assertTrue(after.getValue().containsKey("description"));
        assertNull(after.getValue().get("description"));
        assertEquals("数据库实际保存名", ((List<Map>) after.getValue().get("items")).get(0).get("materialName"));
        assertFalse(after.getValue().containsKey("updateTime"));
    }

    @Test void cannotReplaceOrRemoveExistingLines() {
        stubBefore();
        var request = request();
        request.getItems().get(0).setId(999L);
        assertThrows(ServiceException.class, () -> service.update(request));
        verify(headers, never()).update(any(), any(Wrapper.class));
        verifyNoInteractions(historyService);
    }

    @Test void cannotChangeMaterialOrProductionOrderIdentity() {
        stubBefore();
        var request = request();
        request.getItems().get(0).setProductionOrderNo("MO-OTHER");
        assertThrows(ServiceException.class, () -> service.update(request));
        request.getItems().get(0).setProductionOrderNo("MO-001");
        request.getItems().get(0).setMaterialNumber("OTHER");
        assertThrows(ServiceException.class, () -> service.update(request));
        verify(headers, never()).update(any(), any(Wrapper.class));
        verifyNoInteractions(historyService);
    }

    @Test void cannotAccessAnotherTenant() {
        var header = header();
        header.setTenantId(99L);
        when(headers.selectOne(any(Wrapper.class))).thenReturn(header);
        assertThrows(ServiceException.class, () -> service.update(request()));
        verifyNoInteractions(items, historyService);
    }

    @Test void invalidQuantityFailsBeforeDatabaseAccess() {
        var request = request();
        request.getItems().get(0).setActualQuantity(BigDecimal.valueOf(-1));
        assertThrows(ConstraintViolationException.class, () -> service.update(request));
        verifyNoInteractions(headers, items, historyService);
    }

    @Test void historyFailurePropagatesAndDeclaresTransactionRollback() throws Exception {
        stubBefore();
        stubWrites();
        doThrow(new IllegalStateException("审计写入失败")).when(historyService).record(eq("replenish"), eq("42"), any(), any());
        assertThrows(IllegalStateException.class, () -> service.update(request()));
        var transactional = service.getClass().getMethod("update", ErpProductionMaterialDocumentUpdateReqVO.class)
                .getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[] {Exception.class}, transactional.rollbackFor());
    }

    @Test void detailReturnsSelectedHeaderAndEveryLine() {
        stubBefore();
        var detail = service.get(42L);
        assertEquals("BL-042", detail.getSourceBillNo());
        assertEquals(81L, detail.getItems().get(0).getId());
        assertEquals("MO-001", detail.getItems().get(0).getProductionOrderNo());
    }

    @Test void endpointsUseWritePermission() throws Exception {
        for (var method : List.of(
                ErpProductionReplenishmentListController.class.getMethod("get", Long.class),
                ErpProductionReplenishmentListController.class.getMethod("update", ErpProductionMaterialDocumentUpdateReqVO.class))) {
            assertEquals("@ss.hasPermission('erp:data-replenishment:operate')", method.getAnnotation(PreAuthorize.class).value());
        }
    }
}
