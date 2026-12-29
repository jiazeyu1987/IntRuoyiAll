package cn.iocoder.yudao.module.erp.service.sync.admin;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.framework.quartz.core.scheduler.SchedulerManager;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.tenant.core.job.TenantJobParam;
import cn.iocoder.yudao.module.erp.controller.admin.sync.vo.ErpKingdeeSyncRunRespVO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncCheckpointDO;
import cn.iocoder.yudao.module.erp.dal.dataobject.sync.ErpKingdeeSyncRunDO;
import cn.iocoder.yudao.module.erp.dal.mysql.sync.ErpKingdeeSyncRunMapper;
import cn.iocoder.yudao.module.erp.service.config.ErpKingdeeConfigService;
import cn.iocoder.yudao.module.erp.service.sync.runtime.ErpKingdeeSyncCheckpointService;
import cn.iocoder.yudao.module.infra.dal.dataobject.job.JobDO;
import cn.iocoder.yudao.module.infra.service.job.JobService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationContext;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ErpKingdeeSyncResumeAdminTest {
    private final ErpKingdeeSyncRunMapper runs = mock(ErpKingdeeSyncRunMapper.class);
    private final ErpKingdeeSyncCheckpointService checkpoints = mock(ErpKingdeeSyncCheckpointService.class);
    private final SchedulerManager scheduler = mock(SchedulerManager.class);
    private final JobService jobs = mock(JobService.class);
    private final ApplicationContext beans = mock(ApplicationContext.class);
    private final ErpKingdeeConfigService config = mock(ErpKingdeeConfigService.class);
    private final ErpKingdeeSyncAdminServiceImpl service = new ErpKingdeeSyncAdminServiceImpl();
    private static final String TYPE = "PRODUCTION_MATERIAL_LIST";
    private static final String HANDLER = "kingdeeProductionMaterialListSyncJob";

    @BeforeEach void setup() {
        TenantContextHolder.setTenantId(176L);
        ReflectionTestUtils.setField(service, "runMapper", runs);
        ReflectionTestUtils.setField(service, "checkpointService", checkpoints);
        ReflectionTestUtils.setField(service, "schedulerManager", scheduler);
        ReflectionTestUtils.setField(service, "jobService", jobs);
        ReflectionTestUtils.setField(service, "applicationContext", beans);
        ReflectionTestUtils.setField(service, "kingdeeConfigService", config);
    }
    @AfterEach void clear() { TenantContextHolder.clear(); }

    @Test void schedulesOneTenantBoundResumeWithoutExecutingInRequestThread() throws Exception {
        when(runs.selectById(91L)).thenReturn(ErpKingdeeSyncRunDO.builder().id(91L).syncType(TYPE).build());
        var handler = mock(ErpKingdeeResumableSyncHandler.class);
        when(beans.getBean(HANDLER)).thenReturn(handler);
        when(jobs.getJobPage(any())).thenReturn(new PageResult<>(List.of(JobDO.builder().id(7L).handlerName(HANDLER).build()), 1L));
        var response = service.resumeSync(91L, TYPE);
        assertTrue(response.getMessage().contains("已提交续传"));
        verify(checkpoints).requireResumable(91L);
        verify(scheduler).triggerUniqueJob(7L, HANDLER, TenantJobParam.forTenant(176L, "RESUME_SYNC|91"), "erp-full-" + TYPE);
        verifyNoInteractions(handler);
        verify(runs, never()).update(any(), any());
    }

    @Test void forgedPermissionTypeAndMissingTenantRecordNeverReachScheduler() {
        when(runs.selectById(91L)).thenReturn(ErpKingdeeSyncRunDO.builder().id(91L).syncType(TYPE).build());
        assertThrows(ServiceException.class, () -> service.resumeSync(91L, "PRODUCT"));
        when(runs.selectById(91L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.resumeSync(91L, TYPE));
        verifyNoInteractions(checkpoints, scheduler, jobs, beans, config);
    }

    @Test void checkpointRejectionAndBusyRunDoNotSchedule() {
        when(runs.selectById(91L)).thenReturn(ErpKingdeeSyncRunDO.builder().id(91L).syncType(TYPE).build());
        doThrow(new IllegalStateException("没有持久断点")).when(checkpoints).requireResumable(91L);
        assertThrows(ServiceException.class, () -> service.resumeSync(91L, TYPE));
        reset(checkpoints);
        when(beans.getBean(HANDLER)).thenReturn(mock(ErpKingdeeResumableSyncHandler.class));
        when(runs.selectRunningBySyncType(TYPE)).thenReturn(new ErpKingdeeSyncRunDO());
        assertThrows(ServiceException.class, () -> service.resumeSync(91L, TYPE));
        verifyNoInteractions(scheduler, jobs);
    }

    @Test void availabilityDistinguishesMissingCheckpointUnreadDataAndCompletionRetry() {
        var run = new ErpKingdeeSyncRunRespVO();
        run.setId(91L); run.setSyncType(TYPE); run.setTriggerType("FULL"); run.setStatus(30); run.setFailedCount(0);
        assertFalse(service.enrichResumeInfo(run).isResumeAvailable());
        assertTrue(run.getResumeUnavailableReason().contains("历史任务"));
        var cp = ErpKingdeeSyncCheckpointDO.builder().mode("FULL_UPDATE").syncType(TYPE).exhausted(false).resumeCount(2).build();
        when(checkpoints.get(91L)).thenReturn(cp);
        assertTrue(service.enrichResumeInfo(run).isResumeAvailable());
        assertEquals(2, run.getResumeCount());
        cp.setExhausted(true);
        assertTrue(service.enrichResumeInfo(run).isResumeAvailable());
        run.setFailedCount(1);
        assertFalse(service.enrichResumeInfo(run).isResumeAvailable());
        assertTrue(run.getResumeUnavailableReason().contains("坏记录"));
    }

    @Test void automaticMaterialOnlyOffersActionsForAnAutomaticCheckpoint() {
        var run = new ErpKingdeeSyncRunRespVO();
        run.setId(91L); run.setSyncType(TYPE); run.setTriggerType("AUTO"); run.setStatus(10);
        var cp = ErpKingdeeSyncCheckpointDO.builder().mode("AUTO_UPDATE").syncType(TYPE)
                .exhausted(false).resumeCount(1).build();
        when(checkpoints.get(91L)).thenReturn(cp);
        assertTrue(service.enrichResumeInfo(run).isPauseAvailable());
        run.setStatus(60);
        assertTrue(service.enrichResumeInfo(run).isResumeAvailable());
        cp.setMode("FULL_UPDATE");
        assertFalse(service.enrichResumeInfo(run).isResumeAvailable());
        run.setStatus(10);
        assertFalse(service.enrichResumeInfo(run).isPauseAvailable());
    }
}
