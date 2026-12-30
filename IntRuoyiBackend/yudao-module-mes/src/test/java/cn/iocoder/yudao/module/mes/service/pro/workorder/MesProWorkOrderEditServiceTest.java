package cn.iocoder.yudao.module.mes.service.pro.workorder;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderEditReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper;
import cn.iocoder.yudao.module.mes.enums.pro.MesProWorkOrderStatusEnum;
import cn.iocoder.yudao.module.mes.service.wm.barcode.MesWmBarcodeService;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MesProWorkOrderEditServiceTest {
    @Mock private MesProWorkOrderMapper workOrderMapper;
    @Mock private DataSyncEditHistoryService historyService;
    @Mock private MesProWorkOrderBomService workOrderBomService;
    @Mock private MesWmBarcodeService barcodeService;
    @InjectMocks private MesProWorkOrderServiceImpl service;

    @BeforeAll static void initializeTable() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), MesProWorkOrderDO.class);
    }
    @BeforeEach void tenant() { TenantContextHolder.setTenantId(1L); }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }

    private MesProWorkOrderDO row(Integer status, String remark) {
        MesProWorkOrderDO row = MesProWorkOrderDO.builder().id(123L).code("ERP-001")
                .orderSourceCode("KINGDEE:123").name("正式订单").status(status)
                .requestDate(LocalDateTime.of(2026, 12, 29, 0, 0)).remark(remark).build();
        row.setTenantId(1L);
        return row;
    }
    private MesProWorkOrderEditReqVO remark(String text) {
        MesProWorkOrderEditReqVO request = new MesProWorkOrderEditReqVO();
        request.setId(123L);
        request.setRemark(text);
        return request;
    }

    @Test void everyStatusAndBothSources_allowRemarkAndRecordReadBackWithoutBomChanges() {
        for (MesProWorkOrderStatusEnum status : MesProWorkOrderStatusEnum.values()) {
            for (String source : new String[] { null, "KINGDEE:123" }) {
                reset(workOrderMapper, historyService);
                MesProWorkOrderDO before = row(status.getStatus(), "原备注");
                before.setOrderSourceCode(source);
                MesProWorkOrderDO saved = row(status.getStatus(), "实际存储备注");
                saved.setOrderSourceCode(source);
                when(workOrderMapper.selectByIdForUpdate(123L)).thenReturn(before);
                when(workOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
                when(workOrderMapper.selectById(123L)).thenReturn(saved);

                service.editWorkOrder(remark("前端提交备注"));

                var order = inOrder(workOrderMapper, historyService);
                order.verify(workOrderMapper).selectByIdForUpdate(123L);
                order.verify(workOrderMapper).update(isNull(), any(LambdaUpdateWrapper.class));
                order.verify(workOrderMapper).selectById(123L);
                ArgumentCaptor<Map> beforeCaptor = ArgumentCaptor.forClass(Map.class);
                ArgumentCaptor<Map> afterCaptor = ArgumentCaptor.forClass(Map.class);
                order.verify(historyService).record(eq("workorder"), eq("123"), beforeCaptor.capture(), afterCaptor.capture());
                assertEquals("原备注", beforeCaptor.getValue().get("remark"));
                assertEquals("实际存储备注", afterCaptor.getValue().get("remark"));
                assertEquals(beforeCaptor.getValue().keySet(), afterCaptor.getValue().keySet());
                assertFalse(afterCaptor.getValue().containsKey("updateTime"));
            }
        }
        verifyNoInteractions(workOrderBomService, barcodeService);
    }

    @Test void draft_canChangeNameDateAndClearRemarkExplicitly() {
        MesProWorkOrderDO before = row(MesProWorkOrderStatusEnum.PREPARE.getStatus(), "需清除");
        MesProWorkOrderDO saved = row(MesProWorkOrderStatusEnum.PREPARE.getStatus(), null);
        saved.setName("修改名称");
        saved.setRequestDate(before.getRequestDate().plusDays(1));
        MesProWorkOrderEditReqVO request = remark(null);
        request.setName(saved.getName());
        request.setRequestDate(saved.getRequestDate());
        when(workOrderMapper.selectByIdForUpdate(123L)).thenReturn(before);
        when(workOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(workOrderMapper.selectById(123L)).thenReturn(saved);

        service.editWorkOrder(request);

        ArgumentCaptor<LambdaUpdateWrapper> update = ArgumentCaptor.forClass(LambdaUpdateWrapper.class);
        verify(workOrderMapper).update(isNull(), update.capture());
        String sql = update.getValue().getSqlSet();
        assertTrue(sql.contains("remark="));
        assertTrue(sql.contains("name="));
        assertTrue(sql.contains("request_date="));
        assertFalse(sql.contains("quantity"));
        assertFalse(sql.contains("status"));
        assertTrue(update.getValue().getParamNameValuePairs().containsValue(null));
        verifyNoInteractions(workOrderBomService, barcodeService);
    }

    @Test void nonDraft_rejectsChangedHeaderUsingLockedCurrentStatus() {
        when(workOrderMapper.selectByIdForUpdate(123L)).thenReturn(row(MesProWorkOrderStatusEnum.CONFIRMED.getStatus(), "原备注"));
        MesProWorkOrderEditReqVO request = remark("新备注");
        request.setName("不能改的名称");
        assertThrows(RuntimeException.class, () -> service.editWorkOrder(request));
        verify(workOrderMapper, never()).update(any(), any(LambdaUpdateWrapper.class));
        verifyNoInteractions(historyService, workOrderBomService, barcodeService);
    }

    @Test void tenantMismatch_rejectsBeforeAnyWrite() {
        MesProWorkOrderDO otherTenant = row(0, "原备注");
        otherTenant.setTenantId(2L);
        when(workOrderMapper.selectByIdForUpdate(123L)).thenReturn(otherTenant);
        assertThrows(RuntimeException.class, () -> service.editWorkOrder(remark("新备注")));
        verify(workOrderMapper, never()).update(any(), any(LambdaUpdateWrapper.class));
        verifyNoInteractions(historyService);
    }

    @Test void unchanged_reachesSharedHistoryRejectionWithoutWritingRow() {
        MesProWorkOrderDO existing = row(0, "原备注");
        when(workOrderMapper.selectByIdForUpdate(123L)).thenReturn(existing);
        when(workOrderMapper.selectById(123L)).thenReturn(existing);
        doThrow(new IllegalArgumentException("没有变动")).when(historyService).record(anyString(), anyString(), any(), any());
        assertThrows(IllegalArgumentException.class, () -> service.editWorkOrder(remark("原备注")));
        verify(workOrderMapper, never()).update(any(), any(LambdaUpdateWrapper.class));
    }

    @Test void auditFailure_propagatesFromRollbackForExceptionTransaction() throws Exception {
        when(workOrderMapper.selectByIdForUpdate(123L)).thenReturn(row(0, "原备注"));
        when(workOrderMapper.update(isNull(), any(LambdaUpdateWrapper.class))).thenReturn(1);
        when(workOrderMapper.selectById(123L)).thenReturn(row(0, "新备注"));
        doThrow(new IllegalStateException("历史保存失败")).when(historyService).record(anyString(), anyString(), any(), any());
        assertThrows(IllegalStateException.class, () -> service.editWorkOrder(remark("新备注")));
        var transaction = MesProWorkOrderServiceImpl.class.getMethod("editWorkOrder", MesProWorkOrderEditReqVO.class)
                .getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[] { Exception.class }, transaction.rollbackFor());
    }
}
