package cn.iocoder.yudao.module.dcc.service.file;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.framework.test.core.ut.BaseMockitoUnitTest;
import cn.iocoder.yudao.module.dcc.dal.dataobject.route.DccCategoryApprovalRouteDO;
import cn.iocoder.yudao.module.dcc.enums.DccControlledFileChangeTypeEnum;
import cn.iocoder.yudao.module.system.api.permission.PermissionApi;
import cn.iocoder.yudao.module.system.api.user.AdminUserApi;
import cn.iocoder.yudao.module.system.api.user.dto.AdminUserRespDTO;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.CONTROLLED_FILE_ROUTE_NOT_READY;
import static cn.iocoder.yudao.module.dcc.enums.ErrorCodeConstants.APPROVAL_POSITION_UPLOADER_MAPPING_INVALID;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;

class DccControlledFileRouteReadinessServiceTest extends BaseMockitoUnitTest {

    @org.junit.jupiter.api.BeforeEach void tenant() { TenantContextHolder.setTenantId(1L); }
    @org.junit.jupiter.api.AfterEach void clearTenant() { TenantContextHolder.clear(); }

    @Mock
    private DccControlledFileApprovalRouteAssigneeResolver routeAssigneeResolver;
    @Mock
    private AdminUserApi adminUserApi;
    @Mock
    private PermissionApi permissionApi;
    @Mock
    private DccElectronicSignatureAuthorizationService signatureAuthorizationService;
    @Mock
    private DccElectronicSignatureImageService signatureImageService;

    @InjectMocks
    private DccControlledFileRouteReadinessService service;

