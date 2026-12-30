package cn.iocoder.yudao.module.erp.service.production;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.springframework.dao.DuplicateKeyException;
import cn.iocoder.yudao.module.erp.controller.admin.production.ErpProductionReplenishmentListController;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentCreateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionReplenishmentListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionReplenishmentListItemMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.support.SFunction;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import jakarta.validation.ConstraintViolationException;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ErpProductionReplenishmentListCreateServiceTest {
    @Mock private ErpKingdeeProductionReplenishmentListMapper headers;
    @Mock private ErpKingdeeProductionReplenishmentListItemMapper items;
    @InjectMocks private ErpProductionReplenishmentListCreateService service;

    @BeforeEach void setTenant() { TenantContextHolder.setTenantId(7L); }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    private ErpProductionMaterialDocumentCreateReqVO request() {
        var request = new ErpProductionMaterialDocumentCreateReqVO();
        request.setSourceBillNo(" BL-001 ");
        request.setBillDate(LocalDateTime.of(2026, 12, 29, 8, 0));
        var item = new ErpProductionMaterialDocumentCreateReqVO.Item();
        item.setMaterialNumber("MAT-001");
        item.setMaterialName("原料");
        item.setUnitName("件");
        item.setRequestedQuantity(BigDecimal.ONE);
        item.setActualQuantity(BigDecimal.ZERO);
        request.setItems(List.of(item));
        return request;
    }

    @Test void createInsertsLocalHeaderAndLinesWithoutSyncIdentity() {
        when(headers.insert(any(ErpKingdeeProductionReplenishmentListDO.class))).thenAnswer(invocation -> {
            invocation.<ErpKingdeeProductionReplenishmentListDO>getArgument(0).setId(42L);
            return 1;
        });
        when(items.insert(any(ErpKingdeeProductionReplenishmentListItemDO.class))).thenReturn(1);
        assertEquals(42L, service.create(request()));
        var headerCaptor = ArgumentCaptor.forClass(ErpKingdeeProductionReplenishmentListDO.class);
        verify(headers).insert(headerCaptor.capture());
        var header = headerCaptor.getValue();
        assertEquals("LOCAL_MANUAL", header.getSourceFormId());
        assertEquals("BL-001", header.getSourceBillNo());
        assertEquals(7L, header.getTenantId());
        assertEquals("A", header.getDocumentStatus());
        assertNotNull(header.getSourceFid());
        assertNull(header.getLastSyncTime());
        assertNull(header.getSourceModifyTime());
        var itemCaptor = ArgumentCaptor.forClass(ErpKingdeeProductionReplenishmentListItemDO.class);
        verify(items).insert(itemCaptor.capture());
        var item = itemCaptor.getValue();
        assertEquals(42L, item.getProductionReplenishmentListId());
        assertEquals(7L, item.getTenantId());
        assertEquals("LOCAL_MANUAL", item.getSourceFormId());
        assertEquals(header.getSourceFid(), item.getSourceFid());
        assertEquals("1", item.getSourceEntryId());
        assertTrue(item.getSourceLineKey().startsWith("LOCAL_MANUAL|"));
        assertNull(item.getLastSyncTime());
        verify(headers, never()).updateById(any(ErpKingdeeProductionReplenishmentListDO.class));
    }

    @Test void invalidQuantityFailsBeforeAnyWrite() {
        var request = request();
        request.getItems().get(0).setRequestedQuantity(BigDecimal.ZERO);
        assertThrows(ConstraintViolationException.class, () -> service.create(request));
        verifyNoInteractions(headers, items);
    }

    @Test void missingTenantFailsBeforeAnyWrite() {
        TenantContextHolder.clear();
        assertThrows(RuntimeException.class, () -> service.create(request()));
        verifyNoInteractions(headers, items);
    }

    @Test void existingBillNumberCannotOverwriteSyncedDocument() {
        when(headers.selectCount(any(SFunction.class), eq("BL-001"))).thenReturn(1L);
        assertThrows(ServiceException.class, () -> service.create(request()));
        verify(headers, never()).insert(any(ErpKingdeeProductionReplenishmentListDO.class));
        verify(headers, never()).updateById(any(ErpKingdeeProductionReplenishmentListDO.class));
        verifyNoInteractions(items);
    }

    @Test void lineFailurePropagatesAndCreateDeclaresRollback() throws Exception {
        when(headers.insert(any(ErpKingdeeProductionReplenishmentListDO.class))).thenAnswer(invocation -> {
            invocation.<ErpKingdeeProductionReplenishmentListDO>getArgument(0).setId(42L);
            return 1;
        });
        when(items.insert(any(ErpKingdeeProductionReplenishmentListItemDO.class)))
                .thenThrow(new IllegalStateException("明细写入失败"));
        assertThrows(IllegalStateException.class, () -> service.create(request()));
        var annotation = service.getClass().getMethod("create", ErpProductionMaterialDocumentCreateReqVO.class)
                .getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[] { Exception.class }, annotation.rollbackFor());
    }

    @Test void createEndpointUsesWritePermission() throws Exception {
        var method = ErpProductionReplenishmentListController.class.getMethod("create", ErpProductionMaterialDocumentCreateReqVO.class);
        assertEquals("@ss.hasPermission('erp:data-replenishment:operate')", method.getAnnotation(PreAuthorize.class).value());
    }

    @Test @SuppressWarnings({"rawtypes", "unchecked"})
    void formalOrderEvidenceQueryExcludesLocalDrafts() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), "test"),
                ErpKingdeeProductionReplenishmentListItemDO.class);
        doCallRealMethod().when(items).selectListByProductionOrderNo("MO-001");
        when(items.selectList(any(Wrapper.class))).thenReturn(List.of());
        items.selectListByProductionOrderNo("MO-001");
        ArgumentCaptor<Wrapper> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(items).selectList(captor.capture());
        var wrapper = (LambdaQueryWrapper<ErpKingdeeProductionReplenishmentListItemDO>) captor.getValue();
        String sql = wrapper.getSqlSegment();
        assertTrue(sql.contains("source_form_id <>"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("LOCAL_MANUAL"));
        assertTrue(wrapper.getParamNameValuePairs().containsValue("MO-001"));
    }

    @Test void concurrentDuplicateReportsBillConflictWithoutWritingLines() {
        when(headers.insert(any(ErpKingdeeProductionReplenishmentListDO.class)))
                .thenThrow(new DuplicateKeyException("duplicate"));
        var failure = assertThrows(ServiceException.class, () -> service.create(request()));
        assertTrue(failure.getMessage().contains("单号已存在"));
        verifyNoInteractions(items);
    }
}
