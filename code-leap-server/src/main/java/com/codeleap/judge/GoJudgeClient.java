package com.codeleap.judge;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

/**
 * go-judge HTTP 客户端。Spring Boot 只通过这里调用 /run 和 /file，不在本进程执行用户代码。
 * judge.base-url 为空时不报启动错误，判题任务会以 SE 结束，方便先部署后端。
 */
@Service
public class GoJudgeClient {

    private static final Logger log = LoggerFactory.getLogger(GoJudgeClient.class);
    private static final List<String> ENV = List.of(
        "PATH=/usr/local/sbin:/usr/local/bin:/usr/sbin:/usr/bin:/sbin:/bin",
        "LANG=C.UTF-8", "LC_ALL=C.UTF-8", "HOME=/w", "TMPDIR=/w", "PYTHONIOENCODING=utf-8");
    private static final long MIN_OUTPUT = 64 * 1024;
    private static final long MAX_OUTPUT = 32 * 1024 * 1024;
    private static final List<String> JAVA_SECURITY_FILES = List.of("java.security", "java.policy", "nss.cfg");

    private final RestClient restClient;
    private final HttpClient healthHttpClient;
    private final String healthBaseUrl;
    private final String authToken;

    public GoJudgeClient(String baseUrl) {
        this(baseUrl, "");
    }

