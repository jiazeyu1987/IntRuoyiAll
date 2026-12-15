package cn.iocoder.yudao.module.bpm.approval.service;

import cn.iocoder.yudao.framework.tenant.core.context.TenantContextHolder;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.function.Supplier;

/** Diagnostic metadata only: never log query text, SQL, exception messages or causes. */
final class ApprovalQueryDiagnostics {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger(ApprovalQueryDiagnostics.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    private ApprovalQueryDiagnostics() { }
    static <T> T measure(String stage, String provider, ApprovalTaskQueryContext context, Supplier<T> action) {
        long start = System.nanoTime();
        try {
            T result = action.get();
            long elapsedMs = (System.nanoTime()-start)/1_000_000;
            Object resultMetadata = result instanceof java.util.Collection<?> rows ? rows.size()
                    : result instanceof Number ? result : result instanceof cn.iocoder.yudao.framework.common.pojo.PageResult<?> page
                    ? "total="+page.getTotal()+",rows="+(page.getList()==null ? -1 : page.getList().size()) : "completed";
            if (elapsedMs >= 1000) {
                LOG.info("approval.query.slow stage={} provider={} context={} elapsedMs={} result={}",
                        stage, provider, metadata(context), elapsedMs, resultMetadata);
            } else {
                LOG.debug("approval.query stage={} provider={} context={} elapsedMs={} result={}",
                        stage, provider, metadata(context), elapsedMs, resultMetadata);
            }
            return result;
        } catch (RuntimeException failure) {
            LOG.warn("approval.query.failed stage={} provider={} context={} elapsedMs={} exceptionType={} frames={}",
                    stage, provider, metadata(context), (System.nanoTime()-start)/1_000_000,
                    failure.getClass().getName(), java.util.Arrays.toString(java.util.Arrays.copyOf(failure.getStackTrace(), Math.min(12, failure.getStackTrace().length))));
            throw failure;
        }
    }
    private static String metadata(ApprovalTaskQueryContext c) {
        return "tenant="+TenantContextHolder.getTenantId()+",user="+c.getLoginUserId()+",view="+c.getViewType()
                +",module="+c.getModuleCode()+",page="+c.getPageNo()+",size="+c.getPageSize()
                +",window="+c.getWindow()+",keywordLength="+(c.getKeyword()==null?0:c.getKeyword().length())
                +",filters="+filters(c.getListFilters());
    }
    private static String filters(String raw) {
        if(raw==null || raw.isBlank()) return "none";
        try {
            var root=JSON.readTree(raw);
            if(!root.isArray()) return "invalidShape,length="+raw.length();
            var parts=new java.util.ArrayList<String>();
            for(var item:root) parts.add("key="+label(item.path("key").asText())+",operator="
                    +label(item.path("operator").asText())+",valueLength="+item.path("value").toString().length()
                    +",valueEndLength="+item.path("valueEnd").toString().length());
            return parts.toString();
        } catch (com.fasterxml.jackson.core.JsonProcessingException failure) {
            return "invalidJson,length="+raw.length();
        }
    }
    private static String label(String value) {
        return value.matches("[A-Za-z][A-Za-z0-9_]{0,63}") ? value : "invalid,length="+value.length();
    }
}
