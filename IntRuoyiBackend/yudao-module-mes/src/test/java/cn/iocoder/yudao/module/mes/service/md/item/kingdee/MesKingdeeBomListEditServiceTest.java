package cn.iocoder.yudao.module.mes.service.md.item.kingdee;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListUpdateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesKingdeeBomListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesKingdeeBomListMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import jakarta.validation.Validation;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.Map;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MesKingdeeBomListEditServiceTest {
    private final MesKingdeeBomListMapper mapper = mock(MesKingdeeBomListMapper.class);
    private final DataSyncEditHistoryService history = mock(DataSyncEditHistoryService.class);
    private final MesKingdeeBomListEditService service = new MesKingdeeBomListEditService();

    @BeforeEach
    void setup() {
        TenantContextHolder.setTenantId(11L);
        ReflectionTestUtils.setField(service, "bomListMapper", mapper);
        ReflectionTestUtils.setField(service, "historyService", history);
    }

    @AfterEach
    void cleanup() { TenantContextHolder.clear(); }

    @Test
    void locksOnlySelectedTenantRowAndRecordsActualSavedSnapshotIncludingClearedValue() {
        var request = request();
        var before = row("原名称", "原规格");
        var after = row("保存后的名称", null);
        when(mapper.selectTenantRow(1L, 11L, true)).thenReturn(before);
        when(mapper.selectTenantRow(1L, 11L, false)).thenReturn(after);
        when(mapper.updateBusiness(1L, 11L, request)).thenReturn(1);
        service.update(request);
        var ordered = inOrder(mapper, history);
        ordered.verify(mapper).selectTenantRow(1L, 11L, true);
        ordered.verify(mapper).updateBusiness(1L, 11L, request);
        ordered.verify(mapper).selectTenantRow(1L, 11L, false);
        ordered.verify(history).record(eq("bom"), eq("5:ERP-1:E1"), argThat(value -> {
            Map<?, ?> map = (Map<?, ?>) value;
            return "原名称".equals(map.get("childMaterialName")) && "原规格".equals(map.get("childMaterialSpecification"));
        }), argThat(value -> {
            Map<?, ?> map = (Map<?, ?>) value;
            return "保存后的名称".equals(map.get("childMaterialName"))
                    && map.containsKey("childMaterialSpecification") && map.get("childMaterialSpecification") == null
                    && !map.containsKey("sourceFid") && !map.containsKey("rawPayload") && !map.containsKey("updater");
        }));
        verifyNoMoreInteractions(mapper, history);
    }

    @Test
    void missingOrOtherTenantRowStopsBeforeWritingOrRecording() {
        assertThrows(RuntimeException.class, () -> service.update(request()));
        verify(mapper).selectTenantRow(1L, 11L, true);
        verifyNoMoreInteractions(mapper);
        verifyNoInteractions(history);
    }

    @Test
    void missingTenantStopsBeforeMapperAccess() {
        TenantContextHolder.clear();
        assertThrows(NullPointerException.class, () -> service.update(request()));
        verifyNoInteractions(mapper, history);
    }

    @Test
    void failedWriteDoesNotRecordHistory() {
        var request = request();
        when(mapper.selectTenantRow(1L, 11L, true)).thenReturn(row("原名称", null));
        assertThrows(IllegalStateException.class, () -> service.update(request));
        verifyNoInteractions(history);
        verify(mapper, never()).selectTenantRow(1L, 11L, false);
    }

    @Test
    void historyFailurePropagatesWithinRollbackTransaction() throws Exception {
        var request = request();
        when(mapper.selectTenantRow(eq(1L), eq(11L), anyBoolean())).thenReturn(row("名称", null));
        when(mapper.updateBusiness(1L, 11L, request)).thenReturn(1);
        doThrow(new IllegalStateException("history failed")).when(history).record(eq("bom"), eq("5:ERP-1:E1"), any(), any());
        assertThrows(IllegalStateException.class, () -> service.update(request));
        var transaction = MesKingdeeBomListEditService.class.getMethod("update", MesKingdeeBomListUpdateReqVO.class)
                .getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[]{Exception.class}, transaction.rollbackFor());
    }

    @Test
    void historyFollowsSourceEntryAfterSyncRecreatesTheRow() {
        var first = row("原名称", null);
        var rebuilt = row("新名称", null).setId(2L);
        when(mapper.selectTenantRow(1L, 11L, false)).thenReturn(first);
        when(mapper.selectTenantRow(2L, 11L, false)).thenReturn(rebuilt);
        assertEquals("5:ERP-1:E1", service.get(1L).getHistoryKey());
        assertEquals(service.get(1L).getHistoryKey(), service.get(2L).getHistoryKey());
        rebuilt.setSourceLineKey("E2");
        assertNotEquals(service.get(1L).getHistoryKey(), service.get(2L).getHistoryKey());
    }

    @Test
    void validatesIdMaterialAndPositiveUsage() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var request = request();
            assertTrue(factory.getValidator().validate(request).isEmpty());
            request.setId(0L);
            request.setChildMaterialCode(" ");
            request.setDenominator(BigDecimal.ZERO);
            assertEquals(3, factory.getValidator().validate(request).size());
        }
    }

    private MesKingdeeBomListUpdateReqVO request() {
        var request = new MesKingdeeBomListUpdateReqVO();
        request.setId(1L);
        request.setChildMaterialCode("C1");
        request.setChildMaterialName("请求名称");
        request.setChildUnitName("件");
        request.setNumerator(BigDecimal.ONE);
        request.setDenominator(BigDecimal.ONE);
        return request;
    }

    private MesKingdeeBomListDO row(String name, String specification) {
        return MesKingdeeBomListDO.builder().id(1L).sourceFid("ERP-1").sourceLineKey("E1").bomNumber("B1")
                .childMaterialCode("C1").childMaterialName(name).childMaterialSpecification(specification)
                .childUnitName("件").numerator(BigDecimal.ONE).denominator(BigDecimal.ONE).build();
    }
}
