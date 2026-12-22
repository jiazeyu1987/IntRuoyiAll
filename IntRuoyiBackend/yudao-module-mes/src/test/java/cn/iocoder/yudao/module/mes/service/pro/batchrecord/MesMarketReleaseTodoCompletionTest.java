package cn.iocoder.yudao.module.mes.service.pro.batchrecord;

import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.EdhrBatchExecutionPageReqVO;
import cn.iocoder.yudao.module.mes.service.pro.productionrelease.MesReleaseRehearsalService;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class MesMarketReleaseTodoCompletionTest {
    private final MesReleaseRehearsalService completions = mock(MesReleaseRehearsalService.class);
    private final MesProEdhrBatchExecutionServiceImpl service = new MesProEdhrBatchExecutionServiceImpl();

    private EdhrBatchExecutionPageReqVO todo() {
        ReflectionTestUtils.setField(service, "releaseRehearsals", completions);
        var req = new EdhrBatchExecutionPageReqVO();
        req.setIncludeReleaseRehearsals(true);
        req.setSummaryOnly(true);
        req.setExcludeReleased(true);
        return req;
    }

    @Test void todoUsesOnlyVerifiedCurrentRoundBatchIdsRegardlessOfGate() {
        var req = todo();
        when(completions.completedBatchExecutionIds()).thenReturn(Set.of(31L, 32L));
        assertEquals(Set.of(31L, 32L), service.completedMarketTodoIds(req));
        verify(completions).completedBatchExecutionIds();
        verifyNoMoreInteractions(completions);
    }

    @Test void historyAndOtherBatchListsDoNotReadOrExcludeCompletions() {
        var req = todo();
        req.setCompletedTraceOnly(true);
        assertTrue(service.completedMarketTodoIds(req).isEmpty());
        req.setCompletedTraceOnly(false);
        req.setReleasedOnly(true);
        assertTrue(service.completedMarketTodoIds(req).isEmpty());
        req.setReleasedOnly(false);
        req.setIncludeReleaseRehearsals(false);
        assertTrue(service.completedMarketTodoIds(req).isEmpty());
        req.setIncludeReleaseRehearsals(true);
        req.setSummaryOnly(false);
        assertTrue(service.completedMarketTodoIds(req).isEmpty());
        req.setSummaryOnly(true);
        req.setExcludeReleased(false);
        assertTrue(service.completedMarketTodoIds(req).isEmpty());
        verifyNoInteractions(completions);
    }

    @Test void noVerifiedCompletionDoesNotExcludeSingleSignedOrNewRoundBatches() {
        var req = todo();
        when(completions.completedBatchExecutionIds()).thenReturn(Set.of());
        assertTrue(service.completedMarketTodoIds(req).isEmpty());
    }
}
