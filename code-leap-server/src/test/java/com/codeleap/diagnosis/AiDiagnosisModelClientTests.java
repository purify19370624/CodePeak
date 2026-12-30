package com.codeleap.diagnosis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.ObjectMapper;

class AiDiagnosisModelClientTests {
    private final ObjectMapper json = new ObjectMapper();
    private final AiDiagnosisContext context = new AiDiagnosisContext(
        "A+B", "description", "input", "output", "1 2", "3", List.of("math"), "cpp", "WA",
        10, 1024, 1000, 256, "mismatch", List.of(),
        List.of(new AiDiagnosisContext.NumberedCode(1, "int main() {\n  return 0;\n}", List.of())));

    @Test
    void sendsKimiJsonSchemaAndValidatesStructuredResult() throws Exception {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("primaryCategory", "BOUNDARY_ERROR");
        value.put("summary", "Missing output");
        value.put("analysis", "The function returns without printing the required result.");
        value.put("evidenceSufficiency", "SUFFICIENT");
        value.put("evidence", List.of(Map.of("lineStart", 2, "lineEnd", 2, "explanation", "No output")));
        value.put("suggestions", List.of("Print the computed result"));
        try (Server server = new Server(200, answer(json.writeValueAsString(value)), 0)) {
            AiDiagnosisResult result = server.client(1000).diagnose(context);

            assertEquals(AiDiagnosisCategory.BOUNDARY_ERROR, result.primaryCategory());
            assertEquals(AiDiagnosisEvidenceSufficiency.SUFFICIENT, result.evidenceSufficiency());
            assertTrue(server.requestBody().contains("\"response_format\""));
            assertTrue(server.requestBody().contains("\"json_schema\""));
            assertTrue(server.requestBody().contains("\"model\":\"test-model\""));
            assertEquals("Bearer test-key", server.authorization());
            assertTrue(server.requestBody().contains("primaryCategory"));
            assertTrue(server.requestBody().contains("     2 |   return 0;"));
            assertTrue(server.requestBody().contains("FUNCTION_ONLY"));
            assertTrue(server.requestBody().contains("绝不要把缺少 main 函数"));
            assertTrue(server.requestBody().contains("description"));
            assertTrue(server.requestBody().contains("PROBLEM_DATA"));
            assertTrue(server.requestBody().contains("SUBMISSION_CODE"));
        }
    }

    @Test
    void classifiesRateLimitAsRetryable() throws Exception {
        try (Server server = new Server(429, "{}", 0)) {
            AiDiagnosisException error = assertThrows(AiDiagnosisException.class,
                () -> server.client(1000).diagnose(context));
            assertTrue(error.retryable());
        }
    }

    @Test
    void rejectsIncompleteModelJson() throws Exception {
        try (Server server = new Server(200, answer("{\"summary\":\"only a summary\"}"), 0)) {
            AiDiagnosisException error = assertThrows(AiDiagnosisException.class,
                () -> server.client(1000).diagnose(context));
            assertEquals("MODEL_RESPONSE", error.code());
        }
    }

    @Test
    void rejectsEvidenceOutsideTheIncludedSourceLines() throws Exception {
        Map<String, Object> value = new LinkedHashMap<>();
        value.put("primaryCategory", "LOGIC_ERROR");
        value.put("summary", "Wrong result");
        value.put("analysis", "Analysis");
        value.put("evidenceSufficiency", "SUFFICIENT");
        value.put("evidence", List.of(Map.of("lineStart", 99, "lineEnd", 99, "explanation", "Invalid")));
        value.put("suggestions", List.of("Fix it"));
        try (Server server = new Server(200, answer(json.writeValueAsString(value)), 0)) {
            AiDiagnosisException error = assertThrows(AiDiagnosisException.class,
                () -> server.client(1000).diagnose(context));
            assertEquals("MODEL_RESPONSE", error.code());
        }
    }

    @Test
    void treatsReadTimeoutAsTransientFailure() throws Exception {
        try (Server server = new Server(200, answer("{}"), 700)) {
            AiDiagnosisException error = assertThrows(AiDiagnosisException.class,
                () -> server.client(200).diagnose(context));
            assertTrue(error.retryable());
        }
    }

    private String answer(String content) {
        Map<String, Object> message = Map.of("role", "assistant", "content", content);
        Map<String, Object> choice = Map.of("index", 0, "message", message, "finish_reason", "stop");
        Map<String, Object> usage = Map.of("prompt_tokens", 10, "completion_tokens", 10, "total_tokens", 20);
        return json.writeValueAsString(Map.of("id", "chatcmpl-test", "object", "chat.completion",
            "created", 1, "model", "test-model", "choices", List.of(choice), "usage", usage));
    }

    private final class Server implements AutoCloseable {
        private final HttpServer server;
        private final long delayMs;
        private volatile String requestBody = "";
        private volatile String authorization = "";

        private Server(int status, String response, long delayMs) throws IOException {
            this.delayMs = delayMs;
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/v1/chat/completions", exchange -> handle(exchange, status, response));
            server.start();
        }

        private AiDiagnosisModelClient client(int readTimeoutMs) {
            AiDiagnosisProperties properties = new AiDiagnosisProperties();
            properties.getModel().setBaseUrl("http://127.0.0.1:" + server.getAddress().getPort() + "/v1");
            properties.getModel().setName("test-model");
            properties.getModel().setApiKey("test-key");
            properties.getModel().setReadTimeoutMs(readTimeoutMs);
            return new AiDiagnosisModelClient(properties, json);
        }

        private void handle(HttpExchange exchange, int status, String response) throws IOException {
            requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            authorization = exchange.getRequestHeaders().getFirst("Authorization");
            if (delayMs > 0) {
                try { Thread.sleep(delayMs); } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        }

        private String requestBody() { return requestBody; }
        private String authorization() { return authorization; }
        @Override public void close() { server.stop(0); }
    }
}
