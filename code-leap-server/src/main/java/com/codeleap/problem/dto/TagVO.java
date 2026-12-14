package com.codeleap.problem.dto;

import com.codeleap.problem.entity.KnowledgeTag;

/** 题目上展示用的知识点，只带 id 和名称。 */
public record TagVO(Long id, String name) {

    public static TagVO of(KnowledgeTag tag) {
        return new TagVO(tag.getId(), tag.getName());
    }
}