    @Autowired
    public GoJudgeClient(@Value("${judge.base-url:}") String baseUrl,
                         @Value("${judge.auth-token:}") String authToken) {
        this.authToken = authToken == null ? "" : authToken.trim();
        if (!StringUtils.hasText(baseUrl)) {
            this.restClient = null;
            this.healthHttpClient = null;
            this.healthBaseUrl = null;
            return;
        }
        this.healthBaseUrl = baseUrl.trim().replaceAll("/+$", "");
        this.healthHttpClient = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(120));
        RestClient.Builder builder = RestClient.builder()
            .baseUrl(baseUrl.trim().replaceAll("/+$", ""))
            .requestFactory(requestFactory);
        if (!this.authToken.isEmpty()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + this.authToken);
        }
        this.restClient = builder.build();
    }

    public Result compile(JudgeLanguage language, String code) {
        Map<String, Object> cmd = baseCommand(language.compileArgs(),
            language.compileCpuMs(), language.compileClockMs(), language.compileMemoryMb(), 256);
        cmd.put("files", List.of(Map.of("content", ""),
            Map.of("name", "stdout", "max", 64 * 1024),
            Map.of("name", "stderr", "max", 64 * 1024)));
        Map<String, Object> copyIn = new LinkedHashMap<>();
        copyIn.put(language.sourceName(), Map.of("content", code));
        addJavaSecurity(language, copyIn);
        cmd.put("copyIn", copyIn);
        cmd.put("copyOut", List.of("stdout", "stderr"));
        if (language.artifactName() != null) {
            cmd.put("copyOutCached", List.of(language.artifactName()));
            cmd.put("copyOutMax", 64L * 1024 * 1024);
        }
        List<Result> results = send(List.of(cmd));
        if (results.isEmpty()) {
            throw new IllegalStateException("go-judge 返回空结果");
        }
        return results.get(0);
    }

    public Result run(JudgeLanguage language, String fileId, String code, String input,
                      int timeLimitMs, int memoryLimitMb, String expectedOutput) {
        return runBatch(language, fileId, code,
            List.of(new RunSpec(input, expectedOutput)), timeLimitMs, memoryLimitMb).get(0);
    }

    /** 一次 HTTP 请求运行多个独立测试点，返回结果顺序与传入顺序一致。 */
    public List<Result> runBatch(JudgeLanguage language, String fileId, String code,
                                 List<RunSpec> cases, int timeLimitMs, int memoryLimitMb) {
        if (cases == null || cases.isEmpty()) {
            return List.of();
        }
        List<Map<String, Object>> commands = cases.stream()
            .map(item -> runCommand(language, fileId, code, item.input(),
                timeLimitMs, memoryLimitMb, item.expectedOutput()))
            .toList();
        List<Result> results = send(commands);
        if (results.size() != cases.size()) {
            throw new IllegalStateException("go-judge 返回结果数量与测试点数量不一致");
        }
        return results;
    }

    private Map<String, Object> runCommand(JudgeLanguage language, String fileId, String code,
                                           String input, int timeLimitMs, int memoryLimitMb,
                                           String expectedOutput) {
        long maxOutput = outputLimitFor(expectedOutput);
        Map<String, Object> cmd = baseCommand(language.runArgs(memoryLimitMb),
            timeLimitMs, timeLimitMs, memoryLimitMb, memoryLimitMb);
        cmd.put("files", List.of(
            Map.of("content", input == null ? "" : input),
            Map.of("name", "stdout", "max", maxOutput),
            Map.of("name", "stderr", "max", 64 * 1024)));
        Map<String, Object> copyIn = new LinkedHashMap<>();
        if (language.artifactName() == null) {
            copyIn.put(language.sourceName(), Map.of("content", code));
        } else {
            copyIn.put(language.artifactName(), Map.of("fileId", fileId));
        }
        addJavaSecurity(language, copyIn);
        cmd.put("copyIn", copyIn);
        cmd.put("copyOut", List.of("stdout", "stderr"));
        return cmd;
    }

    private static void addJavaSecurity(JudgeLanguage language, Map<String, Object> copyIn) {
        if (language != JudgeLanguage.JAVA) {
            return;
        }
        for (String name : JAVA_SECURITY_FILES) {
            copyIn.put("jhome/conf/security/" + name,
                Map.of("src", "/etc/java-21-openjdk/security/" + name));
        }
    }

    public void deleteFile(String fileId) {
        if (restClient == null || !StringUtils.hasText(fileId)) {
            return;
        }
        try {
            restClient.delete().uri("/file/{id}", fileId).retrieve().toBodilessEntity();
        } catch (RestClientException e) {
            // 文件过期或沙盒重启都会让删除失败，不影响已完成的判题结果
            log.warn("删除 go-judge 缓存文件失败：{}", fileId, e);
        }
    }

    public boolean isAuthConfigured() {
        return !authToken.isEmpty();
    }

    /** 供就绪探针使用的短超时检查，不让判题机故障拖住健康接口。 */
    public boolean isHealthy() {
        if (healthHttpClient == null || healthBaseUrl == null) {
            return false;
        }
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create(healthBaseUrl + "/version"))
                .timeout(Duration.ofSeconds(2))
                .GET();
            if (!authToken.isEmpty()) {
                builder.header(HttpHeaders.AUTHORIZATION, "Bearer " + authToken);
            }
            HttpRequest request = builder.build();
            HttpResponse<Void> response = healthHttpClient.send(request, HttpResponse.BodyHandlers.discarding());
            return response.statusCode() >= 200 && response.statusCode() < 300;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        } catch (Exception e) {
            return false;
        }
    }

    private Map<String, Object> baseCommand(List<String> args, long cpuMs, long clockMs,
                                            int memoryMb, int stackMb) {
        Map<String, Object> cmd = new LinkedHashMap<>();
        cmd.put("args", args);
        cmd.put("env", ENV);
        cmd.put("cpuLimit", cpuMs * 1_000_000L);
        cmd.put("clockLimit", clockMs * 1_000_000L);
        cmd.put("memoryLimit", memoryMb * 1024L * 1024L);
        cmd.put("stackLimit", stackMb * 1024L * 1024L);
        cmd.put("procLimit", 64);
        return cmd;
    }

    private List<Result> send(List<Map<String, Object>> commands) {
        if (restClient == null) {
            throw new IllegalStateException("未配置 judge.base-url（环境变量 JUDGE_URL）");
        }
        Result[] results = restClient.post()
            .uri("/run")
            .contentType(MediaType.APPLICATION_JSON)
            .body(Map.of("cmd", commands))
            .retrieve()
            .body(Result[].class);
        if (results == null) {
            throw new IllegalStateException("go-judge 返回空结果");
        }
        return List.of(results);
    }

    public static long outputLimitFor(String expectedOutput) {
        long expected = expectedOutput == null ? 0 : expectedOutput.getBytes(StandardCharsets.UTF_8).length;
        return Math.min(MAX_OUTPUT, Math.max(MIN_OUTPUT, expected * 2L + 1024));
    }

    public record RunSpec(String input, String expectedOutput) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(
        String status,
        Integer exitStatus,
        Long time,
        Long memory,
        Long runTime,
        Map<String, String> files,
        Map<String, String> fileIds
    ) {
    }
}
