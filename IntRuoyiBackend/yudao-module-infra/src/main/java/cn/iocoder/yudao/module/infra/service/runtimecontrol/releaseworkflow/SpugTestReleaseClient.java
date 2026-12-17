package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import java.util.Map;

/** Narrow service-to-service API; no browser session or unrestricted executor routes. */
public interface SpugTestReleaseClient {
    Map<String, Object> verifyIdentity();
    Map<String, Object> submit(String action, Map<String, Object> payload);
    Map<String, Object> findByRequestId(String requestId);
    Map<String, Object> getJob(String jobId);
}
