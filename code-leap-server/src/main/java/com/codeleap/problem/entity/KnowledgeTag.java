package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.mybatisflex.annotation.Id;
import com.mybatisflex.annotation.KeyType;
import com.mybatisflex.annotation.Table;

import lombok.Data;

/** 表 knowledge_tag：知识点字典，题目通过 problem_tag 绑定。 */
@Data
@Table("knowledge_tag")
public class KnowledgeTag {

    @Id(keyType = KeyType.Auto)
    private Long id;
    private String name;
    private String description;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
