-- 题库模块表结构（MySQL 8）：部署时手工执行一次
CREATE TABLE IF NOT EXISTS problem (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '题目ID',
    title         VARCHAR(200) NOT NULL COMMENT '标题',
    difficulty    TINYINT      NOT NULL DEFAULT 1 COMMENT '难度 1简单 2中等 3困难',
    problem_type  VARCHAR(20)  NOT NULL DEFAULT 'PROGRAMMING' COMMENT '题型 PROGRAMMING/CHOICE/FILL',
    description   LONGTEXT COMMENT '题目描述',
    input_desc    LONGTEXT COMMENT '输入说明',
    output_desc   LONGTEXT COMMENT '输出说明',
    sample_input  LONGTEXT COMMENT '样例输入',
    sample_output LONGTEXT COMMENT '样例输出',
    time_complexity  VARCHAR(50) COMMENT '时间复杂度，如 O(n log n)',
    space_complexity VARCHAR(50) COMMENT '空间复杂度，如 O(n)',
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted       TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除',
    PRIMARY KEY (id),
    KEY idx_difficulty (difficulty),
    KEY idx_problem_type (problem_type),
    KEY idx_title (title)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='题目';

CREATE TABLE IF NOT EXISTS problem_test_case (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '用例ID',
    problem_id  BIGINT   NOT NULL COMMENT '题目ID',
    input       LONGTEXT COMMENT '输入数据',
    output      LONGTEXT COMMENT '期望输出',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_problem_id (problem_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='测试用例';

CREATE TABLE IF NOT EXISTS problem_template (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '模板ID',
    problem_id  BIGINT      NOT NULL COMMENT '题目ID',
    language    VARCHAR(20) NOT NULL COMMENT '语言，如 cpp/java/python',
    code        LONGTEXT COMMENT '初始代码',
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_problem_language (problem_id, language)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='代码模板';

CREATE TABLE IF NOT EXISTS knowledge_tag (
    id          BIGINT       NOT NULL AUTO_INCREMENT COMMENT '标签ID',
    name        VARCHAR(50)  NOT NULL COMMENT '知识点名称',
    description VARCHAR(255) COMMENT '说明',
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_tag_name (name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='知识点标签';

CREATE TABLE IF NOT EXISTS problem_tag (
    id          BIGINT   NOT NULL AUTO_INCREMENT COMMENT '关联ID',
    problem_id  BIGINT   NOT NULL COMMENT '题目ID',
    tag_id      BIGINT   NOT NULL COMMENT '标签ID',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_problem_tag (problem_id, tag_id),
    KEY idx_tag_id (tag_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='题目-知识点关联';
