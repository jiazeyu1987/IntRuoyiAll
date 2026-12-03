package cn.iocoder.yudao.module.mes.service.pro.processpool.team;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolWorkOrderAbnormalDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationMapper;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderReleaseApplicationDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolWorkOrderAbnormalMapper;
import cn.iocoder.yudao.module.mes.enums.ErrorCodeConstants;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class MesWorkOrderAbnormalReportServiceTest {

    @Mock
    private MesProcessPoolWorkOrderAbnormalMapper abnormalMapper;
    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesWorkOrderAbnormalStateService abnormalStateService;
    @Mock
    private MesProcessPoolActiveOrderReleaseApplicationMapper applicationMapper;
    @Mock
    private MesPackagingLeaderAccess packagingAccess;

    private MesWorkOrderAbnormalReportService service;

    @BeforeEach
    void setUp() {
        service = new MesWorkOrderAbnormalReportServiceImpl(abnormalMapper, activeOrderMapper, abnormalStateService, applicationMapper, packagingAccess);
    }

    @Test
    void shouldMarkAndReportCurrentLeaderActiveOrderWithDescriptionOnly() {
        whenInsertId(8101L);
        when(activeOrderMapper.selectByIdForUpdate(7001L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(7001L).leaderUserId(3001L).workOrderId(5001L)
                        .activeStatus("ACTIVE").build());

        Long abnormalId = service.markAndReport(MesWorkOrderAbnormalReportReqBO.builder()
                .activeOrderId(7001L)
                .markerUserId(3001L)
                .abnormalDescription("设备停机，影响工单交付")
                .build());

        assertEquals(8101L, abnormalId);
        ArgumentCaptor<MesProcessPoolWorkOrderAbnormalDO> captor =
                ArgumentCaptor.forClass(MesProcessPoolWorkOrderAbnormalDO.class);
        verify(abnormalMapper).insert(captor.capture());
        MesProcessPoolWorkOrderAbnormalDO abnormal = captor.getValue();
        assertEquals(5001L, abnormal.getWorkOrderId());
        assertNull(abnormal.getRouteProcessId());
        assertNull(abnormal.getProcessId());
        assertNull(abnormal.getSourceEventId());
        assertEquals("ACTIVE_ORDER_ABNORMAL", abnormal.getAbnormalReasonCode());
        assertEquals("设备停机，影响工单交付", abnormal.getAbnormalDescription());
        assertEquals(MesProcessPoolWorkOrderAbnormalDO.REPORT_STATUS_REPORTED, abnormal.getReportStatus());
        assertEquals(3001L, abnormal.getMarkerUserId());
        assertEquals(3001L, abnormal.getReporterUserId());
        assertNotNull(abnormal.getMarkedAt());
        assertNotNull(abnormal.getReportedAt());
    }

    @Test
    void shouldRejectDuplicateOpenAbnormalForActiveOrder() {
        when(activeOrderMapper.selectByIdForUpdate(7001L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(7001L).leaderUserId(3001L).workOrderId(5001L)
                        .activeStatus("ACTIVE").build());
        when(abnormalStateService.hasOpenAbnormal(5001L)).thenReturn(true);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.markAndReport(
                MesWorkOrderAbnormalReportReqBO.builder()
                        .activeOrderId(7001L)
                        .markerUserId(3001L)
                        .abnormalDescription("设备停机")
                        .build()));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_WORK_ORDER_ABNORMAL_OPEN_EXISTS.getCode(), ex.getCode());
    }

    @Test
    void shouldRejectStaleActiveOrderIdBeforeUsingWorkOrderIdentity() {
        when(activeOrderMapper.selectByIdForUpdate(7001L)).thenReturn(null);

        ServiceException ex = assertThrows(ServiceException.class, () -> service.markAndReport(
                MesWorkOrderAbnormalReportReqBO.builder()
                        .activeOrderId(7001L)
                        .markerUserId(3001L)
                        .abnormalDescription("设备停机")
                        .build()));

        assertEquals(ErrorCodeConstants.PRO_PROCESS_POOL_ACTIVE_ORDER_NOT_EXISTS.getCode(), ex.getCode());
        assertEquals("班组活跃订单不存在：7001", ex.getMessage());
    }

    @ParameterizedTest
    @ValueSource(strings = {"NONCONFORMANCE_VOID", "NONCONFORMANCE_REWORK"})
    void shouldRejectQaClosedOriginalCycleBeforeAnyAbnormalWrite(String status) {
        when(activeOrderMapper.selectByIdForUpdate(7001L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(7001L).leaderUserId(3001L).workOrderId(5001L)
                        .activeStatus("ACTIVE").build());
        when(applicationMapper.selectLatestByActiveOrderId(7001L)).thenReturn(
                MesProcessPoolActiveOrderReleaseApplicationDO.builder().id(9001L).activeOrderId(7001L)
                        .applicationStatus(status).build());

        ServiceException ex = assertThrows(ServiceException.class, () -> service.markAndReport(
                MesWorkOrderAbnormalReportReqBO.builder().activeOrderId(7001L).markerUserId(3001L)
                        .abnormalDescription("不得向QA已关闭原周期写入").build()));

        assertEquals(409, ex.getCode());
        verifyNoInteractions(abnormalMapper, abnormalStateService);
    }

    @Test
    void shouldAllowNewReworkCycleWithNoOwnReleaseApplication() {
        whenInsertId(8102L);
        when(activeOrderMapper.selectByIdForUpdate(7002L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(7002L).leaderUserId(3001L).workOrderId(5001L)
                        .activeStatus("ACTIVE").build());
        assertEquals(8102L, service.markAndReport(MesWorkOrderAbnormalReportReqBO.builder()
                .activeOrderId(7002L).markerUserId(3001L).abnormalDescription("新返工周期实际异常").build()));
        verify(applicationMapper).selectLatestByActiveOrderId(7002L);
    }

    private void whenInsertId(Long id) {
        org.mockito.Mockito.when(abnormalMapper.insert(any(MesProcessPoolWorkOrderAbnormalDO.class)))
                .thenAnswer(invocation -> {
                    invocation.getArgument(0, MesProcessPoolWorkOrderAbnormalDO.class).setId(id);
                    return 1;
                });
    }

    @Test
    void packagingLeaderCanReportAcrossTeamsWithActualReporterRecorded() {
        var order = MesProcessPoolActiveOrderDO.builder().id(7001L).leaderUserId(3001L)
                .workOrderId(5001L).activeStatus("ACTIVE").build();
        when(activeOrderMapper.selectByIdForUpdate(7001L)).thenReturn(order);
        when(packagingAccess.canAccess(3002L, order)).thenReturn(true);
        whenInsertId(8103L);

        assertEquals(8103L, service.markAndReport(MesWorkOrderAbnormalReportReqBO.builder()
                .activeOrderId(7001L).markerUserId(3002L).abnormalDescription(" 包装设备故障 ").build()));

        var saved = ArgumentCaptor.forClass(MesProcessPoolWorkOrderAbnormalDO.class);
        verify(abnormalMapper).insert(saved.capture());
        assertEquals(3002L, saved.getValue().getMarkerUserId());
        assertEquals(3002L, saved.getValue().getReporterUserId());
        assertEquals("包装设备故障", saved.getValue().getAbnormalDescription());
        assertEquals(3001L, order.getLeaderUserId());
    }

    @Test
    void unrelatedLeaderCannotReportAcrossTeams() {
        when(activeOrderMapper.selectByIdForUpdate(7001L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(7001L).leaderUserId(3001L)
                        .workOrderId(5001L).activeStatus("ACTIVE").build());
        assertThrows(ServiceException.class, () -> service.markAndReport(MesWorkOrderAbnormalReportReqBO.builder()
                .activeOrderId(7001L).markerUserId(3002L).abnormalDescription("设备故障").build()));
        verifyNoInteractions(abnormalMapper, abnormalStateService, applicationMapper);
    }

    @ParameterizedTest
    @ValueSource(strings = {"NONCONFORMANCE_VOID", "NONCONFORMANCE_REWORK"})
    void packagingLeaderCannotReportQaClosedCycle(String status) {
        var order = MesProcessPoolActiveOrderDO.builder().id(7001L).leaderUserId(3001L)
                .workOrderId(5001L).activeStatus("ACTIVE").build();
        when(activeOrderMapper.selectByIdForUpdate(7001L)).thenReturn(order);
        when(packagingAccess.canAccess(3002L, order)).thenReturn(true);
        when(applicationMapper.selectLatestByActiveOrderId(7001L)).thenReturn(
                MesProcessPoolActiveOrderReleaseApplicationDO.builder().applicationStatus(status).build());
        assertThrows(ServiceException.class, () -> service.markAndReport(MesWorkOrderAbnormalReportReqBO.builder()
                .activeOrderId(7001L).markerUserId(3002L).abnormalDescription("设备故障").build()));
        verifyNoInteractions(abnormalMapper, abnormalStateService);
    }

    @Test
    void packagingLeaderCannotReportInactiveOrder() {
        var order = MesProcessPoolActiveOrderDO.builder().id(7001L).leaderUserId(3001L)
                .workOrderId(5001L).activeStatus("REMOVED").build();
        when(activeOrderMapper.selectByIdForUpdate(7001L)).thenReturn(order);
        when(packagingAccess.canAccess(3002L, order)).thenReturn(true);
        assertThrows(ServiceException.class, () -> service.markAndReport(MesWorkOrderAbnormalReportReqBO.builder()
                .activeOrderId(7001L).markerUserId(3002L).abnormalDescription("设备故障").build()));
        verifyNoInteractions(abnormalMapper, abnormalStateService, applicationMapper);
    }
}
