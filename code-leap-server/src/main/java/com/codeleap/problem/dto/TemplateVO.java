package com.codeleap.problem.dto;

import com.codeleap.problem.entity.ProblemTemplate;

public record TemplateVO(Long id, String language, String code) {

    public static TemplateVO of(ProblemTemplate template) {
        return new TemplateVO(template.getId(), template.getLanguage(), template.getCode());
    }
}
