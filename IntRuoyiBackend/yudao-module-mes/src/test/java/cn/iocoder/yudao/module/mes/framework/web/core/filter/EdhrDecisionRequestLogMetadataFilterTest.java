package cn.iocoder.yudao.module.mes.framework.web.core.filter;

import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.MesProEdhrReleaseController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.MesProEdhrNonconformanceReviewController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProductionLeaderEntryController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.MesReleaseRehearsalController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.tenantclone.BusinessTenantCopyController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.MesProWorkOrderController;
import cn.iocoder.yudao.module.mes.framework.web.config.MesWebConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import static cn.iocoder.yudao.framework.apilog.core.interceptor.ApiAccessLogInterceptor.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EdhrDecisionRequestLogMetadataFilterTest {
    @Test
    @SuppressWarnings("unchecked")
    void businessTenantCopyProtectsPreviewAndExecutionBeforeDispatch() throws Exception {
        ObjectProvider<BusinessTenantCopyController> provider = mock(ObjectProvider.class);
        var controller = mock(BusinessTenantCopyController.class);
        when(provider.getObject()).thenReturn(controller);
        var filter = EdhrDecisionRequestLogMetadataFilter.businessTenantCopy(new WebProperties(), provider);
        for (String action : new String[]{"preview", "execute"}) {
            String path = "/admin-api/erp/tenant-copy/business/" + action;
            var request = new MockHttpServletRequest("POST", path);
            filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
                assertTrue(isRequestLoggingDisabled(request));
                assertEquals(path, getLogRequestUri(request));
            });
        }
        verifyNoInteractions(controller);
    }

    @Test
    @SuppressWarnings("unchecked")
    void decisionRequestsHaveCanonicalMetadataBeforeLoggingAndAuthentication() throws Exception {
        ObjectProvider<MesProEdhrReleaseController> releases = mock(ObjectProvider.class);
        ObjectProvider<MesProEdhrNonconformanceReviewController> reviews = mock(ObjectProvider.class);
        var release = mock(MesProEdhrReleaseController.class);
        var review = mock(MesProEdhrNonconformanceReviewController.class);
        when(releases.getObject()).thenReturn(release);
        when(reviews.getObject()).thenReturn(review);
        ObjectProvider<cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.MesFrontlineDeviceAccountController> frontline = mock(ObjectProvider.class);
        var device = mock(cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.MesFrontlineDeviceAccountController.class);
        when(frontline.getObject()).thenReturn(device);
        ObjectProvider<MesProductionLeaderEntryController> productionEntry = mock(ObjectProvider.class);
        var entry = mock(MesProductionLeaderEntryController.class);
        when(productionEntry.getObject()).thenReturn(entry);
        ObjectProvider<MesReleaseRehearsalController> rehearsal = mock(ObjectProvider.class);
        var rehearsalController = mock(MesReleaseRehearsalController.class);
        when(rehearsal.getObject()).thenReturn(rehearsalController);
        ObjectProvider<MesProWorkOrderController> workOrders = mock(ObjectProvider.class);
        var workOrder = mock(MesProWorkOrderController.class);
        when(workOrders.getObject()).thenReturn(workOrder);
        var registration = new MesWebConfiguration().edhrDecisionRequestLogMetadataFilter(
                new WebProperties(), releases, reviews, frontline, productionEntry, rehearsal, workOrders);
        assertTrue(registration.getOrder() < cn.iocoder.yudao.framework.common.enums.WebFilterOrderEnum.API_ACCESS_LOG_FILTER);
        var filter = registration.getFilter();
        for (String path : new String[]{"/mes/pro/edhr-release/reject", "/mes/pro/edhr-nonconformance-review/dispose",
                "/mes/pro/edhr-nonconformance-review/create",
                "/mes/pro/production-release/rehearsal/pqc",
                "/mes/pro/production-release/rehearsal/market",
                "/mes/pro/process-pool/team-leader/production-entry/verify",
                "/mes/pro/feedback/frontline/device-account/employee-profile/signature-password/change"}) {
            for (String method : new String[]{"POST", "GET"}) {
                var request = new MockHttpServletRequest(method, "/admin-api" + path);
                request.setQueryString("password=PRIVATE_TEST_VALUE");
                filter.doFilter(request, new MockHttpServletResponse(), (req, res) -> {
                    assertTrue(isRequestLoggingDisabled(request));
                    assertEquals("/admin-api" + path, getLogRequestUri(request));
                });
            }
        }
        String batchPath = "/app/admin-api/mes/pro/work-order/supplement-batch-code";
        var supplement = new MockHttpServletRequest("PUT", batchPath);
        supplement.setContextPath("/app");
        filter.doFilter(supplement, new MockHttpServletResponse(), (req, res) -> {
            assertTrue(isRequestLoggingDisabled(supplement));
            assertEquals(batchPath, getLogRequestUri(supplement));
            var handler = assertInstanceOf(org.springframework.web.method.HandlerMethod.class,
                    supplement.getAttribute(ATTRIBUTE_HANDLER_METHOD));
            assertSame(workOrder, handler.getBean());
            assertEquals("supplementBatchCode", handler.getMethod().getName());
        });
        String confirmPath = "/app/admin-api/mes/pro/work-order/confirm-output";
        var confirm = new MockHttpServletRequest("PUT", confirmPath);
        confirm.setContextPath("/app");
        confirm.setContentType("application/json");
        confirm.setContent("{\"evidence\":\"PRIVATE_TEST_VALUE\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        filter.doFilter(confirm, new MockHttpServletResponse(), (req, res) -> {
            assertTrue(isRequestLoggingDisabled(confirm));
            assertEquals(confirmPath, getLogRequestUri(confirm));
            var handler = assertInstanceOf(org.springframework.web.method.HandlerMethod.class,
                    confirm.getAttribute(ATTRIBUTE_HANDLER_METHOD));
            assertSame(workOrder, handler.getBean());
            assertEquals("confirmOutput", handler.getMethod().getName());
        });
        var unrelated = new MockHttpServletRequest("GET", "/admin-api/mes/pro/edhr-release/get");
        filter.doFilter(unrelated, new MockHttpServletResponse(), (req, res) -> {
            assertFalse(isRequestLoggingDisabled(unrelated));
            assertNull(unrelated.getAttribute(ATTRIBUTE_HANDLER_METHOD));
        });
        verifyNoInteractions(release, review, device, entry, rehearsalController, workOrder);
    }
}
