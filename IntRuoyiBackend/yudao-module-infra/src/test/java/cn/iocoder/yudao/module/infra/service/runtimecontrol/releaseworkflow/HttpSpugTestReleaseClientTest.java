package cn.iocoder.yudao.module.infra.service.runtimecontrol.releaseworkflow;

import cn.iocoder.yudao.module.infra.framework.runtimecontrol.config.RuntimeControlProperties;
import com.sun.net.httpserver.HttpsConfigurator;
import com.sun.net.httpserver.HttpsServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class HttpSpugTestReleaseClientTest {
    @Test
    void sameOriginIdentityRequestLookupAndRecoveryReceipt(@TempDir Path dir) throws Exception {
        Path keys = dir.resolve("loopback.p12");
        String password = UUID.randomUUID().toString();
        Process tool = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "keytool").toString(),
                "-genkeypair", "-alias", "loopback", "-keyalg", "RSA", "-storetype", "PKCS12",
                "-keystore", keys.toString(), "-storepass", password, "-dname", "CN=localhost",
                "-ext", "SAN=IP:127.0.0.1", "-validity", "1").inheritIO().start();
        assertTrue(tool.waitFor(30, TimeUnit.SECONDS));
        assertEquals(0, tool.exitValue());
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (var input = Files.newInputStream(keys)) { store.load(input, password.toCharArray()); }
        var km = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        km.init(store, password.toCharArray());
        var tm = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        tm.init(store);
        SSLContext tls = SSLContext.getInstance("TLS");
        tls.init(km.getKeyManagers(), tm.getTrustManagers(), null);
        var server = HttpsServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setHttpsConfigurator(new HttpsConfigurator(tls));
        String serviceKey = UUID.randomUUID().toString();
        String job = """
                {"id":"JOB-0123456789","requestId":"request-1234","action":"publish-test","target":"test",
                 "status":"failed","releaseTag":"2026-12-16-10-11-12",
                 "testEnvironmentRecovery":{"version":"TestEnvironmentRecovery/v1","status":"recovered",
                  "target":"test","releaseTag":"2026-12-16-10-11-12","requestId":"request-1234",
                  "baselineRestored":true,"recoveryJobId":"JOB-7777777777","receipt":{"jobId":"JOB-8888888888",
                  "originalJobId":"JOB-0123456789","phase":"opened","confirmedByJobId":"JOB-7777777777"}}}
                """;
        var redirected = new AtomicInteger();
        var finishSlowResponse = new CountDownLatch(1);
        server.createContext("/redirected", exchange -> {
            try (exchange) {
                redirected.incrementAndGet();
                exchange.sendResponseHeaders(403, -1);
            }
        });
        server.createContext("/release-center/api/applications/intruoyi/", exchange -> {
            try (exchange) {
                if (!serviceKey.equals(exchange.getRequestHeaders().getFirst("X-Release-Service-Key"))
                        || !"GET".equals(exchange.getRequestMethod())) {
                    exchange.sendResponseHeaders(403, -1);
                    return;
                }
                String route = exchange.getRequestURI().getPath().substring(exchange.getHttpContext().getPath().length());
                if ("jobs/JOB-1111111111".equals(route)) {
                    exchange.getResponseHeaders().set("Location", "/redirected");
                    exchange.sendResponseHeaders(307, -1);
                    return;
                }
                if ("jobs/JOB-2222222222".equals(route)) {
                    exchange.sendResponseHeaders(200, 16 * 1024 * 1024 + 1);
                    return;
                }
                if ("jobs/JOB-3333333333".equals(route)) {
                    exchange.sendResponseHeaders(200, 0);
                    try { finishSlowResponse.await(30, TimeUnit.SECONDS); }
                    catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
                    return;
                }
                if ("jobs/JOB-4444444444".equals(route)) {
                    byte[] raw = ("{\"error\":\"" + serviceKey + "\"}").getBytes(StandardCharsets.UTF_8);
                    exchange.sendResponseHeaders(503, raw.length);
                    exchange.getResponseBody().write(raw);
                    return;
                }
                String body = switch (route) {
                    case "identity" -> """
                            {"schemaVersion":"ReleaseExecutorIdentity/v1","contractVersion":"SpugRuntimeControl/v1",
                             "application":{"id":"intruoyi"},"capabilities":{"sourceSyncConfigured":true,
                             "requestLookup":true,"reservedTagAllocation":true,"prepareTest":true,
                             "parallelTestPreparation":true,"externalPublishBinding":true}}
                            """;
                    case "requests/request-1234" -> "{\"found\":true,\"requestId\":\"request-1234\",\"job\":" + job + "}";
                    case "jobs/JOB-6666666666" -> """
                            {"found":true,"job":{"id":"JOB-6666666666","testLoginRecheck":{
                             "version":"TestLoginRecheck/v1","jobId":"JOB-abcdef1234","target":"test",
                             "originalJobId":"JOB-6666666666","requestId":"request-1234",
                             "releaseTag":"2026-12-16-10-11-12","packageSha256":"p","manifestSha256":"m",
                             "checks":{"version":"passed","upgrade":"passed","login":"passed"}}}}
                            """;
                    case "jobs/JOB-7777777777" -> """
                            {"found":true,"job":{"testLoginRecheck":{"unrestricted":true}}}
                            """;
                    case "jobs/JOB-0123456789" -> "{\"found\":true,\"job\":" + job + "}";
                    case "jobs/JOB-5555555555" -> "{\"found\":true,\"job\":{\"logs\":[\"" + serviceKey + "\"]}}";
                    default -> null;
                };
                if (body == null) { exchange.sendResponseHeaders(404, -1); return; }
                byte[] data = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, data.length);
                exchange.getResponseBody().write(data);
            }
        });
        var props = RuntimeControlProperties.createDefaultForTests(dir);
        props.getSpugTestRelease().setServiceKey(serviceKey);
        props.getSpugTestRelease().setBridgeUrl("https://127.0.0.1:" + server.getAddress().getPort() + "/release-center/api");
        var previous = SSLContext.getDefault();
        try {
            server.start();
            var client = new HttpSpugTestReleaseClient(props);
            assertThrows(IllegalStateException.class, client::verifyIdentity);
            SSLContext.setDefault(tls);
            assertAll(
                    () -> assertEquals(true, client.verifyIdentity().get("requestLookup")),
                    () -> assertEquals("JOB-0123456789", client.findByRequestId("request-1234").get("id")),
                    () -> assertNotNull(client.getJob("JOB-0123456789").get("testEnvironmentRecovery")));
            assertEquals("SPUG_BRIDGE_HTTP_STATUS_307",
                    assertThrows(IllegalStateException.class, () -> client.getJob("JOB-1111111111")).getMessage());
            assertEquals(0, redirected.get());
            assertNotNull(client.getJob("JOB-6666666666").get("testLoginRecheck"));
            assertThrows(IllegalStateException.class, () -> client.getJob("JOB-7777777777"));
            assertThrows(IllegalStateException.class, () -> client.getJob("JOB-2222222222"));
            assertEquals("SPUG_BRIDGE_HTTP_STATUS_503",
                    assertThrows(IllegalStateException.class, () -> client.getJob("JOB-4444444444")).getMessage());
            assertEquals("SPUG_JOB_RESPONSE_FIELD_NOT_ALLOWED",
                    assertThrows(IllegalStateException.class, () -> client.getJob("JOB-5555555555")).getMessage());
            long started = System.nanoTime();
            assertThrows(IllegalStateException.class, () -> client.getJob("JOB-3333333333"));
            assertTrue(System.nanoTime() - started < TimeUnit.SECONDS.toNanos(29));
        } finally {
            finishSlowResponse.countDown();
            SSLContext.setDefault(previous);
            server.stop(0);
        }
    }
}
