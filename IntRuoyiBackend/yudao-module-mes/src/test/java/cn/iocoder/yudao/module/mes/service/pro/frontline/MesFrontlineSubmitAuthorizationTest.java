package cn.iocoder.yudao.module.mes.service.pro.frontline;

import cn.iocoder.yudao.module.mes.service.pro.frontline.MesInternalReportingSettingService;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderDO;
import cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotDO;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderMapper;
import cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolActiveOrderProcessSnapshotMapper;
import cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesReportAllocationReleaseStateService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MesFrontlineSubmitAuthorizationTest {

    @Mock
    private MesFrontlineDeviceAccountContextService contextService;
    @Mock
    private MesProcessPoolActiveOrderMapper activeOrderMapper;
    @Mock
    private MesProcessPoolActiveOrderProcessSnapshotMapper processSnapshotMapper;
    @Mock
    private MesFrontlineSessionSnapshotService sessionSnapshotService;
    @Mock
    private MesReportAllocationReleaseStateService releaseStateService;
    @Mock
    private cn.iocoder.yudao.module.mes.dal.mysql.pro.workorder.MesProWorkOrderMapper workOrderMapper;

    private MesFrontlineSubmitAuthorizationServiceImpl submitAuthorizationService;
    @Mock
    private MesFrontlineSequenceGuard sequenceGuard;

    @Test
    void newSystemUserSubmissionDoesNotRequireActualEmployeeMenuPermission() {
        givenSnapshot(List.of(employee(10001L, "TPL-201-E1001")), List.of(device(501L)));
        assertDoesNotThrow(() -> submitAuthorizationService.authorize(command(10001L,10001L,501L,101L,1001L,201L,"TPL-201-E1001")));
        assertDoesNotThrow(() -> submitAuthorizationService.authorizeNewSubmission(10001L,"SYSTEM_USER"));
    }

    @Test
    void profileIdentityNeverUsesSystemAccountPermissionEvenWithNumericCollision() {
        assertDoesNotThrow(() -> submitAuthorizationService.authorizeNewSubmission(10001L,"MES_EMPLOYEE_PROFILE"));
    }

    @Test
    void newSubmissionStillRejectsMissingEmployeeAndInvalidIdentityDomain() {
        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeNewSubmission(null, "SYSTEM_USER"));
        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeNewSubmission(10001L, null));
        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeNewSubmission(10001L, "UNKNOWN"));
    }

    @BeforeEach
    void setUp() {
        submitAuthorizationService = new MesFrontlineSubmitAuthorizationServiceImpl(
                contextService, activeOrderMapper, processSnapshotMapper, sessionSnapshotService, releaseStateService);
        { org.springframework.test.util.ReflectionTestUtils.setField(submitAuthorizationService, "packagingAccess", org.mockito.Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesPackagingLeaderAccess.class)); }
        org.springframework.test.util.ReflectionTestUtils.setField(submitAuthorizationService, "workOrderMapper", workOrderMapper);
        org.springframework.test.util.ReflectionTestUtils.setField(submitAuthorizationService, "sequenceGuard", sequenceGuard);
        org.mockito.Mockito.lenient().when(workOrderMapper.selectByIdForUpdate(41L)).thenReturn(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder().id(41L).status(1).build());
    }

    @Test
    void shouldAuthorizeIdentityFromServerIssuedSnapshot() {
        MesFrontlineSubmitIdentityCommand command = command(10001L, 10001L, 501L,
                101L, 1001L, 201L, "TPL-201-E1001");
        givenSnapshot(List.of(employee(10001L, "TPL-201-E1001")), List.of(device(501L)));

        assertDoesNotThrow(() -> submitAuthorizationService.authorize(command));
    }

    @Test
    void shouldAuthorizeProcessWithoutSelectedDeviceWhenSnapshotHasNoDevice() {
        MesFrontlineSubmitIdentityCommand command = command(10001L, 10001L, null,
                101L, 1001L, 201L, "TPL-201-E1001");
        givenSnapshot(List.of(employee(10001L, "TPL-201-E1001")), List.of());

        assertDoesNotThrow(() -> submitAuthorizationService.authorize(command));
    }

    @Test
    void shouldRejectSignatureEmployeeDifferentFromActualEmployee() {
        MesFrontlineSubmitIdentityCommand command = command(10001L, 10002L, 501L,
                101L, 1001L, 201L, "TPL-201-E1001");

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorize(command));
    }

    @Test
    void shouldRejectProcessOutsideSnapshot() {
        MesFrontlineSubmitIdentityCommand command = command(10001L, 10001L, 501L,
                199L, 1991L, 299L, "TPL-299-E1001");
        givenSnapshot(List.of(employee(10001L, "TPL-201-E1001")), List.of(device(501L)));

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorize(command));
    }

    @Test
    void shouldRejectEmployeeOutsideSnapshot() {
        MesFrontlineSubmitIdentityCommand command = command(20001L, 20001L, 501L,
                101L, 1001L, 201L, "TPL-201-E2001");
        givenSnapshot(List.of(employee(10001L, "TPL-201-E1001")), List.of(device(501L)));

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorize(command));
    }

    @Test
    void shouldRejectTemplateDifferentFromEmployeeSnapshot() {
        MesFrontlineSubmitIdentityCommand command = command(10001L, 10001L, 501L,
                101L, 1001L, 201L, "TPL-CHANGED");
        givenSnapshot(List.of(employee(10001L, "TPL-201-E1001")), List.of(device(501L)));

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorize(command));
    }

    @Test
    void shouldRejectDeviceOutsideSnapshot() {
        MesFrontlineSubmitIdentityCommand command = command(10001L, 10001L, 999L,
                101L, 1001L, 201L, "TPL-201-E1001");
        givenSnapshot(List.of(employee(10001L, "TPL-201-E1001")), List.of(device(501L)));

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorize(command));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(ints = {1, 2})
    void shouldAuthorizeValidActiveOrderWithFrozenProcessSnapshot(int workOrderStatus) {
        when(workOrderMapper.selectByIdForUpdate(41L)).thenReturn(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder()
                        .id(41L).status(workOrderStatus).build());
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(81L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3001L).workOrderId(41L)
                        .routeId(21L).routeVersionId(61L).activeStatus("ACTIVE").businessStatus("ACTIVE").build());
        when(processSnapshotMapper.selectByActiveOrderAndProcess(81L, 71L, 31L)).thenReturn(
                activeOrderProcessSnapshot(81L, 41L, 21L, 61L, 71L, 31L));

        assertDoesNotThrow(() -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, null));
        org.mockito.Mockito.verify(sequenceGuard).requireAllowed(
                org.mockito.ArgumentMatchers.argThat(order -> order.getId().equals(81L)),
                org.mockito.ArgumentMatchers.eq(71L));
    }

    @Test
    void updatedOrderRejectsAnOpenSessionFromThePreviousRouteVersion() {
        when(workOrderMapper.selectByIdForUpdate(41L)).thenReturn(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder().id(41L).status(1).build());
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(81L)).thenReturn(MesProcessPoolActiveOrderDO.builder().id(81L)
                .leaderUserId(3001L).workOrderId(41L).routeId(21L).routeVersionId(62L).activeStatus("ACTIVE").businessStatus("ACTIVE").build());
        when(processSnapshotMapper.selectByActiveOrderAndProcess(81L, 71L, 31L)).thenReturn(
                activeOrderProcessSnapshot(81L, 41L, 21L, 62L, 71L, 31L).setPublishedRouteProcessId(72L)
                        .setProductionConfigSnapshotSha256("new"));
        var session = org.mockito.Mockito.mock(MesFrontlineProductionSubmitContext.class);
        when(session.activeOrderProcessSnapshotId()).thenReturn(7001L);
        when(session.productionConfigSnapshotSha256()).thenReturn("old", "new");
        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, session));
        assertDoesNotThrow(() -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, session));
    }

    @Test
    void mappedStepCannotUseAnotherOrderOrAnOutdatedMappingForTheSameProcess() {
        var setting = org.mockito.Mockito.mock(MesInternalReportingSettingService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(submitAuthorizationService, "internalReporting", setting);
        org.mockito.Mockito.lenient().when(setting.isEnabled()).thenReturn(true);
        when(workOrderMapper.selectByIdForUpdate(41L)).thenReturn(
                cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder().id(41L).status(1).build());
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(81L)).thenReturn(MesProcessPoolActiveOrderDO.builder().id(81L)
                .leaderUserId(3001L).workOrderId(41L).routeId(21L).routeVersionId(61L).activeStatus("ACTIVE").businessStatus("ACTIVE").build());
        String piece = """
                {"internalProcessMapping":{"mode":"PIECE","names":["压活塞","点胶"]}}
                """;
        var snapshot = activeOrderProcessSnapshot(81L, 41L, 21L, 61L, 71L, 31L)
                .setProductionConfigSnapshotJson(piece).setProductionConfigSnapshotSha256("current");
        when(processSnapshotMapper.selectByActiveOrderAndProcess(81L, 71L, 31L)).thenReturn(snapshot);
        var session = org.mockito.Mockito.mock(MesFrontlineProductionSubmitContext.class);
        when(session.productionConfigSnapshotJson()).thenReturn(piece);
        when(session.activeOrderProcessSnapshotId()).thenReturn(7002L, 7001L);
        when(session.productionConfigSnapshotSha256()).thenReturn("old", "current");

        org.junit.jupiter.api.function.Executable submit = () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, session);
        assertThrows(ServiceException.class, submit);
        assertThrows(ServiceException.class, submit);
        assertDoesNotThrow(submit);
        snapshot.setProductionConfigSnapshotJson("{}").setProductionConfigSnapshotSha256("removed");
        assertThrows(ServiceException.class, submit);
    }

    @Test
    void shouldRejectSelectedActiveOrderProcessThatIsNotFrozenByOrder() {
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(81L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3001L).workOrderId(41L)
                        .routeId(21L).routeVersionId(61L).activeStatus("ACTIVE").businessStatus("ACTIVE").build());

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 9908090160L, 31L, null));
    }

    @Test
    void shouldRejectSelectedActiveOrderThatIsNoLongerActiveForResponsibleLeader() {
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(81L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3001L).workOrderId(41L)
                        .routeId(21L).activeStatus("REMOVED").build());

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, null));
    }

    @Test
    void shouldRejectCompletedActiveOrderBeforeProductionSubmit() {
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(81L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3001L).workOrderId(41L)
                        .routeId(21L).routeVersionId(61L).activeStatus("ACTIVE")
                        .businessStatus("COMPLETED").build());

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, null));
    }

    @Test
    void shouldRejectReleaseApplicationLockedActiveOrderBeforeProductionSubmit() {
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(81L)).thenReturn(
                MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3001L).workOrderId(41L)
                        .routeId(21L).routeVersionId(61L).activeStatus("ACTIVE")
                        .businessStatus("ACTIVE").build());
        when(releaseStateService.isReleaseApplicationLockedForUpdate(81L)).thenReturn(true);

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, null));
    }

    @Test
    void shouldRejectDifferentActiveOrderEvenWhenItBelongsToTheSameWorkOrder() {
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(82L)).thenReturn(null);

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 82L, 41L, 21L, 71L, 31L, null));
    }

    @Test
    void shouldRejectActiveOrderWhenLeaderWorkOrderOrRouteDoesNotMatch() {
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        when(activeOrderMapper.selectByIdForUpdate(81L))
                .thenReturn(MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3002L).workOrderId(41L)
                        .routeId(21L).activeStatus("ACTIVE").businessStatus("ACTIVE").build())
                .thenReturn(MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3001L).workOrderId(42L)
                        .routeId(21L).activeStatus("ACTIVE").businessStatus("ACTIVE").build())
                .thenReturn(MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3001L).workOrderId(41L)
                        .routeId(22L).activeStatus("ACTIVE").businessStatus("ACTIVE").build());

        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, null));
        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, null));
        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(
                9001L, 81L, 41L, 21L, 71L, 31L, null));
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"missing", "canceled", "draft", "invalid", "released", "frozen", "foreign"})
    void refusesNewProductionFromStaleConfirmedWorkOrderContext(String state) {
        when(contextService.resolveResponsibleLeaderUserId(9001L)).thenReturn(3001L);
        var active = MesProcessPoolActiveOrderDO.builder().id(81L).leaderUserId(3001L).workOrderId(41L)
                .routeId(21L).routeVersionId(61L).activeStatus("ACTIVE").businessStatus("ACTIVE").build();
        active.setTenantId(1L);
        when(activeOrderMapper.selectByIdForUpdate(81L)).thenReturn(active);
        var order = cn.iocoder.yudao.module.mes.dal.dataobject.pro.workorder.MesProWorkOrderDO.builder()
                .id(41L).status(state.equals("canceled") ? 3 : state.equals("draft") ? 0 : state.equals("invalid") ? 4 : state.equals("released") ? 2 : 1).build();
        order.setTenantId(state.equals("foreign") ? 2L : 1L);
        if (state.equals("released")) order.setReleaseDecisionId(9L);
        if (state.equals("frozen")) order.setTemporaryFrozen(true);
        when(workOrderMapper.selectByIdForUpdate(41L)).thenReturn(state.equals("missing") ? null : order);
        assertThrows(ServiceException.class, () -> submitAuthorizationService.authorizeActiveOrder(9001L,81L,41L,21L,71L,31L, null));
        org.mockito.Mockito.verifyNoInteractions(processSnapshotMapper);
    }

    private void givenSnapshot(List<MesFrontlineEmployeeSwitchResult> employees,
                               List<MesFrontlineTeamDeviceOption> devices) {
        MesFrontlineSessionSnapshotContent content = new MesFrontlineSessionSnapshotContent(
                1L, 9001L, 101L, 1001L, 201L, 301L, employees, devices, List.of(), List.of(),
                new MesFrontlineProductionSubmitContext(null, null, null, null,
                        101L, 1001L, 201L, 301L, null, 9001L, null, null, null));
        when(sessionSnapshotService.require("snapshot-001", "hash-001", 9001L))
                .thenReturn(new MesFrontlineSessionSnapshot("snapshot-001", "hash-001", content));
    }

    private static MesFrontlineSubmitIdentityCommand command(Long actualEmployeeId, Long signatureEmployeeId,
                                                             Long deviceId, Long routeId, Long routeProcessId,
                                                             Long processId, String templateNo) {
        return new MesFrontlineSubmitIdentityCommand(9001L, actualEmployeeId, signatureEmployeeId,
                deviceId, 301L, routeId, routeProcessId, processId, templateNo, "snapshot-001", "hash-001", "SYSTEM_USER");
    }

    private static MesFrontlineEmployeeSwitchResult employee(Long actualEmployeeId, String templateNo) {
        return new MesFrontlineEmployeeSwitchResult(9001L, actualEmployeeId, 101L, 1001L, 201L, false,
                new MesFrontlineTemplateDescriptor(templateNo, "BATCH_RECORD", 1001L, 201L, actualEmployeeId), "SYSTEM_USER");
    }

    private static MesFrontlineTeamDeviceOption device(Long deviceId) {
        return new MesFrontlineTeamDeviceOption(deviceId, "D-" + deviceId, "Device " + deviceId,
                "ENABLED", List.of());
    }

    private static MesProcessPoolActiveOrderProcessSnapshotDO activeOrderProcessSnapshot(
            Long activeOrderId, Long workOrderId, Long routeId, Long routeVersionId,
            Long routeProcessId, Long processId) {
        return MesProcessPoolActiveOrderProcessSnapshotDO.builder()
                .id(7001L)
                .activeOrderId(activeOrderId)
                .workOrderId(workOrderId)
                .routeId(routeId)
                .routeVersionId(routeVersionId)
                .routeProcessId(routeProcessId)
                .processId(processId)
                .build();
    }

}
