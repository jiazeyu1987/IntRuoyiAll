package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import cn.iocoder.yudao.module.infra.framework.runtimecontrol.config.RuntimeControlProperties;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Flow;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** HTTPS-only bounded client for the allowlisted Spug service route. */
@Component
public class HttpSpugTestReleaseClient implements SpugTestReleaseClient {
    private static final int IDENTITY_LIMIT = 4 * 1024;
    private static final int JOB_LIMIT = 16 * 1024 * 1024;
    private static final Duration TIMEOUT = Duration.ofSeconds(20);
    private static final List<String> JOB_FIELDS = List.of("id", "requestId", "action", "status", "target",
            "releaseTag", "sourceCommit", "currentStep", "createdAt", "finishedAt", "sealedPackage",
            "testPreparation", "technicalChecks", "externalPackageBinding", "sourceSync",
            "testEnvironmentRecovery", "testLoginRecheck", "errorCode");
    private final RuntimeControlProperties properties;
    private final ObjectMapper mapper = new ObjectMapper();

    public HttpSpugTestReleaseClient(RuntimeControlProperties properties) {
        this.properties = properties;
    }

    @Override
    public Map<String, Object> verifyIdentity() {
        Map<String, Object> identity = request("GET", "/identity", null, IDENTITY_LIMIT);
        requireKeys(identity, List.of("schemaVersion", "contractVersion", "application", "capabilities"),
                "SPUG_IDENTITY_SCHEMA_INVALID");
        if (!"SpugRuntimeControl/v1".equals(identity.get("contractVersion"))) {
            throw new IllegalStateException("SPUG_IDENTITY_CONTRACT_VERSION_INVALID");
        }
        Map<String, Object> app = object(identity.get("application"), "SPUG_IDENTITY_SCHEMA_INVALID");
        requireKeys(app, List.of("id"), "SPUG_IDENTITY_SCHEMA_INVALID");
        Map<String, Object> capabilities = object(identity.get("capabilities"), "SPUG_IDENTITY_SCHEMA_INVALID");
        requireKeys(capabilities, List.of("sourceSyncConfigured", "requestLookup", "reservedTagAllocation",
                "prepareTest", "parallelTestPreparation", "externalPublishBinding"), "SPUG_IDENTITY_SCHEMA_INVALID");
        if (capabilities.values().stream().anyMatch(value -> !(value instanceof Boolean))) {
            throw new IllegalStateException("SPUG_IDENTITY_SCHEMA_INVALID");
        }
        return Map.of("schemaVersion", identity.get("schemaVersion"), "contractVersion", identity.get("contractVersion"),
                "application", Map.of("id", app.get("id")),
                "capabilities", capabilities,
                "sourceSyncConfigured", capabilities.get("sourceSyncConfigured"),
                "requestLookup", capabilities.getOrDefault("requestLookup", false),
                "reservedTagAllocation", capabilities.get("reservedTagAllocation"),
                "prepareTest", capabilities.get("prepareTest"),
                "parallelTestPreparation", capabilities.get("parallelTestPreparation"),
                "externalPublishBinding", capabilities.getOrDefault("externalPublishBinding", false));
    }

    @Override
    public Map<String, Object> submit(String action, Map<String, Object> payload) {
        if (!List.of("build-release", "publish-test").contains(action)) {
            throw new IllegalArgumentException("SPUG_ACTION_NOT_ALLOWED");
        }
        Map<String, Object> response = request("POST", "/actions/" + action, payload, JOB_LIMIT);
        return sanitizeJob(response);
    }

