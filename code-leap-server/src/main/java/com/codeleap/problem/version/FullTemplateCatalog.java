package com.codeleap.problem.version;

import java.io.InputStream;
import java.util.Map;

import com.codeleap.judge.JudgeLanguage;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Service;

/** 仅由后端判题与验题使用的完整入口模板，不返回给前端或管理员模板编辑器。 */
@Service
public class FullTemplateCatalog {

    private static final String RESOURCE = "/problem-templates/full-templates.json";
    private static final TypeReference<Map<String, Map<String, String>>> TYPE = new TypeReference<>() { };

    private final Map<String, Map<String, String>> templates;

    public FullTemplateCatalog(ObjectMapper objectMapper) {
        try (InputStream input = FullTemplateCatalog.class.getResourceAsStream(RESOURCE)) {
            if (input == null) {
                throw new IllegalStateException("缺少后端判题入口模板：" + RESOURCE);
            }
            this.templates = objectMapper.readValue(input, TYPE);
        } catch (Exception e) {
            throw new IllegalStateException("无法加载后端判题入口模板", e);
        }
    }

    public String completeTemplate(Long problemId, String languageKey) {
        JudgeLanguage language = JudgeLanguage.fromKey(languageKey);
        Map<String, String> problemTemplates = templates.get(String.valueOf(problemId));
        return problemTemplates == null ? null : problemTemplates.get(language.key());
    }
}
