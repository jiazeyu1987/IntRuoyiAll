package cn.iocoder.yudao.module.erp.framework.web;

import cn.iocoder.yudao.framework.apilog.core.annotation.ApiAccessLog;
import cn.iocoder.yudao.framework.web.config.WebProperties;
import cn.iocoder.yudao.module.erp.controller.admin.tenantcopy.TenantCloneController;
import cn.iocoder.yudao.module.erp.service.tenantcopy.TenantCloneService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.server.RequestPath;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.Assert;
import org.springframework.util.ReflectionUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.util.pattern.PathPattern;
import org.springframework.web.util.pattern.PathPatternParser;

import java.io.IOException;
import java.lang.reflect.AnnotatedElement;
import java.lang.reflect.Method;
import java.util.List;

import static cn.iocoder.yudao.framework.apilog.core.interceptor.ApiAccessLogInterceptor.ATTRIBUTE_HANDLER_METHOD;
import static cn.iocoder.yudao.framework.apilog.core.interceptor.ApiAccessLogInterceptor.ATTRIBUTE_PROTECTED_REQUEST_URI;

/** 克隆请求可含新管理员密码。在访问日志和鉴权之前标记固定路径，不读取请求体。 */
public final class TenantCloneRequestLogMetadataFilter extends OncePerRequestFilter {
    private record Endpoint(PathPattern pattern, Method method) {}

    private final List<Endpoint> endpoints;
    private final ObjectProvider<TenantCloneController> controller;

    public TenantCloneRequestLogMetadataFilter(WebProperties properties, ObjectProvider<TenantCloneController> controller) {
        this.controller = controller;
        var api = properties.getAdminApi();
        Assert.notNull(api, "Tenant clone requires admin API configuration");
        Assert.hasText(api.getPrefix(), "Tenant clone requires an admin API prefix");
        Assert.hasText(api.getController(), "Tenant clone requires an admin controller pattern");
        Assert.state(api.getPrefix().startsWith("/") && !api.getPrefix().endsWith("/")
                        && new AntPathMatcher(".").match(api.getController(), TenantCloneController.class.getPackageName()),
                "Tenant clone controller must receive the configured admin prefix");
        String base = api.getPrefix() + fixedPath(TenantCloneController.class);
        endpoints = List.of(endpoint(base, "preview"), endpoint(base, "execute"));
        Assert.state(!endpoints.get(0).pattern().equals(endpoints.get(1).pattern()), "Duplicate tenant clone mapping");
    }

    private static Endpoint endpoint(String base, String name) {
        Method method = ReflectionUtils.findMethod(TenantCloneController.class, name, TenantCloneService.Request.class);
        Assert.notNull(method, "Missing protected tenant clone method: " + name);
        var audit = method.getAnnotation(ApiAccessLog.class);
        Assert.state(audit != null && audit.enable() && !audit.requestEnable(),
                "Tenant clone auditing must remain enabled without request parameters");
        PathPattern pattern = PathPatternParser.defaultInstance.parse(base + fixedPath(method));
        Assert.state(!pattern.hasPatternSyntax(), "Tenant clone requires a fixed endpoint URI");
        return new Endpoint(pattern, method);
    }

    private static String fixedPath(AnnotatedElement element) {
        var mapping = AnnotatedElementUtils.findMergedAnnotation(element, RequestMapping.class);
        Assert.state(mapping != null && mapping.path().length == 1 && mapping.path()[0].startsWith("/"),
                "Tenant clone requires one absolute mapping");
        return mapping.path()[0];
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var path = RequestPath.parse(request.getRequestURI(), request.getContextPath()).pathWithinApplication();
        for (Endpoint endpoint : endpoints) {
            if (!endpoint.pattern().matches(path)) continue;
            request.setAttribute(ATTRIBUTE_PROTECTED_REQUEST_URI,
                    request.getContextPath() + endpoint.pattern().getPatternString());
            request.setAttribute(ATTRIBUTE_HANDLER_METHOD, new HandlerMethod(controller.getObject(), endpoint.method()));
            break;
        }
        chain.doFilter(request, response);
    }
}