    @Test void externalRejectsMissingDuplicateAndSelfParticipants() {
        assertThrows(ServiceException.class, () -> service.evaluateExternal(10L,99L,List.of()));
        assertThrows(ServiceException.class, () -> service.evaluateExternal(10L,99L,List.of(101L,101L)));
        assertThrows(ServiceException.class, () -> service.evaluateExternal(10L,99L,List.of(99L)));
    }
    @Test void externalFreezesExplicitPeopleAndStillChecksTheirReadiness() {
        when(routeAssigneeResolver.resolveRouteForReadiness(10L,99L,null)).thenReturn(resolvedRoute(List.of(
            new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode(1,"MATRIX_REVIEW","会签",1,
                "DEPT",11L,List.of(11L),"ALL",100,true,List.of(103L)))));
        when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(user(101L,"测试会签人",Set.of())));
        when(permissionApi.hasAnyPermissions(101L,"dcc:controlled-file:review")).thenReturn(true);
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L,true));
        when(signatureImageService.requireActiveSnapshot(101L)).thenReturn(validImage());
        var route=service.evaluateExternal(10L,99L,List.of(101L)).requireReady();
        assertEquals("USER",route.nodes().get(0).candidateSourceType());
        assertEquals(List.of(101L),route.nodes().get(0).candidateSourceIds());
        assertEquals(List.of(101L),route.nodes().get(0).resolvedUserIds());
        org.mockito.Mockito.verify(adminUserApi).validateUserList(List.of(101L));
        for(var invalid:List.of(user(101L,"停用",Set.of(1L)).setStatus(1),
                user(101L,"异租户",Set.of(1L)).setTenantId(2L))) {
            when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(invalid));
            assertThrows(ServiceException.class,()->service.evaluateExternal(10L,99L,List.of(101L)).requireReady());
        }
        when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of());
        assertThrows(ServiceException.class,()->service.evaluateExternal(10L,99L,List.of(101L)).requireReady());
    }
    @Test void externalRejectsUnresolvableSelectedPersonBeforeResolvingRoute() {
        doThrow(new ServiceException(1,"不存在")).when(adminUserApi).validateUserList(List.of(101L));
        assertThrows(ServiceException.class,()->service.evaluateExternal(10L,99L,List.of(101L)));
        org.mockito.Mockito.verifyNoInteractions(routeAssigneeResolver);
    }
    @Test
    void evaluate_allowsAccountsWithoutPostsAndAggregatesPermissionAuthorizationAndImageBlockers() {
        when(routeAssigneeResolver.resolveRouteForReadiness(10L, 99L, null)).thenReturn(resolvedRoute(List.of(
                new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode(
                        1, "DOC_CONTROL_REVIEW", "文控审核", 1, "USER", 101L,
                        List.of(101L, 102L, 103L, 104L), "ALL", 100, true,
                        List.of(101L, 102L, 103L, 104L)))));
        when(adminUserApi.getUserList(List.of(101L, 102L, 103L, 104L))).thenReturn(List.of(
                user(101L, "无岗位", Set.of()),
                user(102L, "无权限", Set.of(12L)),
                user(103L, "未授权", Set.of(13L)),
                user(104L, "无签名图", Set.of(14L))));
        when(permissionApi.hasAnyPermissions(101L, "dcc:controlled-file:review")).thenReturn(true);
        when(permissionApi.hasAnyPermissions(102L, "dcc:controlled-file:review")).thenReturn(false);
        when(permissionApi.hasAnyPermissions(103L, "dcc:controlled-file:review")).thenReturn(true);
        when(permissionApi.hasAnyPermissions(104L, "dcc:controlled-file:review")).thenReturn(true);
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L, 102L, 103L, 104L)))
                .thenReturn(Map.of(101L, true, 102L, true, 103L, false, 104L, true));
        when(signatureImageService.requireActiveSnapshot(101L)).thenReturn(validImage());
        when(signatureImageService.requireActiveSnapshot(102L)).thenReturn(validImage());
        when(signatureImageService.requireActiveSnapshot(103L)).thenReturn(validImage());
        doThrow(new ServiceException(1_080_000_035, "signature image missing"))
                .when(signatureImageService).requireActiveSnapshot(104L);

        DccControlledFileRouteReadinessService.RouteReadinessEvaluation evaluation =
                service.evaluate(10L, 99L, List.of());

        assertThrows(ServiceException.class, evaluation::requireReady);
        assertEquals(List.of(
                        "APPROVER_STAGE_PERMISSION_MISSING",
                        "APPROVER_SIGNATURE_NOT_AUTHORIZED",
                        "APPROVER_SIGNATURE_IMAGE_INVALID"),
                evaluation.response().getBlockers().stream().map(blocker -> blocker.getReasonCode()).toList());
        assertEquals(List.of(102L, 103L, 104L),
                evaluation.response().getBlockers().stream().map(blocker -> blocker.getUserId()).toList());
    }

    @Test
    void evaluate_treatsMissingSignatureObjectAsImageBlockerInsteadOfServerError() {
        when(routeAssigneeResolver.resolveRouteForReadiness(10L, 99L, null)).thenReturn(resolvedRoute(List.of(
                new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode(
                        1, "DOC_CONTROL_REVIEW", "文控审核", 1, "USER", 101L,
                        List.of(101L), "ALL", 100, true, List.of(101L)))));
        when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(user(101L, "签名对象缺失", Set.of(12L))));
        when(permissionApi.hasAnyPermissions(101L, "dcc:controlled-file:review")).thenReturn(true);
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L, true));
        doThrow(NoSuchKeyException.builder().message("signature object missing").build())
                .when(signatureImageService).requireActiveSnapshot(101L);

        DccControlledFileRouteReadinessService.RouteReadinessEvaluation evaluation =
                service.evaluate(10L, 99L, List.of());

        assertThrows(ServiceException.class, evaluation::requireReady);
        assertEquals(List.of("APPROVER_SIGNATURE_IMAGE_INVALID"),
                evaluation.response().getBlockers().stream().map(blocker -> blocker.getReasonCode()).toList());
    }

    @Test
    void evaluate_submitterDepartmentLeaderMissingReturnsOrganizationBlocker() {
        doThrow(new ServiceException(APPROVAL_POSITION_UPLOADER_MAPPING_INVALID.getCode(),
                "Approval position runtime mapping failed: 编制人直接主管 requires a local department leader for the submitter"))
                .when(routeAssigneeResolver).resolveRouteForReadiness(10L, 99L, null);

        DccControlledFileRouteReadinessService.RouteReadinessEvaluation evaluation =
                service.evaluate(10L, 99L, List.of());

        assertThrows(ServiceException.class, evaluation::requireReady);
        assertEquals(1, evaluation.response().getBlockers().size());
        assertEquals("SUBMITTER_ORG_MAPPING_INVALID", evaluation.response().getBlockers().get(0).getReasonCode());
        assertTrue(evaluation.response().getBlockers().get(0).getMessage().contains("部门负责人"));
    }

    @Test
    void evaluate_actionRouteRejectsDeprecatedManualSignoffUsers() {
        ServiceException ex = assertThrows(ServiceException.class,
                () -> service.evaluate(10L, 99L, List.of(101L), DccControlledFileChangeTypeEnum.NEW.getCode()));

        assertEquals(CONTROLLED_FILE_ROUTE_NOT_READY.getCode(), ex.getCode());
        assertTrue(ex.getMessage().contains("不得手选会签人"));
    }

    private DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute resolvedRoute(
            List<DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode> nodes) {
        return new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRoute(
                DccCategoryApprovalRouteDO.builder().id(30L).categoryId(10L).versionNo(1).active(true).build(), nodes);
    }

    @Test void frozenRouteRejectsDisabledForeignOrMissingApproverEvenWithPostsAndSignatureEvidence() {
        var frozen=resolvedRoute(List.of(new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode(
                1,"MATRIX_REVIEW","会签",1,"DEPT",51L,List.of(51L,52L),"ALL",100,true,List.of(101L,101L))));
        when(permissionApi.hasAnyPermissions(101L,"dcc:controlled-file:review")).thenReturn(true);
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L,true));
        when(signatureImageService.requireActiveSnapshot(101L)).thenReturn(validImage());
        for(var account:List.of(user(101L,"停用",Set.of(10L)).setStatus(1),user(101L,"异租户",Set.of(10L)).setTenantId(122L))) {
            when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(account));
            var error=assertThrows(ServiceException.class,()->service.requireReadyResolvedRoute(frozen));
            assertEquals(CONTROLLED_FILE_ROUTE_NOT_READY.getCode(),error.getCode());
            assertTrue(error.getMessage().contains("已停用或不属于本租户"));
        }
        when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of());
        assertThrows(ServiceException.class,()->service.requireReadyResolvedRoute(frozen));
        org.mockito.Mockito.verifyNoInteractions(routeAssigneeResolver);
    }

    @Test void obsoleteRouteDoesNotRequireDccMenuPermissionsForResolvedParticipants() {
        var stages = List.of("SUPERVISOR_REVIEW", "MATRIX_REVIEW", "MATRIX_APPROVAL");
        var nodes = stages.stream().map(stage -> new DccControlledFileApprovalRouteAssigneeResolver.ResolvedRouteNode(
                stages.indexOf(stage), stage, stage, stages.indexOf(stage), "USER", 101L,
                List.of(101L), "ANY", null, false, List.of(101L))).toList();
        when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(user(101L, "部门负责人", Set.of(10L))));
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L, true));
        when(signatureImageService.requireActiveSnapshot(101L)).thenReturn(validImage());

        service.requireReadyObsoleteRoute(resolvedRoute(nodes));
        for (var stage : stages) service.requireReadyObsoleteParticipants(stage, List.of(101L));
        org.mockito.Mockito.verifyNoInteractions(permissionApi);
        assertThrows(ServiceException.class, () -> service.requireReadyResolvedRoute(resolvedRoute(nodes)));
    }

    @Test void obsoleteParticipantsStillRequireEnabledTenantAccountAndSignatureWithoutPosts() {
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L, true));
        when(signatureImageService.requireActiveSnapshot(101L)).thenReturn(validImage());
        for (var account : List.of(user(101L, "停用", Set.of(10L)).setStatus(1),
                user(101L, "异租户", Set.of(10L)).setTenantId(2L))) {
            when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(account));
            assertThrows(ServiceException.class, () -> service.requireReadyObsoleteParticipants("MATRIX_APPROVAL", List.of(101L)));
        }
        when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(user(101L, "审批人", Set.of())));
        service.requireReadyObsoleteParticipants("MATRIX_APPROVAL", List.of(101L));
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L, false));
        assertThrows(ServiceException.class, () -> service.requireReadyObsoleteParticipants("MATRIX_APPROVAL", List.of(101L)));
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L, true));
        when(signatureImageService.requireActiveSnapshot(101L)).thenReturn(null);
        assertThrows(ServiceException.class, () -> service.requireReadyObsoleteParticipants("MATRIX_APPROVAL", List.of(101L)));
        assertThrows(ServiceException.class, () -> service.requireReadyObsoleteParticipants("DOC_CONTROL_REVIEW", List.of(101L)));
        org.mockito.Mockito.verifyNoInteractions(permissionApi);
    }

    @Test void nativeTaskParticipantsNeedValidAccountsAndSignaturesButNoMenuRole() {
        when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(user(101L,"无角色审批人",Set.of())));
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L,true));
        when(signatureImageService.requireActiveSnapshot(101L)).thenReturn(validImage());
        service.requireReadyTaskParticipants("MATRIX_APPROVAL",List.of(101L));
        for(var invalid:List.of(user(101L,"停用",Set.of()).setStatus(1),user(101L,"其他租户",Set.of()).setTenantId(2L))) {
            when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of(invalid));
            assertThrows(ServiceException.class,()->service.requireReadyTaskParticipants("MATRIX_APPROVAL",List.of(101L)));
        }
        when(adminUserApi.getUserList(List.of(101L))).thenReturn(List.of());
        assertThrows(ServiceException.class,()->service.requireReadyTaskParticipants("MATRIX_APPROVAL",List.of(101L)));
        org.mockito.Mockito.verifyNoInteractions(permissionApi);
    }

    private AdminUserRespDTO user(Long id, String nickname, Set<Long> postIds) {
        return new AdminUserRespDTO().setId(id).setTenantId(1L).setStatus(0).setNickname(nickname).setPostIds(postIds);
    }

    @Test
    void participantWithGeneratableDefaultIsReadyBeforeFirstSigningWithoutReadingMissingImage() {
        when(permissionApi.hasAnyPermissions(101L, "dcc:controlled-file:review")).thenReturn(true);
        when(signatureAuthorizationService.getAuthorizationMap(List.of(101L))).thenReturn(Map.of(101L, true));
        when(signatureImageService.canInitializeDefaultSignatureImage(101L)).thenReturn(true);

        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
                service.requireReadyParticipants("DOC_CONTROL_REVIEW", List.of(101L)));

        org.mockito.Mockito.verify(signatureImageService, org.mockito.Mockito.never()).requireActiveSnapshot(101L);
        org.mockito.Mockito.verify(signatureImageService, org.mockito.Mockito.never()).requireSigningSnapshot(101L);
    }

    private DccElectronicSignatureImageSnapshot validImage() {
        return DccElectronicSignatureImageSnapshot.builder()
                .imageId(501L)
                .fileId(1501L)
                .sha256("valid-sha256")
                .imageStatus("ENABLED")
                .verifiedStatus("VALID")
                .build();
    }
}
