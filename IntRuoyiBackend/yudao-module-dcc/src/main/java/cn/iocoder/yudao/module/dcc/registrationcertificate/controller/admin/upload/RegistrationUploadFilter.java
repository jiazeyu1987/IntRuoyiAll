package cn.iocoder.yudao.module.dcc.registrationcertificate.controller.admin.upload;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import cn.iocoder.yudao.module.dcc.registrationcertificate.service.upload.RegistrationUploadAttempts;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.redisson.api.RLock;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

import static cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;

@Component
public class RegistrationUploadFilter extends OncePerRequestFilter {
    private final RegistrationUploadAttempts attempts;

    public RegistrationUploadFilter(@Lazy RegistrationUploadAttempts attempts) {
        this.attempts = attempts;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !"POST".equals(request.getMethod())
                || request.getHeader("X-DCC-Upload-Attempt") == null;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Long user = getLoginUserId();
        if (user == null) {
            // Let the existing authentication entry point handle an expired access token.
            chain.doFilter(request, response);
            return;
        }
        RLock lock = attempts.enter(TenantContextHolder.getRequiredTenantId(), user,
                request.getHeader("Idempotency-Key"), request.getHeader("X-DCC-Upload-Attempt"));
        if (lock == null) {
            response.sendError(HttpServletResponse.SC_CONFLICT, "上传编号已使用或过期，请核实上传结果");
            return;
        }
        try {
            chain.doFilter(request, response);
        } finally {
            lock.unlock();
        }
    }
}
