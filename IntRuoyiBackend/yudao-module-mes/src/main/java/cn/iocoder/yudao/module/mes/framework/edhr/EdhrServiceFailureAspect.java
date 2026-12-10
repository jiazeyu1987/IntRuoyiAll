package cn.iocoder.yudao.module.mes.framework.edhr;

import cn.iocoder.yudao.framework.common.exception.ServiceException;
import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.reflect.MethodSignature;
import cn.iocoder.yudao.module.mes.productionrelease.core.MesReleaseFlowBlockerException;
import org.springframework.aop.support.AopUtils;
import org.slf4j.MDC;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/** One failure record at the outer eDHR service boundary. Never logs payloads or unexpected exception messages. */
@Aspect
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 100)
public class EdhrServiceFailureAspect {
    private static final Logger LOG = LoggerFactory.getLogger(EdhrServiceFailureAspect.class);
    private static final ThreadLocal<FailureContext> ACTIVE = new ThreadLocal<>();
    private static final class FailureContext {
        Throwable failure;
        String operation;
        final Map<String, Object> identifiers = new LinkedHashMap<>();
        final java.util.Set<String> operations = new java.util.LinkedHashSet<>();
    }
    private static final Set<String> IDS = Set.of("id", "workOrderId", "workOrderCode", "activeOrderId",
            "batchExecutionId", "executionId", "taskId", "processId", "handoffId", "recordId", "applicationId", "releaseApplicationId", "reviewId", "deviationId", "changeId", "batchCode", "routeProcessId", "routeId", "receiptId", "templateId", "formInstanceId", "userId", "actorId", "sourceTaskId", "domainSubjectId", "sourceId", "workTaskId");

    // VisibilityService is final; its failures are recorded by its proxied caller.
    @Around("(execution(public * cn.iocoder.yudao.module.mes.controller.admin.pro.batchrecord..*(..))"
            + " || execution(public * cn.iocoder.yudao.module.mes.controller.admin.pro.handoff..*(..))"
            + " || execution(public * cn.iocoder.yudao.module.mes.controller.admin.pro.productionrelease..*(..))"
            + " || execution(public * cn.iocoder.yudao.module.mes.controller.admin.pro.processpool..*(..))"
            + " || execution(public * cn.iocoder.yudao.module.mes.controller.admin.pro.feedback..*(..)) || " + "execution(public * cn.iocoder.yudao.module.mes.service.pro.batchrecord..*(..))"
            + " || execution(public * cn.iocoder.yudao.module.mes.service.pro.handoff..*(..))"
            + " || execution(public * cn.iocoder.yudao.module.mes.service.pro.productionrelease..*(..))"
            + " || execution(public * cn.iocoder.yudao.module.mes.service.pro.processpool..*(..))"
            + " || execution(public * cn.iocoder.yudao.module.mes.approval.MesProEdhrApprovalTaskAdapter.*(..)))"
            + " && !within(cn.iocoder.yudao.module.mes.service.pro.batchrecord.MesProEdhrBatchExecutionVisibilityService)")
    public Object recordFailure(ProceedingJoinPoint call) throws Throwable {
        boolean outermost = ACTIVE.get() == null;
        if (outermost) ACTIVE.set(new FailureContext());
        FailureContext context = ACTIVE.get();
        try {
            return call.proceed();
        } catch (Throwable failure) {
            context.failure = failure;
            try {
                Method method = AopUtils.getMostSpecificMethod(((MethodSignature) call.getSignature()).getMethod(), call.getTarget().getClass());
                String operation = call.getTarget().getClass().getName() + "." + method.getName();
                context.operation = operation;
                context.operations.add(operation);
                identifiers(method, call.getArgs()).forEach((key, value) -> context.identifiers.put(operation + "." + key, value));
            } catch (Throwable diagnosticFailure) {
                // The final logger still records the original exception type.
            }
            throw failure;
        } finally {
            if (outermost) {
                try {
                    if (context.failure != null) logFailure(context);
                } finally {
                    ACTIVE.remove();
                }
            }
        }
    }

    private static void logFailure(FailureContext context) {
        Throwable failure = context.failure;
        try {
            Throwable root = rootCause(failure);
            LOG.error("eDHR failure tenant={} operation={} exception={} businessCode={} origin={} identifiers={} rootCause={} traceId={} reason={} blockers={} operations={} requestUri={} actor={} causeTypes={}",
                    TenantContextHolder.getTenantId(), context.operation,
                    failure.getClass().getName(), failure instanceof ServiceException business ? business.getCode() : null,
                    origin(root), context.identifiers, root.getClass().getName(), safe(MDC.get("traceId")),
                    failure instanceof ServiceException || failure instanceof MesReleaseFlowBlockerException ? safe(failure.getMessage()) : null,
                    blockers(failure), context.operations, requestUri(), actor(), causeTypes(failure));
        } catch (Throwable diagnosticFailure) {
            try {
                LOG.error("eDHR failure diagnostic unavailable exception={}", failure.getClass().getName());
            } catch (Throwable appenderFailure) {
                // A broken backend must never replace the original outcome.
            }
        }
    }