    @Override
    public Map<String, Object> findByRequestId(String requestId) {
        Map<String, Object> response = request("GET", "/requests/" + safeId(requestId), null, JOB_LIMIT);
        requireOnlyKeys(response, List.of("found", "requestId", "job"), "SPUG_REQUEST_LOOKUP_SCHEMA_INVALID");
        if (!requestId.equals(response.get("requestId")) || !(response.get("found") instanceof Boolean found)) {
            throw new IllegalStateException("SPUG_REQUEST_LOOKUP_SCHEMA_INVALID");
        }
        if (!found) {
            if (response.containsKey("job")) throw new IllegalStateException("SPUG_REQUEST_LOOKUP_SCHEMA_INVALID");
            return null;
        }
        Map<String, Object> job = sanitizeJob(object(response.get("job"), "SPUG_REQUEST_LOOKUP_SCHEMA_INVALID"));
        if (!requestId.equals(job.get("requestId"))) throw new IllegalStateException("SPUG_REQUEST_LOOKUP_SCHEMA_INVALID");
        return job;
    }

    @Override
    public Map<String, Object> getJob(String jobId) {
        Map<String, Object> response = request("GET", "/jobs/" + safeJobId(jobId), null, JOB_LIMIT);
        requireKeys(response, List.of("found", "job"), "SPUG_JOB_LOOKUP_SCHEMA_INVALID");
        requireOnlyKeys(response, List.of("found", "job"), "SPUG_JOB_LOOKUP_SCHEMA_INVALID");
        if (!Boolean.TRUE.equals(response.get("found"))) throw new IllegalStateException("SPUG_JOB_LOOKUP_NOT_FOUND");
        return sanitizeJob(object(response.get("job"), "SPUG_JOB_LOOKUP_SCHEMA_INVALID"));
    }

