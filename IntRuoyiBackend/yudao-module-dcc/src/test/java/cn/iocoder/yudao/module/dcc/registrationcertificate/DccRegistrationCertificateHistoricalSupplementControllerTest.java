package cn.iocoder.yudao.module.dcc.registrationcertificate;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.change.DccRegistrationCertificateHistoricalSupplementController;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.change.DccRegistrationCertificateChangeService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalService;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.approval.DccRegistrationCertificateApprovalStartCommand;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import java.time.LocalDate;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DccRegistrationCertificateHistoricalSupplementControllerTest {
    private static final String URL = "/dcc/registration-certificates/1001/historical-approval-date-supplements";
    private static final String BODY = "{\"targetVersionId\":2001,\"expectedSnapshotRevision\":1,\"approvalDate\":\"2026-11-28\",\"reason\":\"原证批准日期明确\",\"evidenceFileId\":4001}";

    @Test
    void submitsExactContractAndStartsExistingApproval() throws Exception {
        var changes = mock(DccRegistrationCertificateChangeService.class);
        var approvals = mock(DccRegistrationCertificateApprovalService.class);
        var controller = new DccRegistrationCertificateHistoricalSupplementController(changes, approvals);
        var mvc = MockMvcBuilders.standaloneSetup(controller).build();
        when(changes.submitHistoricalApprovalDateSupplement(eq(1L), eq(99L), eq(1001L), eq("HIST-KEY"), anyString(),
                eq(2001L), eq(1), eq(LocalDate.of(2026,11,28)), eq("原证批准日期明确"), eq(4001L))).thenReturn(72L);
        TenantContextHolder.setTenantId(1L);
        try (MockedStatic<SecurityFrameworkUtils> security = mockStatic(SecurityFrameworkUtils.class)) {
            security.when(SecurityFrameworkUtils::getLoginUserId).thenReturn(99L);
            mvc.perform(post(URL).header("User-Agent", "JUnit historical supplement").header("Idempotency-Key", "HIST-KEY").contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isOk());
            verify(changes).submitHistoricalApprovalDateSupplement(eq(1L), eq(99L), eq(1001L), eq("HIST-KEY"),
                    argThat(trace -> trace != null && !trace.isBlank()), eq(2001L), eq(1), eq(LocalDate.of(2026,11,28)), eq("原证批准日期明确"), eq(4001L));
            verify(approvals).startNativeApproval(1L, 99L, new DccRegistrationCertificateApprovalStartCommand(72L));
        } finally { TenantContextHolder.clear(); }
        var method = DccRegistrationCertificateHistoricalSupplementController.class.getMethod("submit", Long.class, String.class,
                DccRegistrationCertificateHistoricalSupplementController.Request.class, jakarta.servlet.http.HttpServletRequest.class);
        DccRegistrationCertificateUploadControllerTest.assertUploadGuard(method.getAnnotation(PreAuthorize.class).value(), "dcc:registration-certificate:change:submit");
    }

    @Test
    void rejectsMissingIdempotencyHeaderAndInvalidRequiredFieldsBeforeService() throws Exception {
        var changes = mock(DccRegistrationCertificateChangeService.class);
        var approvals = mock(DccRegistrationCertificateApprovalService.class);
        var mvc = MockMvcBuilders.standaloneSetup(new DccRegistrationCertificateHistoricalSupplementController(changes, approvals)).build();
        mvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(BODY)).andExpect(status().isBadRequest());
        mvc.perform(post(URL).header("Idempotency-Key", "KEY").contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(changes, approvals);
    }
}
