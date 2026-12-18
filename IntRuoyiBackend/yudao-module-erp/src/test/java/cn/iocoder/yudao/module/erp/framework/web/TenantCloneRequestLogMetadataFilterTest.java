package cn.iocoder.yudao.module.erp.framework.web;

import cn.iocoder.yudao.framework.apilog.core.interceptor.ApiAccessLogInterceptor;
import cn.iocoder.yudao.framework.common.enums.WebFilterOrderEnum;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.erp.controller.admin.tenantcopy.TenantCloneController;
import cn.iocoder.yudao.module.erp.framework.web.config.ErpWebConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.DefaultListableBeanFactory;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.interceptor.ApiAccessLogInterceptor.*;
import static org.junit.jupiter.api.Assertions.*;

class TenantCloneRequestLogMetadataFilterTest {
    private final DefaultListableBeanFactory beans = new DefaultListableBeanFactory();
    private final WebProperties properties = new WebProperties();

    @Test
    void previewAndExecutionUseFixedPathsBeforeAuthenticationAndDuringMvcLogging() throws Exception {
        var controller = new TenantCloneController(null);
        beans.registerSingleton("tenantClone", controller);
        properties.getAdminApi().setPrefix("/admin-custom");
        var registration = new ErpWebConfiguration().tenantCloneRequestLogMetadataFilter(
                properties, beans.getBeanProvider(TenantCloneController.class));
        assertTrue(registration.getOrder() > WebFilterOrderEnum.REQUEST_BODY_CACHE_FILTER);
        assertTrue(registration.getOrder() < WebFilterOrderEnum.API_ACCESS_LOG_FILTER);
        assertTrue(registration.getOrder() < -100);
        for (String method : List.of("preview", "execute")) {
            String fixed = "/context/admin-custom/erp/tenant-copy/clone/" + method;
            var request = new MockHttpServletRequest("POST", fixed + ";extra=untrusted");
            request.setContextPath("/context");
            request.setQueryString("untrusted=data");
            registration.getFilter().doFilter(request, new MockHttpServletResponse(), (req, resp) -> {
                assertTrue(isRequestLoggingDisabled(request));
                assertEquals(fixed, getLogRequestUri(request));
                var handler = assertInstanceOf(HandlerMethod.class, req.getAttribute(ATTRIBUTE_HANDLER_METHOD));
                assertSame(controller, handler.getBean());
                assertEquals(method, handler.getMethod().getName());
                req.setAttribute(ATTRIBUTE_HANDLER_METHOD, new HandlerMethod(controller, handler.getMethod()));
                assertEquals(fixed, ApiAccessLogInterceptor.getLogRequestUri(request));
            });
            assertEquals(fixed, request.getAttribute(ATTRIBUTE_PROTECTED_REQUEST_URI));
        }
    }

    @Test
    void unrelatedRequestsDoNotResolveTheControllerOrChangeLogMetadata() throws Exception {
        var filter = new TenantCloneRequestLogMetadataFilter(properties, beans.getBeanProvider(TenantCloneController.class));
        for (String path : List.of("catalog", "template", "preview/other", "execute-extra")) {
            var request = new MockHttpServletRequest("GET", "/admin-api/erp/tenant-copy/clone/" + path);
            filter.doFilter(request, new MockHttpServletResponse(), (req, resp) -> {
                assertNull(req.getAttribute(ATTRIBUTE_HANDLER_METHOD));
                assertNull(req.getAttribute(ATTRIBUTE_PROTECTED_REQUEST_URI));
                assertFalse(isRequestLoggingDisabled(request));
            });
        }
    }

    @Test
    void invalidAdminPrefixFailsAtStartup() {
        properties.getAdminApi().setPrefix("/dynamic/{id}");
        assertThrows(IllegalStateException.class, () -> new TenantCloneRequestLogMetadataFilter(
                properties, beans.getBeanProvider(TenantCloneController.class)));
    }
}
