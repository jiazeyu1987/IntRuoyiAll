package cn.iocoder.yudao.module.mes.service.pro.diagnostics;

import cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils;
import cn.iocoder.yudao.module.bpm.approval.content.ApprovalReviewDiagnostics;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 200)
public class MesWorkflowDiagnosticsAspect {
    @Around(value = "@annotation(operation)", argNames = "call,operation")
    public Object observe(ProceedingJoinPoint call, MesWorkflowOperation operation) throws Throwable {
        return ApprovalReviewDiagnostics.observe(operation.value(), SecurityFrameworkUtils.getLoginUserId(),
                null, null, null, diagnostic -> {
                    var previous = MesWorkflowDiagnostics.CURRENT.get();
                    MesWorkflowDiagnostics.CURRENT.set(diagnostic);
                    try {
                        Object result = call.proceed();
                        MesWorkflowDiagnostics.result(result);
                        if (result instanceof Long id) diagnostic.businessReference("resultId", id);
                        return result;
                    } finally {
                        if (previous == null) MesWorkflowDiagnostics.CURRENT.remove();
                        else MesWorkflowDiagnostics.CURRENT.set(previous);
                    }
                });
    }
}