    private static String requestUri() {
        var attributes = org.springframework.web.context.request.RequestContextHolder.getRequestAttributes();
        return attributes instanceof org.springframework.web.context.request.ServletRequestAttributes servlet
                ? safe(servlet.getRequest().getRequestURI()) : null;
    }

    private static Long actor() {
        return cn.iocoder.yudao.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId();
    }

    private static Object causeTypes(Throwable failure) {
        java.util.List<String> types = new java.util.ArrayList<>();
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        while (failure != null && seen.add(failure) && types.size() < 20) {
            types.add(failure.getClass().getName() + "@" + origin(failure));
            failure = failure.getCause();
        }
        return types;
    }

    private static Throwable rootCause(Throwable failure) {
        java.util.Set<Throwable> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        while (seen.add(failure) && failure.getCause() != null && !seen.contains(failure.getCause())) failure = failure.getCause();
        return failure;
    }

    private static Object origin(Throwable failure) {
        for (StackTraceElement frame : failure.getStackTrace()) {
            if (frame.getClassName().startsWith("cn.iocoder.yudao.module.mes.")) return frame;
        }
        return failure.getStackTrace().length == 0 ? "unknown" : failure.getStackTrace()[0];
    }

    static String safe(String value) {
        if (value == null) return null;
        String text = value.replaceAll("[\\r\\n\\t]", " ");
        text = text.replaceAll("(?i)(password|passwd|pwd|pin|token|secret|signature|authorization|\u5bc6\u7801|\u53e3\u4ee4|\u7b7e\u540d)\\s*[:=\uFF1A]\\s*[^,;\uFF0C\uFF1B ]+", "$1=[REDACTED]");
        // Structured payloads and SQL diagnostics must never become a business reason.
        if (text.contains("{") || text.contains("[") && !text.contains("[REDACTED]")
                || text.matches("(?is).*\\b(select|insert|update|delete)\\b.*")) return "[business reason omitted: structured or SQL content]";
        return text.length() > 240 ? text.substring(0, 240) : text;
    }

    private static Object blockers(Throwable failure) {
        if (!(failure instanceof MesReleaseFlowBlockerException blocker) || blocker.getFailure().getBlockers() == null) return null;
        java.util.List<Map<String, Object>> result = new java.util.ArrayList<>();
        blocker.getFailure().getBlockers().stream().limit(20).forEach(item -> {
            Map<String, Object> fields = new LinkedHashMap<>();
            fields.put("stage", safe(blocker.getFailure().getStage()));
            fields.put("currentStatus", safe(blocker.getFailure().getCurrentStatus()));
            fields.put("blockerType", item.getBlockerType() == null ? null : item.getBlockerType().name());
            put(fields, "routeProcessId", item.getRouteProcessId());
            put(fields, "objectId", item.getObjectId());
            put(fields, "objectCode", item.getObjectCode());
            put(fields, "processId", item.getProcessId());
            put(fields, "fieldCode", item.getFieldCode());
            fields.put("reason", safe(item.getReason()));
            result.add(fields);
        });
        return result;
    }

    static Map<String, Object> identifiers(Method method, Object[] args) {
        Map<String, Object> result = new LinkedHashMap<>();
        for (int i = 0; i < args.length; i++) {
            Object arg = args[i];
            if (arg == null) continue;
            String name = method.getParameters()[i].getName();
            if (IDS.contains(name)) put(result, name, arg);
            if (!arg.getClass().getName().startsWith("cn.iocoder.yudao.module.")) continue;
            for (String id : IDS) {
                try {
                    Method getter = arg.getClass().getMethod(arg.getClass().isRecord() ? id : "get" + Character.toUpperCase(id.charAt(0)) + id.substring(1));
                    put(result, "arg" + i + "." + id, getter.invoke(arg));
                } catch (ReflectiveOperationException ignored) {
                    // An unavailable identifier does not affect the original operation or its exception.
                }
            }
        }
        return result;
    }

    private static void put(Map<String, Object> result, String name, Object value) {
        if (value instanceof Long || value instanceof Integer) result.put(name, value);
        if (value instanceof String text && text.length() <= 80 && text.matches("[a-zA-Z0-9_.:-]+")) result.put(name, text);
    }
}