    private Map<String, Object> request(String method, String suffix, Map<String, Object> payload, int limit) {
        RuntimeControlProperties.SpugTestRelease config = properties.getSpugTestRelease();
        config.validate();
        try {
            String base = config.getBridgeUrl().replaceAll("/$", "");
            URI uri = URI.create(base + "/applications/" + config.getApplicationId() + suffix);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null || uri.getFragment() != null) {
                throw new IllegalStateException("SPUG_BRIDGE_URL_INVALID");
            }
            HttpClient client = HttpClient.newBuilder().connectTimeout(TIMEOUT)
                    .followRedirects(HttpClient.Redirect.NEVER).proxy(new DirectOnlyProxySelector()).build();
            HttpRequest.Builder builder = HttpRequest.newBuilder(uri).timeout(TIMEOUT)
                    .header("Accept", "application/json")
                    .header("X-Release-Service-Key", config.getServiceKey());
            if ("POST".equals(method)) {
                byte[] body = mapper.writeValueAsBytes(payload);
                builder.header("Content-Type", "application/json; charset=utf-8")
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body));
            } else builder.GET();
            HttpRequest request = builder.build();
            CompletableFuture<HttpResponse<byte[]>> future = client.sendAsync(request,
                    info -> new LimitedBodySubscriber(limit, info.headers().firstValue("Content-Length")
                            .map(value -> parseLength(value) > limit).orElse(false)));
            HttpResponse<byte[]> response;
            try {
                response = future.get(TIMEOUT.toMillis(), TimeUnit.MILLISECONDS);
            } catch (TimeoutException ex) {
                future.cancel(true);
                throw new IllegalStateException("SPUG_BRIDGE_TIMEOUT");
            } catch (ExecutionException ex) {
                throw new IllegalStateException("SPUG_BRIDGE_RESPONSE_INVALID");
            }
            if (response.statusCode() < 200 || response.statusCode() >= 300) {
                throw new IllegalStateException("SPUG_BRIDGE_HTTP_STATUS_" + response.statusCode());
            }
            return mapper.readValue(response.body(), new TypeReference<>() { });
        } catch (IOException ex) {
            throw new IllegalStateException("SPUG_BRIDGE_IO_FAILED");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("SPUG_BRIDGE_INTERRUPTED");
        }
    }

    private Map<String, Object> sanitizeJob(Map<String, Object> source) {
        for (String key : source.keySet()) if (!JOB_FIELDS.contains(key)) {
            throw new IllegalStateException("SPUG_JOB_RESPONSE_FIELD_NOT_ALLOWED");
        }
        Map<String, Object> result = new HashMap<>(source);
        if (source.containsKey("currentStep") && !(source.get("currentStep") instanceof String step
                && step.matches("[a-z0-9-]{1,80}"))) {
            throw new IllegalStateException("SPUG_CURRENT_STEP_INVALID");
        }
        if (source.containsKey("errorCode") && !(source.get("errorCode") instanceof String code
                && code.matches("[A-Z][A-Z0-9_]{0,63}"))) {
            throw new IllegalStateException("SPUG_ERROR_CODE_INVALID");
        }
        if (source.containsKey("externalPackageBinding")) {
            Map<String, Object> binding = object(source.get("externalPackageBinding"), "SPUG_PACKAGE_BINDING_SCHEMA_INVALID");
            requireKeys(binding, List.of("buildJobId", "packageSha256", "manifestSha256", "releaseTag"),
                    "SPUG_PACKAGE_BINDING_SCHEMA_INVALID");
            result.put("externalPackageBinding", binding);
        }
        if (source.containsKey("sealedPackage")) {
            Map<String, Object> sealed = object(source.get("sealedPackage"), "SPUG_PACKAGE_SCHEMA_INVALID");
            requireOnlyKeys(sealed, List.of("releaseTag", "gitCommit", "packageSha256", "manifestSha256", "stage"),
                    "SPUG_PACKAGE_FIELD_NOT_ALLOWED");
            result.put("sealedPackage", sealed);
        }
        if (source.containsKey("sourceSync")) {
            Map<String, Object> sourceSync = object(source.get("sourceSync"), "SPUG_SOURCE_SYNC_SCHEMA_INVALID");
            requireKeys(sourceSync, List.of("status", "commit", "headPreserved"), "SPUG_SOURCE_SYNC_SCHEMA_INVALID");
            requireOnlyKeys(sourceSync, List.of("status", "commit", "headPreserved"), "SPUG_SOURCE_SYNC_SCHEMA_INVALID");
            result.put("sourceSync", sourceSync);
        }
        if (source.containsKey("testPreparation")) {
            Map<String, Object> prep = object(source.get("testPreparation"), "SPUG_PREPARATION_SCHEMA_INVALID");
            requireOnlyKeys(prep, List.of("status", "buildStatus", "binding"), "SPUG_PREPARATION_FIELD_NOT_ALLOWED");
            if (prep.containsKey("binding")) {
                Map<String, Object> binding = object(prep.get("binding"), "SPUG_PREPARATION_SCHEMA_INVALID");
                requireOnlyKeys(binding, List.of("version", "buildJobId", "releaseTag", "gitCommit"),
                        "SPUG_PREPARATION_FIELD_NOT_ALLOWED");
                prep.put("binding", binding);
            }
            result.put("testPreparation", prep);
        }
        if (source.containsKey("technicalChecks")) {
            Map<String, Object> checks = object(source.get("technicalChecks"), "SPUG_TECHNICAL_CHECKS_SCHEMA_INVALID");
            requireOnlyKeys(checks, List.of("version", "upgrade", "login"), "SPUG_TECHNICAL_CHECKS_FIELD_NOT_ALLOWED");
            result.put("technicalChecks", checks);
        }
        if (source.containsKey("testLoginRecheck")) {
            String code = "SPUG_TEST_LOGIN_RECHECK_INVALID";
            Map<String, Object> receipt = object(source.get("testLoginRecheck"), code);
            requireKeys(receipt, List.of("version", "jobId", "originalJobId", "requestId", "releaseTag",
                    "target", "packageSha256", "manifestSha256", "checks"), code);
            requireKeys(object(receipt.get("checks"), code), List.of("version", "upgrade", "login"), code);
            result.put("testLoginRecheck", receipt);
        }
        if (source.containsKey("testEnvironmentRecovery")) {
            Map<String, Object> recovery = object(source.get("testEnvironmentRecovery"),
                    "SPUG_TEST_RECOVERY_SCHEMA_INVALID");
            requireKeys(recovery, List.of("version", "status", "target", "releaseTag", "requestId",
                    "baselineRestored", "recoveryJobId", "receipt"), "SPUG_TEST_RECOVERY_FIELD_NOT_ALLOWED");
            Map<String, Object> receipt = object(recovery.get("receipt"), "SPUG_RECOVERY_RECEIPT_INVALID");
            requireKeys(receipt, List.of("jobId", "originalJobId", "phase", "confirmedByJobId"),
                    "SPUG_RECOVERY_RECEIPT_INVALID");
            result.put("testEnvironmentRecovery", recovery);
        }
        return result;
    }

    private static long parseLength(String value) {
        try { return Long.parseLong(value); }
        catch (NumberFormatException ex) { throw new IllegalStateException("SPUG_BRIDGE_CONTENT_LENGTH_INVALID"); }
    }

    private static void requireKeys(Map<String, Object> value, List<String> keys, String code) {
        if (!value.keySet().containsAll(keys) || value.keySet().stream().anyMatch(key -> !keys.contains(key))) {
            throw new IllegalStateException(code);
        }
    }

    private static void requireOnlyKeys(Map<String, Object> value, List<String> keys, String code) {
        if (value.keySet().stream().anyMatch(key -> !keys.contains(key))) throw new IllegalStateException(code);
    }

    private static Map<String, Object> object(Object value, String code) {
        if (!(value instanceof Map<?, ?> raw)) throw new IllegalStateException(code);
        Map<String, Object> result = new HashMap<>();
        raw.forEach((key, item) -> {
            if (!(key instanceof String)) throw new IllegalStateException(code);
            result.put((String) key, item);
        });
        return result;
    }

    private static String safeId(String value) {
        if (value == null || !value.matches("[A-Za-z0-9-]{8,80}")) throw new IllegalArgumentException("SPUG_REQUEST_ID_INVALID");
        return value;
    }

    private static String safeJobId(String value) {
        if (value == null || !value.matches("JOB-[a-zA-Z0-9-]{4,32}")) throw new IllegalArgumentException("SPUG_JOB_ID_INVALID");
        return value;
    }

    private static final class DirectOnlyProxySelector extends ProxySelector {
        @Override public List<Proxy> select(URI uri) { return List.of(Proxy.NO_PROXY); }
        @Override public void connectFailed(URI uri, SocketAddress address, IOException error) { }
    }

    private static final class LimitedBodySubscriber implements HttpResponse.BodySubscriber<byte[]> {
        private final int limit;
        private final CompletableFuture<byte[]> body = new CompletableFuture<>();
        private final ByteArrayOutputStream output = new ByteArrayOutputStream();
        private Flow.Subscription subscription;
        private boolean oversized;

        private LimitedBodySubscriber(int limit, boolean oversized) {
            this.limit = limit;
            this.oversized = oversized;
        }

        @Override public java.util.concurrent.CompletionStage<byte[]> getBody() { return body; }

        @Override public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            if (oversized) {
                subscription.cancel();
                body.completeExceptionally(new IllegalStateException("SPUG_BRIDGE_RESPONSE_TOO_LARGE"));
            } else subscription.request(1);
        }

        @Override public void onNext(List<ByteBuffer> items) {
            if (body.isDone()) return;
            try {
                for (ByteBuffer item : items) {
                    int count = item.remaining();
                    if (output.size() + count > limit) {
                        oversized = true;
                        subscription.cancel();
                        body.completeExceptionally(new IllegalStateException("SPUG_BRIDGE_RESPONSE_TOO_LARGE"));
                        return;
                    }
                    byte[] chunk = new byte[count];
                    item.get(chunk);
                    output.write(chunk);
                }
                subscription.request(1);
            } catch (IOException ex) {
                subscription.cancel();
                body.completeExceptionally(new IllegalStateException("SPUG_BRIDGE_RESPONSE_INVALID"));
            }
        }

        @Override public void onError(Throwable error) {
            if (!body.isDone()) body.completeExceptionally(new IllegalStateException(
                    oversized ? "SPUG_BRIDGE_RESPONSE_TOO_LARGE" : "SPUG_BRIDGE_RESPONSE_INVALID"));
        }

        @Override public void onComplete() {
            if (!body.isDone()) body.complete(output.toByteArray());
        }
    }
}
