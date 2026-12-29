package cn.iocoder.yudao.module.dcc.registrationcertificate;

import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.iocoder.yudao.framework.common.pojo.CommonResult;
import cn.iocoder.yudao.framework.common.pojo.PageParam;
import cn.iocoder.yudao.framework.common.pojo.PageResult;
import cn.iocoder.yudao.module.dcc.controller.admin.projectcode.vo.DccProjectCodePageReqVO;
import cn.iocoder.yudao.module.dcc.dal.dataobject.projectcode.DccProjectCodeDO;
import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.DccRegistrationCertificateUploadController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadCompanyRespVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadEntrustedEnterpriseRespVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload.vo.DccRegistrationCertificateUploadSubmitReqVO;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadCommand;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.DccRegistrationCertificateUploadSubmitResult;
import cn.iocoder.yudao.module.dcc.service.projectcode.DccProjectCodeService;
import cn.iocoder.yudao.module.mdm.api.enterprise.dto.MdmEnterpriseRespDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;

import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DccRegistrationCertificateUploadControllerTest {

    // 上传角色与该操作的专用权限均可进入，其他角色或无关权限不能代替。
    static void assertUploadGuard(String expression, String permission) {
        String role = "dcc_registration_certificate_upload";
        assertEquals("@ss.hasRole('" + role + "') or @ss.hasPermission('" + permission + "')", expression);
        var guard = new org.springframework.expression.spel.standard.SpelExpressionParser()
                .parseExpression(expression);
        for (boolean hasRole : List.of(false, true)) {
            for (boolean hasPermission : List.of(false, true)) {
                var security = mock(cn.iocoder.yudao.framework.security.core.service.SecurityFrameworkService.class);
                when(security.hasRole(role)).thenReturn(hasRole);
                when(security.hasPermission(permission)).thenReturn(hasPermission);
                var context = new org.springframework.expression.spel.support.StandardEvaluationContext();
                context.setBeanResolver((evaluationContext, name) -> {
                    assertEquals("ss", name);
                    return security;
                });
                assertEquals(hasRole || hasPermission, guard.getValue(context, Boolean.class));
            }
        }
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", " PROJECT "})
    void projectCandidatesIncludeMatchesBeyondFirstTwenty(String keyword) {
        var uploadService = mock(DccRegistrationCertificateUploadService.class);
        var projectService = mock(DccProjectCodeService.class);
        var controller = new DccRegistrationCertificateUploadController(uploadService,
                mock(DccRegistrationCertificateApprovalService.class), projectService);
        var projects = java.util.stream.LongStream.rangeClosed(1, 25).mapToObj(id -> {
            var project = new DccProjectCodeDO();
            project.setId(id);
            project.setProjectCode("PROJECT-" + id);
            project.setProjectName("项目" + id);
            return project;
        }).toList();
        when(projectService.getProjectCodePage(org.mockito.ArgumentMatchers.eq(22L), any(DccProjectCodePageReqVO.class))).thenAnswer(invocation -> {
            DccProjectCodePageReqVO query = invocation.getArgument(1);
            assertEquals("ENABLE", query.getStatus());
            assertEquals(keyword == null || keyword.isBlank() ? null : keyword.trim(), query.getKeyword());
            var rows = PageParam.PAGE_SIZE_NONE.equals(query.getPageSize())
                    ? projects : projects.subList(0, Math.min(query.getPageSize(), projects.size()));
            return new PageResult<>(rows, (long) projects.size());
        });
        when(uploadService.rejectedCertificateId(11L, 22L, null)).thenReturn(null);


        TenantContextHolder.setTenantId(11L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            var result = controller.listProjectCodes(keyword, null, null).getData();
            assertEquals(25, result.size());
            assertEquals("PROJECT-25", result.get(24).get("projectCode"));
            assertEquals(null, result.get(24).get("disabled"));
            assertEquals(null, result.get(24).get("bindingMessage"));
        }
    }

    @Test
    void projectProductUsesCurrentUserTenantAndExistingUploadPermission() throws Exception {
        var uploadService = mock(DccRegistrationCertificateUploadService.class);
        var controller = new DccRegistrationCertificateUploadController(uploadService,
                mock(DccRegistrationCertificateApprovalService.class), mock(DccProjectCodeService.class));
        var product = new cn.iocoder.yudao.module.dcc.registrationcertificate.domain.DccRegistrationCertificateProjectProduct(
                501L, 663L, "0313170202", "按压式压力泵", List.of());
        when(uploadService.getProjectProduct(11L, 22L, 501L)).thenReturn(product);
        TenantContextHolder.setTenantId(11L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            assertEquals(product, controller.projectProduct(501L).getData());
        }
        var permission = DccRegistrationCertificateUploadController.class.getMethod("projectProduct", Long.class)
                .getAnnotation(org.springframework.security.access.prepost.PreAuthorize.class);
        assertUploadGuard(permission.value(), "dcc:registration-certificate:upload:create");
        verify(uploadService).getProjectProduct(11L, 22L, 501L);
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void filingMultipartRejectsInvalidProjectButRequiresNoFileOrExpiryDate() throws Exception {
        var service = mock(DccRegistrationCertificateUploadService.class);
        var approval = mock(DccRegistrationCertificateApprovalService.class);
        var controller = new DccRegistrationCertificateUploadController(service, approval, mock(DccProjectCodeService.class));
        when(service.submitUploadForApproval(eq(11L), eq(22L), eq("FILING-HTTP"), any(String.class),
                any(DccRegistrationCertificateUploadCommand.class)))
                .thenReturn(new DccRegistrationCertificateUploadSubmitResult(33L, 44L, null));
        TenantContextHolder.setTenantId(11L);
        String facts = """
                {"certificateType":"DOMESTIC","classification":"第一类","ownProduct":true,
                 "certificateNo":"备-01","approvalDate":"2026-01-02","projectCodeIds":[303]}
                """;
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            var mvc = MockMvcBuilders.standaloneSetup(controller).build();
            mvc.perform(multipart("/dcc/registration-certificates/uploads")
                            .header("Idempotency-Key", "INVALID-PROJECT")
                            .header("User-Agent", "JUnit filing multipart")
                            .param("projectCodeId", "0")
                            .param("companyId", "501").param("productName", "备案产品")
                            .param("classification", "第一类").param("certificateNo", "备-01")
                            .param("factsJson", facts.replace("[303]", "[]")).param("entrustedProduction", "true")
                            .param("selfProduction", "false").param("entrustedEnterpriseIds", "301"))
                    .andExpect(status().isBadRequest());
            org.mockito.Mockito.verifyNoInteractions(service, approval);
            mvc.perform(multipart("/dcc/registration-certificates/uploads")
                            .param("projectCodeId", "303")
                            .header("Idempotency-Key", "FILING-HTTP")
                            .header("User-Agent", "JUnit filing multipart")
                            .param("companyId", "501").param("productName", "备案产品")
                            .param("classification", "第一类").param("certificateNo", "备-01")
                            .param("factsJson", facts).param("entrustedProduction", "true")
                            .param("selfProduction", "false").param("entrustedEnterpriseIds", "301"))
                    .andExpect(status().isOk());
        }
        var command = ArgumentCaptor.forClass(DccRegistrationCertificateUploadCommand.class);
        verify(service).submitUploadForApproval(eq(11L), eq(22L), eq("FILING-HTTP"), any(String.class), command.capture());
        var input = command.getValue();
        assertEquals(501L, input.companyId());
        assertEquals(List.of(301L), input.entrustedEnterpriseIds());
        assertEquals(facts, input.factsJson());
        assertEquals(303L, input.projectCodeId());
        assertTrue(input.file() == null && input.expiryDate() == null && input.effectiveDate() == null);
        verify(approval).startNativeApproval(eq(11L), eq(22L), eq(new DccRegistrationCertificateApprovalStartCommand(33L)));
    }

    @Test
    void submitGeneratesRequestTraceIdWhenSkyWalkingTraceIdIsAbsent() {
        DccRegistrationCertificateUploadService uploadService = mock(DccRegistrationCertificateUploadService.class);
        DccRegistrationCertificateApprovalService approvalService = mock(DccRegistrationCertificateApprovalService.class);
        DccRegistrationCertificateUploadController controller =
                new DccRegistrationCertificateUploadController(
                        uploadService, approvalService, mock(DccProjectCodeService.class));
        DccRegistrationCertificateUploadSubmitReqVO reqVO = uploadRequest();
        when(uploadService.submitUploadForApproval(
                eq(11L), eq(22L), eq("UPLOAD-IDEMPOTENCY-1"), any(String.class),
                any(DccRegistrationCertificateUploadCommand.class)))
                .thenReturn(new DccRegistrationCertificateUploadSubmitResult(33L, 44L, 55L));

        TenantContextHolder.setTenantId(11L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);
            MockHttpServletRequest request = new MockHttpServletRequest(
                    "POST", "/dcc/registration-certificates/uploads");
            request.setRemoteAddr("10.8.0.31");
            request.addHeader("User-Agent", "JUnit registration upload");

            CommonResult<Long> result = controller.submit("UPLOAD-IDEMPOTENCY-1", reqVO, request);

            assertEquals(33L, result.getData());
        }

        ArgumentCaptor<String> requestTraceId = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<DccRegistrationCertificateUploadCommand> command =
                ArgumentCaptor.forClass(DccRegistrationCertificateUploadCommand.class);
        verify(uploadService).submitUploadForApproval(
                eq(11L), eq(22L), eq("UPLOAD-IDEMPOTENCY-1"), requestTraceId.capture(),
                command.capture());
        assertFalse(requestTraceId.getValue().isBlank());
        assertTrue(requestTraceId.getValue().length() <= 128);
        assertEquals(1001L, command.getValue().projectCodeId());
        assertEquals(501L, command.getValue().companyId());
        assertEquals(Boolean.TRUE, command.getValue().entrustedProduction());
        assertEquals(Boolean.FALSE, command.getValue().selfProduction());
        assertEquals("一次性使用无菌导管", command.getValue().productName());
        assertEquals(List.of(301L), command.getValue().entrustedEnterpriseIds());
        verify(approvalService).startNativeApproval(eq(11L), eq(22L),
                eq(new DccRegistrationCertificateApprovalStartCommand(33L)));
    }

    @Test
    void submitRequestRequiresCompanyAndAllowsOptionalPositiveProjectCode() throws Exception {
        Field projectCodeId = DccRegistrationCertificateUploadSubmitReqVO.class.getDeclaredField("projectCodeId");
        Field companyId = DccRegistrationCertificateUploadSubmitReqVO.class.getDeclaredField("companyId");
        Field productName = DccRegistrationCertificateUploadSubmitReqVO.class.getDeclaredField("productName");

        assertFalse(hasAnnotation(projectCodeId, "jakarta.validation.constraints.NotNull"));
        assertTrue(hasAnnotation(projectCodeId, "jakarta.validation.constraints.Positive"));
        assertTrue(hasAnnotation(companyId, "jakarta.validation.constraints.NotNull"));
        assertTrue(hasAnnotation(companyId, "jakarta.validation.constraints.Positive"));
        assertFalse(hasAnnotation(productName, "jakarta.validation.constraints.NotBlank")); // Overseas Chinese name is optional; typed facts validate English name.
        assertThrows(NoSuchFieldException.class,
                () -> DccRegistrationCertificateUploadSubmitReqVO.class.getDeclaredField("companyName"));
    }

    @Test
    void listCertificateHoldersUsesCurrentTenantAndCertificateType() {
        var controller = new DccRegistrationCertificateUploadController(mock(DccRegistrationCertificateUploadService.class),
                mock(DccRegistrationCertificateApprovalService.class), mock(DccProjectCodeService.class));
        var names = mock(cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(controller, "entrustedNames", names);
        TenantContextHolder.setTenantId(11L);
        when(names.holderCandidates(11L, "CE", "Ac")).thenReturn(List.of(java.util.Map.of("id", 1L, "name", "Acme")));
        assertEquals("Acme", controller.listCertificateHolders("CE", "Ac").getData().get(0).get("name"));
        verify(names).holderCandidates(11L, "CE", "Ac");
    }

    @Test
    void listEntrustedEnterprisesReturnsUploadCandidates() {
        DccRegistrationCertificateUploadService uploadService = mock(DccRegistrationCertificateUploadService.class);
        DccRegistrationCertificateApprovalService approvalService = mock(DccRegistrationCertificateApprovalService.class);
        DccRegistrationCertificateUploadController controller =
                new DccRegistrationCertificateUploadController(
                        uploadService, approvalService, mock(DccProjectCodeService.class));
        var names=mock(cn.iocoder.yudao.module.dcc.registrationcertificate.service.certificate.DccRegistrationCertificateEntrustedNameService.class);
        org.springframework.test.util.ReflectionTestUtils.setField(controller,"entrustedNames",names);
        when(names.candidates(11L,"DOMESTIC","上海受托")).thenReturn(List.of(java.util.Map.of("id",301L,"name","上海受托制造有限公司")));
        TenantContextHolder.setTenantId(11L);
        var result=controller.listEntrustedEnterprises("DOMESTIC","上海受托");
        assertEquals(1,result.getData().size());
        assertEquals(301L,result.getData().get(0).get("id"));
        assertEquals("上海受托制造有限公司",result.getData().get(0).get("name"));
        verify(names).candidates(11L,"DOMESTIC","上海受托");
    }

    @Test
    void listOwnerCompaniesReturnsCurrentUserScopedCandidates() {
        DccRegistrationCertificateUploadService uploadService = mock(DccRegistrationCertificateUploadService.class);
        DccRegistrationCertificateApprovalService approvalService = mock(DccRegistrationCertificateApprovalService.class);
        DccRegistrationCertificateUploadController controller =
                new DccRegistrationCertificateUploadController(
                        uploadService, approvalService, mock(DccProjectCodeService.class));
        MdmEnterpriseRespDTO candidate = MdmEnterpriseRespDTO.builder()
                .id(501L)
                .enterpriseCode("COMP-501")
                .name("上海七木医疗器械有限公司")
                .build();
        when(uploadService.listOwnerCompanies(11L, 22L, "上海七木")).thenReturn(List.of(candidate));

        TenantContextHolder.setTenantId(11L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(22L);

            CommonResult<List<DccRegistrationCertificateUploadCompanyRespVO>> result =
                    controller.listOwnerCompanies("上海七木");

            assertEquals(1, result.getData().size());
            assertEquals(501L, result.getData().get(0).getId());
            assertEquals("COMP-501", result.getData().get(0).getEnterpriseCode());
            assertEquals("上海七木医疗器械有限公司", result.getData().get(0).getName());
        }
        verify(uploadService).listOwnerCompanies(11L, 22L, "上海七木");
    }

    private static DccRegistrationCertificateUploadSubmitReqVO uploadRequest() {
        DccRegistrationCertificateUploadSubmitReqVO reqVO = new DccRegistrationCertificateUploadSubmitReqVO();
        reqVO.setProjectCodeId(1001L);
        reqVO.setCompanyId(501L);
        reqVO.setProductName("一次性使用无菌导管");
        reqVO.setCertificateNo("REG-CERT-UPLOAD-1");
        reqVO.setFirstObtainedDate(LocalDate.of(2025, 1, 1));
        reqVO.setEffectiveDate(LocalDate.of(2025, 1, 2));
        reqVO.setExpiryDate(LocalDate.of(2026, 1, 1));
        reqVO.setClassification("A类");
        reqVO.setEntrustedProduction(true);
        reqVO.setSelfProduction(false);
        reqVO.setEntrustedEnterpriseIds(List.of(301L));
        reqVO.setRemark("上传注册证审批");
        reqVO.setFile(new MockMultipartFile("file", "registration.pdf", "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8)));
        return reqVO;
    }

    private static boolean hasAnnotation(Field field, String annotationClassName) {
        for (java.lang.annotation.Annotation annotation : field.getAnnotations()) {
            if (annotation.annotationType().getName().equals(annotationClassName)) {
                return true;
            }
        }
        return false;
    }
}
