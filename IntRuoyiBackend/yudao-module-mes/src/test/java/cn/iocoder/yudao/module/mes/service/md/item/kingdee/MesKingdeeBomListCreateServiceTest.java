package cn.iocoder.yudao.module.mes.service.md.item.kingdee;

import cn.iocoder.yudao.module.mes.controller.admin.md.item.vo.kingdee.MesKingdeeBomListCreateReqVO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesKingdeeBomListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesKingdeeBomListMapper;
import jakarta.validation.Validation;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import java.math.BigDecimal;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesKingdeeBomListCreateServiceTest {
    @Test
    void createsIndependentLocalBomWithAllDetailsAndNoErpTimestamps() {
        var mapper = mock(MesKingdeeBomListMapper.class);
        var service = new MesKingdeeBomListCreateService();
        ReflectionTestUtils.setField(service, "bomListMapper", mapper);
        doAnswer(invocation -> {
            MesKingdeeBomListDO row = invocation.getArgument(0);
            row.setId((long) row.getLineNo());
            return 1;
        }).when(mapper).insert(any(MesKingdeeBomListDO.class));
        assertEquals(1L, service.create(request()));
        var rows = ArgumentCaptor.forClass(MesKingdeeBomListDO.class);
        verify(mapper, times(2)).insert(rows.capture());
        var first = rows.getAllValues().get(0);
        var second = rows.getAllValues().get(1);
        assertEquals("LOCAL_MANUAL", first.getSourceFormId());
        assertTrue(first.getSourceFid().startsWith("LOCAL:"));
        assertEquals(first.getSourceFid(), second.getSourceFid());
        assertEquals("1", first.getSourceLineKey());
        assertEquals("2", second.getSourceLineKey());
        assertEquals("草稿", first.getDocumentStatus());
        assertEquals("C2", second.getChildMaterialCode());
        assertEquals("B1", first.getBomNumber());
        assertNull(first.getSourceModifyTime());
        assertNull(first.getLastSyncTime());
        assertNull(first.getRawPayload());
        verify(mapper).selectCount(org.mockito.ArgumentMatchers.any(com.baomidou.mybatisplus.core.toolkit.support.SFunction.class), eq("B1"));
        verifyNoMoreInteractions(mapper);
    }

    @Test
    void rejectsInvalidQuantitiesEmptyDetailsAndBlankMaterial() {
        try (var factory = Validation.buildDefaultValidatorFactory()) {
            var validator = factory.getValidator();
            var request = request();
            assertTrue(validator.validate(request).isEmpty());
            request.getDetails().get(0).setDenominator(BigDecimal.ZERO);
            request.getDetails().get(1).setChildMaterialCode(" ");
            assertEquals(2, validator.validate(request).size());
            request.setDetails(List.of());
            assertFalse(validator.validate(request).isEmpty());
        }
    }

    @Test
    void insertFailurePropagatesAndCreationUsesRollbackForAllExceptions() throws Exception {
        var mapper = mock(MesKingdeeBomListMapper.class);
        var service = new MesKingdeeBomListCreateService();
        ReflectionTestUtils.setField(service, "bomListMapper", mapper);
        when(mapper.insert(any(MesKingdeeBomListDO.class))).thenReturn(1).thenThrow(new IllegalStateException("insert failed"));
        assertThrows(IllegalStateException.class, () -> service.create(request()));
        var annotation = MesKingdeeBomListCreateService.class.getMethod("create", MesKingdeeBomListCreateReqVO.class)
                .getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[]{Exception.class}, annotation.rollbackFor());
    }

    private MesKingdeeBomListCreateReqVO request() {
        var request = new MesKingdeeBomListCreateReqVO();
        request.setBomNumber("B1");
        request.setParentMaterialCode("P1");
        request.setParentMaterialName("父项");
        request.setParentQuantity(BigDecimal.ONE);
        var first = detail("C1");
        var second = detail("C2");
        request.setDetails(List.of(first, second));
        return request;
    }

    private MesKingdeeBomListCreateReqVO.Detail detail(String code) {
        var detail = new MesKingdeeBomListCreateReqVO.Detail();
        detail.setChildMaterialCode(code);
        detail.setChildMaterialName("子项");
        detail.setChildUnitName("件");
        detail.setNumerator(BigDecimal.ONE);
        detail.setDenominator(BigDecimal.ONE);
        return detail;
    }
}
