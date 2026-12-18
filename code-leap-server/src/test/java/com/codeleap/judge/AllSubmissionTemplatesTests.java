package com.codeleap.judge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.util.Map;

import com.codeleap.problem.version.FullTemplateCatalog;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import org.junit.jupiter.api.Test;

/** 对 100 道题 × 5 种语言逐条检查函数模板与后端入口拼接。 */
class AllSubmissionTemplatesTests {

    private static final TypeReference<Map<String, Map<String, String>>> TYPE = new TypeReference<>() { };

    @Test
    void everyProblemHasExactlyOneBackendEntrypointForEveryLanguage() throws Exception {
        ObjectMapper objectMapper = new ObjectMapper();
        Map<String, Map<String, String>> templates;
        try (InputStream input = getClass().getResourceAsStream("/problem-templates/full-templates.json")) {
            assertNotNull(input);
            templates = objectMapper.readValue(input, TYPE);
        }
        FullTemplateCatalog catalog = new FullTemplateCatalog(objectMapper);
        assertEquals(100, templates.size());
        int checked = 0;
        for (Map.Entry<String, Map<String, String>> problem : templates.entrySet()) {
            assertEquals(5, problem.getValue().size(), "问题 " + problem.getKey() + " 语言数量不正确");
            for (JudgeLanguage language : JudgeLanguage.values()) {
                String complete = catalog.completeTemplate(Long.valueOf(problem.getKey()), language.key());
                assertNotNull(complete, problem.getKey() + "/" + language.key() + " 缺少模板");
                String marker = language.harnessMarker();
                int markerIndex = complete.indexOf(marker);
                assertTrue(markerIndex > 0, problem.getKey() + "/" + language.key() + " 缺少入口分隔标记");
                String editable = complete.substring(0, markerIndex).strip();
                assertFalse(JudgeCodePreparer.hasEntrypoint(language, editable),
                    problem.getKey() + "/" + language.key() + " 函数模板不应包含入口");

                String prepared = JudgeCodePreparer.prepare(language, editable, complete);
                assertTrue(JudgeCodePreparer.hasEntrypoint(language, prepared),
                    problem.getKey() + "/" + language.key() + " 后端未补出入口");
                assertEquals(complete.strip(), prepared.strip(),
                    problem.getKey() + "/" + language.key() + " 拼接结果与完整模板不一致");
                checked++;
            }
        }
        assertEquals(500, checked);
    }
}
