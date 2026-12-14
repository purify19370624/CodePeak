package com.codeleap.problem.entity;

import java.time.LocalDateTime;

import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import lombok.Data;

/** 表 knowledge_tag：知识点字典，题目通过 problem_tag 绑定。 */
@Data
@TableName("knowledge_tag")
public class KnowledgeTag {

    @TableId
    private Long id;
    private String name;
    private String description;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
