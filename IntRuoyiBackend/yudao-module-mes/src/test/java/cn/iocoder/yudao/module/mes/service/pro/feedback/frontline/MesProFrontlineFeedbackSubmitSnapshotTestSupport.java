package cn.iocoder.yudao.module.mes.service.pro.feedback.frontline;

import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProductionSubmitContext;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSessionSnapshot;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSessionSnapshotContent;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitAuthorizationService;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitIdentityCommand;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineSubmitIdentityTrace;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDefectReasonOption;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineDeviceParameterOption;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineProcessMaterial;
import cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineTeamDeviceOption;
import org.mockito.Mockito;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;

final class MesProFrontlineFeedbackSubmitSnapshotTestSupport {
    static void stubAuthenticatedResources(MesProFrontlineFeedbackSubmitServiceImpl service,
            MesProductionAuthenticatedSignatureService productionSignatures) {
        var capacity = Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityCapacityService.class);
        Mockito.lenient().when(capacity.evaluate(any())).thenReturn(
                new cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityCapacityService.Capacity(
                        null, java.math.BigDecimal.ZERO, java.math.BigDecimal.ONE, java.math.BigDecimal.ONE, new java.math.BigDecimal("1000000")));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"quantityCapacityService",capacity);
        org.springframework.test.util.ReflectionTestUtils.setField(service, "sqlSessionTemplate",
                Mockito.mock(org.mybatis.spring.SqlSessionTemplate.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"quantityDrafts",Mockito.mock(
                cn.iocoder.yudao.module.mes.service.pro.processpool.team.MesProductionQuantityDraftService.class));
        var system = Mockito.mock(cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi.class);
        var employee = Mockito.mock(cn.iocoder.yudao.module.system.api.signature.SignatureAuthenticationApi.class);
        Mockito.lenient().when(system.identityDomain()).thenReturn("SYSTEM_USER");
        Mockito.lenient().when(employee.identityDomain()).thenReturn("MES_EMPLOYEE_PROFILE");
        Mockito.lenient().when(system.lockAndRevalidate(any(), any())).thenAnswer(i -> i.getArgument(0));
        Mockito.lenient().when(employee.lockAndRevalidate(any(), any())).thenAnswer(i -> i.getArgument(0));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"signatureIdentities",List.of(system,employee));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"signatureAuthority",
                Mockito.mock(cn.iocoder.yudao.module.system.api.permission.ApprovalAuthorityApi.class));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"signatureClock",
                java.time.Clock.fixed(java.time.Instant.parse("2026-10-10T01:00:00Z"),java.time.ZoneOffset.UTC));
        org.springframework.test.util.ReflectionTestUtils.setField(service,"productionSignatures",productionSignatures);
        var evidence=Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProductionSignatureEvidenceService.class);
        Mockito.lenient().when(evidence.isValidForEvent(any())).thenReturn(true);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"productionReplayEvidence",evidence);
        org.springframework.test.util.ReflectionTestUtils.setField(service,"productionReplayEvents",
                Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper.class));
    }

    /** These business-rule unit tests start at the authenticated executor; facade/auth tests are separate. */
    static cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitRespVO submit(
            MesProFrontlineFeedbackSubmitServiceImpl service,
            cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.vo.frontline.MesProFrontlineFeedbackSubmitReqVO request) {
        Long operator=cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
        // Invalid input tests must reach the executor's original context validation first.
        var signer=new cn.iocoder.yudao.module.system.api.signature.dto.AuthenticatedSigner(1L,
                request.getSignatureIdentityDomain()==null?"SYSTEM_USER":request.getSignatureIdentityDomain(),
                request.getSignatureEmployeeId()==null?1L:request.getSignatureEmployeeId(),operator==null?1L:operator,
                "b8bd392c-08e8-4a44-94b4-bf58c0448888",1L,
                cn.hutool.crypto.digest.DigestUtil.sha256Hex(request.getProcessPoolSubmissionIdempotencyKey()));
        var events=(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.MesProProcessPoolEventMapper)
                org.springframework.test.util.ReflectionTestUtils.getField(service,"productionReplayEvents");
        var event=new cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.MesProProcessPoolEventDO();
        event.setId(801L);event.setRawPayload(cn.iocoder.yudao.framework.common.util.json.JsonUtils.toJsonString(
                java.util.Map.of(MesProductionSubmitRequestIdentity.RAW_KEY,java.util.Map.of(
                        "version",MesProductionSubmitRequestIdentity.VERSION,"hash",MesProductionSubmitRequestIdentity.hash(request)))));
        Mockito.lenient().when(events.selectById(Mockito.anyLong())).thenReturn(event);
        return service.submitAuthenticated(request,signer);
    }

    private MesProFrontlineFeedbackSubmitSnapshotTestSupport() {
    }

    static void stubAuditIdentity(Object service) {
        var profiles = Mockito.mock(cn.iocoder.yudao.module.mes.dal.mysql.pro.processpool.team.MesProcessPoolTeamEmployeeProfileMapper.class);
        var users = Mockito.mock(cn.iocoder.yudao.module.system.api.user.AdminUserApi.class);
        // Fixture follows each real authorization result instead of accepting client display text.
        var resolver = Mockito.mock(cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineAuditIdentity.class);
        Mockito.lenient().when(resolver.production(any(), any())).thenAnswer(invocation -> {
            MesFrontlineSubmitIdentityTrace identity = invocation.getArgument(0);
            Long id = identity.actualEmployeeId();
            Mockito.when(profiles.selectList(Mockito.<com.baomidou.mybatisplus.core.conditions.Wrapper<cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO>>any())).thenReturn(List.of(
                    cn.iocoder.yudao.module.mes.dal.dataobject.pro.processpool.team.MesProcessPoolTeamEmployeeProfileDO.builder()
                            .id(id + 100000).systemUserId(id).enabled(true).build()));
            Mockito.when(users.getUser(id)).thenReturn(new cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO()
                    .setId(id).setStatus(0).setUsername("employee." + id).setNickname("正式员工" + id));
            return new cn.iocoder.yudao.module.mes.service.pro.frontline.MesFrontlineAuditIdentity(profiles, users)
                    .production(identity, "SYSTEM_USER");
        });
        org.springframework.test.util.ReflectionTestUtils.setField(service, "auditIdentity", resolver);
    }

    static void stubAuthorization(MesFrontlineSubmitAuthorizationService authorizationService) {
        stubAuthorization(authorizationService, List.of(
                outputMaterial(501L, "A001", "弹簧"),
                outputMaterial(502L, "A002", "杠杆")));
    }

    static void stubAuthorization(MesFrontlineSubmitAuthorizationService authorizationService,
                                  List<MesFrontlineProcessMaterial> materials) {
        stubAuthorization(authorizationService, materials, "{}");
    }

    static void stubAuthorization(MesFrontlineSubmitAuthorizationService authorizationService,
                                  List<MesFrontlineProcessMaterial> materials, String productionConfig) {
        Mockito.lenient().doAnswer(invocation -> {
            MesFrontlineSubmitIdentityCommand command = invocation.getArgument(0);
            MesFrontlineSessionSnapshotContent content = new MesFrontlineSessionSnapshotContent(
                    1L, command.loginUserId(), command.routeId(), command.routeProcessId(), command.processId(),
                    command.workstationId(), List.of(), List.of(
                    new MesFrontlineTeamDeviceOption(501L, "PT-A-03", "压力泵", "ACTIVE",
                            "DEFAULT", "SINGLE", List.of(new MesFrontlineDeviceParameterOption(
                            "pressure", "压力", "MPa", new java.math.BigDecimal("20"),
                            new java.math.BigDecimal("40"), new java.math.BigDecimal("30"),
                            "DECIMAL", "20-40MPa", List.of(), null, 0)))),
                    List.of(new MesFrontlineDefectReasonOption(8301L, "LOSS", "LOSS-001", "正常损耗"),
                            new MesFrontlineDefectReasonOption(8302L, "LOSS", "LOSS-002", "划伤"),
                            MesFrontlineDefectReasonOption.OTHER_LOSS),
                    materials,
                    new MesFrontlineProductionSubmitContext(null, null, null, null, command.routeId(),
                            command.routeProcessId(), command.processId(), command.workstationId(), null, null,
                            null, null, null, 501L, null, "FROZEN", null, null, productionConfig,
                            cn.hutool.crypto.digest.DigestUtil.sha256Hex(productionConfig)));
            MesFrontlineSessionSnapshot snapshot = new MesFrontlineSessionSnapshot(
                    command.frontlineSessionSnapshotId(), command.frontlineSessionSnapshotHash(), content);
            return new MesFrontlineSubmitIdentityTrace(command.loginUserId(), command.actualEmployeeId(),
                    command.signatureEmployeeId(), command.deviceId(), command.workstationId(), command.routeId(),
                    command.routeProcessId(), command.processId(), command.templateNo(),
                    command.frontlineSessionSnapshotId(), command.frontlineSessionSnapshotHash(), snapshot);
        }).when(authorizationService).authorize(any());
    }

    static void stubAuthorizationWithInputEvidence(MesFrontlineSubmitAuthorizationService authorizationService) {
        List<MesFrontlineProcessMaterial> materials = new java.util.ArrayList<>();
        materials.add(new MesFrontlineProcessMaterial(503L, "A003", "输入原料", null,
                MesFrontlineProcessMaterial.ROLE_INPUT, null, List.of(),
                null, null, null, List.of(), List.of(), List.of(), null, null, null, "A", "支"));
        materials.add(outputMaterial(501L, "A001", "弹簧"));
        materials.add(outputMaterial(502L, "A002", "杠杆"));
        stubAuthorization(authorizationService, List.copyOf(materials));
    }

    private static MesFrontlineProcessMaterial outputMaterial(Long id, String code, String name) {
        return new MesFrontlineProcessMaterial(id, code, name, null, MesFrontlineProcessMaterial.ROLE_OUTPUT,
                java.math.BigDecimal.ONE, List.of(), null, null, null, List.of(), List.of(), List.of(), null,
                java.math.BigDecimal.ONE, new java.math.BigDecimal("1000"));
    }

}
