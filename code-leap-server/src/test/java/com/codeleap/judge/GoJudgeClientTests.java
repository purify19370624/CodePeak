package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** 用本地 HTTP 桩检查发给 go-judge 的 JSON 协议，不执行任何用户代码。 */
class GoJudgeClientTests {

    private static final String RESPONSE = """
        [{"status":"Accepted","exitStatus":0,"time":3000000,"memory":3072,
          "runTime":4000000,"files":{"stdout":"3\\n","stderr":""},"fileIds":{"main":"file-1"}}]
        """;
    private static final String BATCH_RESPONSE = """
        [{"status":"Accepted","exitStatus":0,"time":1000000,"memory":1024,
          "files":{"stdout":"3\\n","stderr":""}},
         {"status":"Accepted","exitStatus":0,"time":2000000,"memory":2048,
          "files":{"stdout":"5\\n","stderr":""}}]
        """;

    private HttpServer server;
    private GoJudgeClient client;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastMethod = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private final AtomicReference<String> lastAuthorization = new AtomicReference<>();
    private final AtomicReference<String> responseBody = new AtomicReference<>(RESPONSE);

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/run", exchange -> {
            lastMethod.set(exchange.getRequestMethod());
            lastPath.set(exchange.getRequestURI().getPath());
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, responseBody.get());
        });
        server.createContext("/file/", exchange -> {
            lastMethod.set(exchange.getRequestMethod());
            lastPath.set(exchange.getRequestURI().getPath());
            send(exchange, 200, "");
        });
        server.createContext("/version", exchange -> {
            lastAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            send(exchange, 200, "{\"buildVersion\":\"v1.13.3\"}");
        });
        server.start();
        client = new GoJudgeClient("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopServer() {
        server.stop(0);
    }

    @Test
    void compileAndRunUseTheGoJudgeProtocol() {
        GoJudgeClient.Result compile = client.compile(JudgeLanguage.CPP, "int main(){}");

        assertEquals("Accepted", compile.status());
        assertEquals("file-1", compile.fileIds().get("main"));
        assertTrue(lastBody.get().contains("\"copyOutCached\":[\"main\"]"));
        assertTrue(lastBody.get().contains("\"content\":\"int main(){}\""));
        assertTrue(lastBody.get().contains("\"cpuLimit\":10000000000"));

        GoJudgeClient.Result run = client.run(JudgeLanguage.CPP, "file-1", "int main(){}",
            "1 2", 1000, 256, "3");

        assertEquals("3\n", run.files().get("stdout"));
        assertTrue(lastBody.get().contains("\"content\":\"1 2\""));
        assertTrue(lastBody.get().contains("\"fileId\":\"file-1\""));
        assertTrue(lastBody.get().contains("\"cpuLimit\":1000000000"));
        assertTrue(lastBody.get().contains("\"memoryLimit\":268435456"));
        assertEquals("/run", lastPath.get());

        client.deleteFile("file-1");
        assertEquals("DELETE", lastMethod.get());
        assertEquals("/file/file-1", lastPath.get());
    }

    @Test
    void blankBaseUrlFailsWhenUsed() {
        GoJudgeClient unconfigured = new GoJudgeClient("");
        assertThrows(IllegalStateException.class, () -> unconfigured.compile(JudgeLanguage.CPP, "x"));
        assertTrue(!unconfigured.isHealthy());
    }

    @Test
    void healthCheckUsesVersionEndpoint() {
        assertTrue(client.isHealthy());
    }

    @Test
    void sendsConfiguredBearerTokenToJudge() {
        GoJudgeClient authenticated = new GoJudgeClient(
            "http://127.0.0.1:" + server.getAddress().getPort(), "judge-secret");

        assertTrue(authenticated.isHealthy());
        assertEquals("Bearer judge-secret", lastAuthorization.get());
    }

    @Test
    void runsMultipleCasesInOneRequest() {
        responseBody.set(BATCH_RESPONSE);

        List<GoJudgeClient.Result> results = client.runBatch(JudgeLanguage.CPP, "file-1", "code",
            List.of(new GoJudgeClient.RunSpec("1 2", "3"), new GoJudgeClient.RunSpec("2 3", "5")),
            1000, 256);

        assertEquals(2, results.size());
        assertEquals("3\n", results.get(0).files().get("stdout"));
        assertEquals("5\n", results.get(1).files().get("stdout"));
        assertTrue(lastBody.get().contains("\"content\":\"1 2\""));
        assertTrue(lastBody.get().contains("\"content\":\"2 3\""));
    }

    private static void respond(HttpExchange exchange, String body) throws IOException {
        send(exchange, 200, body);
    }

    private static void send(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }
}
