package cn.iocoder.yudao.module.mes.service.md.item.kingdee;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.mybatis.core.dataobject.BaseDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.md.item.MesKingdeeBomListDO;
import cn.iocoder.yudao.module.mes.dal.mysql.md.item.MesKingdeeBomListMapper;
import cn.iocoder.yudao.module.system.service.datasync.DataSyncEditHistoryService;
import com.baomidou.mybatisplus.annotation.TableLogic;
import org.junit.jupiter.api.*;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesKingdeeBomListDeleteServiceTest {
    private final MesKingdeeBomListMapper mapper = mock(MesKingdeeBomListMapper.class);
    private final DataSyncEditHistoryService history = mock(DataSyncEditHistoryService.class);
    private final MesKingdeeBomListEditService service = new MesKingdeeBomListEditService();
    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(11L);
        ReflectionTestUtils.setField(service, "bomListMapper", mapper);
        ReflectionTestUtils.setField(service, "historyService", history);
    }
    @AfterEach void clearTenant() { TenantContextHolder.clear(); }
    @Test void locksThenDeletesOnlySelectedTenantRowAndLeavesHistoryUntouched() {
        when(mapper.selectTenantRow(1L, 11L, true)).thenReturn(MesKingdeeBomListDO.builder().id(1L).build());
        when(mapper.deleteTenantRow(1L, 11L)).thenReturn(1);
        service.delete(1L);
        var ordered = inOrder(mapper);
        ordered.verify(mapper).selectTenantRow(1L, 11L, true);
        ordered.verify(mapper).deleteTenantRow(1L, 11L);
        verifyNoMoreInteractions(mapper);
        verifyNoInteractions(history);
    }
    @Test void missingOrOtherTenantRowCannotBeDeleted() {
        assertThrows(RuntimeException.class, () -> service.delete(1L));
        verify(mapper).selectTenantRow(1L, 11L, true);
        verifyNoMoreInteractions(mapper);
        verifyNoInteractions(history);
    }
    @Test void absentTenantStopsBeforeDatabaseAccess() {
        TenantContextHolder.clear();
        assertThrows(NullPointerException.class, () -> service.delete(1L));
        verifyNoInteractions(mapper, history);
    }
    @Test void unexpectedAffectedRowsFailAndTransactionRollsBack() throws Exception {
        when(mapper.selectTenantRow(1L, 11L, true)).thenReturn(MesKingdeeBomListDO.builder().id(1L).build());
        when(mapper.deleteTenantRow(1L, 11L)).thenReturn(0);
        assertThrows(IllegalStateException.class, () -> service.delete(1L));
        var transaction = MesKingdeeBomListEditService.class.getMethod("delete", Long.class).getAnnotation(Transactional.class);
        assertArrayEquals(new Class<?>[]{Exception.class}, transaction.rollbackFor());
        assertNotNull(BaseDO.class.getDeclaredField("deleted").getAnnotation(TableLogic.class));
    }
}
