package cn.iocoder.yudao.module.mes.framework.web.core.filter;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.MesProEdhrReleaseController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.MesProEdhrNonconformanceReviewController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewCreateReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrNonconformanceReviewDisposeReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord.vo.MesProEdhrReleaseRejectReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease.MesReleaseRehearsalController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.tenantclone.BusinessTenantCopyController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.MesProWorkOrderController;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderConfirmOutputReqVO;
import cn.iocoder.yudao.module.mes.controller.admin.pro.workorder.vo.MesProWorkOrderSupplementBatchCodeReqVO;
import cn.iocoder.yudao.module.mes.service.pro.tenantclone.BusinessTenantCopyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.MesProductionLeaderEntryController;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.server.RequestPath;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.Assert;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.io.IOException;
import java.lang.reflect.Method;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.interceptor.ApiAccessLogInterceptor.ATTRIBUTE_HANDLER_METHOD;
import static cn.iocoder.yudao.framework.apilog.core.interceptor.ApiAccessLogInterceptor.ATTRIBUTE_PROTECTED_REQUEST_URI;

/** Supplies logging privacy metadata before authentication; never invokes the mapped endpoint. */
public final class EdhrDecisionRequestLogMetadataFilter extends OncePerRequestFilter {

    private final List<ProtectedEndpoint> endpoints;

    public EdhrDecisionRequestLogMetadataFilter(WebProperties properties, ObjectProvider<MesProEdhrReleaseController> users,
                                           ObjectProvider<MesProEdhrNonconformanceReviewController> profiles,
                                           ObjectProvider<cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.MesFrontlineDeviceAccountController> frontline,
                                           ObjectProvider<MesProductionLeaderEntryController> productionEntry,
                                           ObjectProvider<MesReleaseRehearsalController> rehearsal,
                                           ObjectProvider<MesProWorkOrderController> workOrders) {
        endpoints = List.of(
                endpoint(properties, MesProEdhrReleaseController.class, "reject", MesProEdhrReleaseRejectReqVO.class, users),
                endpoint(properties, MesProEdhrNonconformanceReviewController.class, "dispose",
                        MesProEdhrNonconformanceReviewDisposeReqVO.class, profiles),
                endpoint(properties, MesProEdhrNonconformanceReviewController.class, "create",
                        MesProEdhrNonconformanceReviewCreateReqVO.class, profiles),
                endpoint(properties, cn.iocoder.yudao.module.mes.controller.admin.pro.feedback.MesFrontlineDeviceAccountController.class,
                        "changeEmployeeSignaturePassword",
                        cn.iocoder.yudao.module.mes.controller.admin.pro.processpool.team.vo.MesEmployeeSignaturePasswordChangeReqVO.class, frontline),
                endpoint(properties, MesProductionLeaderEntryController.class, "verify",
                        MesProductionLeaderEntryController.EntryRequest.class, productionEntry),
                endpoint(properties, MesReleaseRehearsalController.class, "signProduction",
                        MesReleaseRehearsalController.SignRequest.class, rehearsal),
                endpoint(properties, MesReleaseRehearsalController.class, "signMarket",
                        MesReleaseRehearsalController.SignRequest.class, rehearsal),
                endpoint(properties, MesProWorkOrderController.class, "supplementBatchCode",
                        MesProWorkOrderSupplementBatchCodeReqVO.class, workOrders),
                endpoint(properties, MesProWorkOrderController.class, "confirmOutput",
                        MesProWorkOrderConfirmOutputReqVO.class, workOrders));
        Assert.state(!endpoints.get(0).pattern().getPatternString().equals(endpoints.get(1).pattern().getPatternString()),
                "eDHR decision log metadata mappings must be distinct");
    }

    private EdhrDecisionRequestLogMetadataFilter(List<ProtectedEndpoint> endpoints) {
        this.endpoints = endpoints;
    }

    public static EdhrDecisionRequestLogMetadataFilter businessTenantCopy(WebProperties properties,
            ObjectProvider<BusinessTenantCopyController> controller) {
        return new EdhrDecisionRequestLogMetadataFilter(List.of(
                endpoint(properties, BusinessTenantCopyController.class, "preview", BusinessTenantCopyService.Request.class, controller),
                endpoint(properties, BusinessTenantCopyController.class, "execute", BusinessTenantCopyService.Request.class, controller)));
    }

    private static ProtectedEndpoint endpoint(WebProperties properties, Class<?> controllerClass, String methodName,
                                              Class<?> requestClass, ObjectProvider<?> controller) {
        WebProperties.Api api = properties.getAdminApi();
        Assert.notNull(api, "Admin API configuration is required for password log privacy");
        Assert.hasText(api.getPrefix(), "Admin API prefix is required for password log privacy");
        Assert.hasText(api.getController(), "Admin controller pattern is required for password log privacy");
        Assert.state(AnnotatedElementUtils.hasAnnotation(controllerClass, RestController.class)
                        && new AntPathMatcher(".").match(api.getController(), controllerClass.getPackageName()),
                "eDHR decision controller must receive the configured admin API prefix");
        Method method;
        try {
            method = controllerClass.getMethod(methodName, requestClass);
        } catch (NoSuchMethodException ex) {
            throw new IllegalStateException("eDHR decision log privacy endpoint method is missing", ex);
        }
        RequestMapping root = AnnotatedElementUtils.findMergedAnnotation(controllerClass, RequestMapping.class);
        RequestMapping action = AnnotatedElementUtils.findMergedAnnotation(method, RequestMapping.class);
        ApiAccessLog privacy = AnnotatedElementUtils.findMergedAnnotation(method, ApiAccessLog.class);
        Assert.state(root != null && action != null, "eDHR decision endpoint mappings are required");
        Assert.state(action.method().length == 1 &&
                        (action.method()[0] == RequestMethod.POST || action.method()[0] == RequestMethod.PUT),
                "eDHR decision endpoint must declare a single POST or PUT mapping");
        Assert.state(privacy != null && privacy.enable() && !privacy.requestEnable(),
                "eDHR decision access auditing must remain enabled without request parameters");
        String rootPath = singlePath(root.path());
        String actionPath = singlePath(action.path());
        Assert.state(api.getPrefix().startsWith("/") && !api.getPrefix().endsWith("/"),
                "Admin API prefix must be an absolute path without a trailing slash");
        PathPattern pattern = new PathPatternParser().parse(api.getPrefix() + rootPath + actionPath);
        Assert.state(!pattern.hasPatternSyntax(), "eDHR decision privacy endpoint must have a fixed path");
        return new ProtectedEndpoint(pattern, method, controller);
    }

    private static String singlePath(String[] paths) {
        Assert.state(paths.length == 1 && paths[0].startsWith("/"),
                "eDHR decision privacy mapping must contain one absolute path");
        return paths[0];
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        RequestPath path = RequestPath.parse(request.getRequestURI(), request.getContextPath());
        // All methods are private on these paths, including requests rejected before MVC dispatch.
        for (ProtectedEndpoint endpoint : endpoints) {
            if (endpoint.pattern().matches(path.pathWithinApplication())) {
                request.setAttribute(ATTRIBUTE_PROTECTED_REQUEST_URI,
                        request.getContextPath() + endpoint.pattern().getPatternString());
                request.setAttribute(ATTRIBUTE_HANDLER_METHOD,
                        new HandlerMethod(endpoint.controller().getObject(), endpoint.method()));
                break;
            }
        }
        chain.doFilter(request, response);
    }

    private record ProtectedEndpoint(PathPattern pattern, Method method, ObjectProvider<?> controller) {
    }
}
