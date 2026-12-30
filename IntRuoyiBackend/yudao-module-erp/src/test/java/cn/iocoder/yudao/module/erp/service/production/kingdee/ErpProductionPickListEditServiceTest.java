package cn.iocoder.yudao.module.erp.service.production.kingdee;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.erp.controller.admin.production.vo.ErpProductionMaterialDocumentUpdateReqVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.production.kingdee.ErpKingdeeProductionPickListItemDO;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListMapper;
import cn.iocoder.yudao.module.erp.dal.mysql.production.kingdee.ErpKingdeeProductionPickListItemMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.AbstractWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ErpProductionPickListEditServiceTest {
    @Mock private ErpKingdeeProductionPickListMapper productionPickListMapper;
    @Mock private ErpKingdeeProductionPickListItemMapper productionPickListItemMapper;
    @Mock private DataSyncEditHistoryService historyService;
    @InjectMocks private ErpProductionPickListEditService service;
    @BeforeEach void setUp() {
        TenantContextHolder.setTenantId(12L);
        var metadata = new MapperBuilderAssistant(new MybatisConfiguration(), "pick-edit-test");
        TableInfoHelper.initTableInfo(metadata, ErpKingdeeProductionPickListDO.class);
        TableInfoHelper.initTableInfo(metadata, ErpKingdeeProductionPickListItemDO.class);
    }
    @AfterEach void tearDown() { TenantContextHolder.clear(); }
    private ErpKingdeeProductionPickListDO header(String source) {
        var value = new ErpKingdeeProductionPickListDO();
        value.setId(10L); value.setTenantId(12L); value.setSourceFormId(source);
        value.setSourceFid("fid"); value.setSourceBillNo("PICK-1"); value.setDocumentStatus("C");
        value.setDescription("原备注");
        return value;
    }
    private ErpKingdeeProductionPickListItemDO line() {
        var value = new ErpKingdeeProductionPickListItemDO();
        value.setId(20L); value.setTenantId(12L); value.setProductionPickListId(10L);
        value.setMaterialNumber("M-1"); value.setMaterialName("物料1");
        value.setRequestedQuantity(BigDecimal.ZERO); value.setActualQuantity(BigDecimal.ZERO);
        return value;
    }
    private ErpProductionMaterialDocumentUpdateReqVO request() {
        var value = new ErpProductionMaterialDocumentUpdateReqVO(); value.setId(10L);
        var item = new ErpProductionMaterialDocumentUpdateReqVO.Item(); item.setId(20L);
        item.setMaterialNumber("M-1"); item.setMaterialName("物料1");
        item.setRequestedQuantity(BigDecimal.ZERO); item.setActualQuantity(BigDecimal.ZERO);
        value.setItems(List.of(item));
        return value;
    }
    private void existing(String source) {
        when(productionPickListMapper.selectOne(any(Wrapper.class))).thenReturn(header(source));
        when(productionPickListItemMapper.selectList(any(Wrapper.class))).thenReturn(List.of(line()));
    }
    private void writable() {
        when(productionPickListMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
        when(productionPickListItemMapper.update(isNull(), any(Wrapper.class))).thenReturn(1);
    }
    @Test void syncedDocumentUsesLocksExplicitNullWritesAndActualReadbackHistory() {
        var before = header("PRD_PickMtrl"); var after = header("PRD_PickMtrl"); after.setDescription(null);
        when(productionPickListMapper.selectOne(any(Wrapper.class))).thenReturn(before, after);
        when(productionPickListItemMapper.selectList(any(Wrapper.class))).thenReturn(List.of(line()));
        writable();
        service.update(request());
        var query = ArgumentCaptor.forClass(Wrapper.class);
        verify(productionPickListMapper, times(2)).selectOne(query.capture());
        assertTrue(query.getAllValues().get(0).getSqlSegment().contains("FOR UPDATE"));
        var itemQuery = ArgumentCaptor.forClass(Wrapper.class);
        verify(productionPickListItemMapper, times(2)).selectList(itemQuery.capture());
        assertTrue(itemQuery.getAllValues().get(0).getSqlSegment().contains("FOR UPDATE"));
        var update = ArgumentCaptor.forClass(Wrapper.class);
        verify(productionPickListMapper).update(isNull(), update.capture());
        var headerUpdate = (LambdaUpdateWrapper<?>) update.getValue();
        assertTrue(headerUpdate.getSqlSet().contains("description="));
        assertFalse(headerUpdate.getSqlSet().contains("source_"));
        assertFalse(headerUpdate.getSqlSet().contains("document_status"));
        assertTrue(headerUpdate.getParamNameValuePairs().containsValue(null));
        var oldSnapshot = ArgumentCaptor.forClass(Object.class); var newSnapshot = ArgumentCaptor.forClass(Object.class);
        verify(historyService).record(eq("pick"), eq("10"), oldSnapshot.capture(), newSnapshot.capture());
        var oldMap = (Map<?, ?>) oldSnapshot.getValue(); var newMap = (Map<?, ?>) newSnapshot.getValue();
        assertEquals(oldMap.keySet(), newMap.keySet());
        assertEquals("原备注", oldMap.get("description")); assertNull(newMap.get("description"));
        assertFalse(newMap.containsKey("sourceFid"));
        assertEquals(20L, ((Map<?, ?>) ((List<?>) newMap.get("items")).get(0)).get("id"));
    }
    @Test void localDocumentCanAlsoBeEdited() {
        existing("LOCAL_MANUAL"); writable();
        service.update(request());
        verify(historyService).record(eq("pick"), eq("10"), any(), any());
    }
    @Test void foreignTenantIsRejectedBeforeDetailsOrWrites() {
        var foreign = header("PRD_PickMtrl"); foreign.setTenantId(13L);
        when(productionPickListMapper.selectOne(any(Wrapper.class))).thenReturn(foreign);
        assertThrows(ServiceException.class, () -> service.update(request()));
        verifyNoInteractions(productionPickListItemMapper, historyService);
    }
    @Test void foreignDetailAndIdentityChangesAreRejected() {
        existing("PRD_PickMtrl");
        var req = request(); req.getItems().get(0).setId(99L);
        assertThrows(ServiceException.class, () -> service.update(req));
        req.getItems().get(0).setId(20L); req.getItems().get(0).setProductionOrderNo("MO-FORGED");
        assertThrows(ServiceException.class, () -> service.update(req));
        req.getItems().get(0).setProductionOrderNo(null); req.getItems().get(0).setMaterialNumber("FORGED");
        assertThrows(ServiceException.class, () -> service.update(req));
        verify(productionPickListMapper, never()).update(isNull(), any(Wrapper.class));
        verifyNoInteractions(historyService);
    }
    @Test void missingOrDuplicateDetailsCannotBeSubmitted() {
        existing("PRD_PickMtrl");
        var req = request(); req.setItems(List.of(req.getItems().get(0), req.getItems().get(0)));
        assertThrows(ServiceException.class, () -> service.update(req));
        verify(productionPickListMapper, never()).update(isNull(), any(Wrapper.class));
    }
    @Test void historyFailureIsPropagatedWithTransactionRollbackContract() throws Exception {
        existing("PRD_PickMtrl"); writable();
        doThrow(new IllegalStateException("记录失败")).when(historyService).record(anyString(), anyString(), any(), any());
        assertThrows(IllegalStateException.class, () -> service.update(request()));
        var tx = ErpProductionPickListEditService.class.getMethod("update", ErpProductionMaterialDocumentUpdateReqVO.class).getAnnotation(Transactional.class);
        assertTrue(Arrays.asList(tx.rollbackFor()).contains(Exception.class));
    }
}
