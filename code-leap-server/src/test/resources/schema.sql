-- H2（MySQL 模式）测试库结构，对应线上表；只保留被测字段
DROP TABLE IF EXISTS user_session;
DROP TABLE IF EXISTS judge_case_result;
DROP TABLE IF EXISTS judge_submission;
DROP TABLE IF EXISTS problem_answer;
DROP TABLE IF EXISTS problem_reference_solution;
DROP TABLE IF EXISTS problem_tag;
DROP TABLE IF EXISTS problem_template;
DROP TABLE IF EXISTS problem_test_case;
DROP TABLE IF EXISTS knowledge_tag;
DROP TABLE IF EXISTS problem;
DROP TABLE IF EXISTS sys_user_role;
DROP TABLE IF EXISTS sys_user;
DROP TABLE IF EXISTS sys_role;

CREATE TABLE sys_role (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    role_code   VARCHAR(50)  NOT NULL,
    role_name   VARCHAR(50)  NOT NULL,
    description VARCHAR(255),
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_role_code UNIQUE (role_code)
);

CREATE TABLE sys_user (
    id              BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    username        VARCHAR(50)  NOT NULL,
    password        VARCHAR(255) NOT NULL,
    nickname        VARCHAR(50),
    email           VARCHAR(100),
    avatar          VARCHAR(500),
    gender          TINYINT               DEFAULT 0,
    status          TINYINT      NOT NULL DEFAULT 0,
    last_login_time DATETIME,
    create_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted         TINYINT      NOT NULL DEFAULT 0,
    CONSTRAINT uk_username_deleted UNIQUE (username, deleted),
    CONSTRAINT uk_email_deleted UNIQUE (email, deleted)
);

CREATE TABLE sys_user_role (
    id          BIGINT   NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT   NOT NULL,
    role_id     BIGINT   NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_user_role UNIQUE (user_id, role_id)
);

CREATE TABLE user_session (
    id           VARCHAR(36)  NOT NULL PRIMARY KEY,
    user_id      BIGINT       NOT NULL,
    token_hash   CHAR(64)     NOT NULL,
    expires_at   DATETIME     NOT NULL,
    revoked_at   DATETIME,
    last_used_at DATETIME     NOT NULL,
    create_time  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ip_address   VARCHAR(64),
    user_agent   VARCHAR(255),
    CONSTRAINT uk_session_token_hash UNIQUE (token_hash)
);

CREATE TABLE problem (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    title         VARCHAR(200) NOT NULL,
    difficulty    TINYINT      NOT NULL DEFAULT 1,
    problem_type  VARCHAR(20)  NOT NULL DEFAULT 'PROGRAMMING',
    description   CLOB,
    input_desc    CLOB,
    output_desc   CLOB,
    sample_input  CLOB,
    sample_output CLOB,
    time_complexity  VARCHAR(50),
    space_complexity VARCHAR(50),
    time_limit_ms  INT          NOT NULL DEFAULT 1000,
    memory_limit_mb INT         NOT NULL DEFAULT 256,
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted       TINYINT      NOT NULL DEFAULT 0
);

CREATE TABLE problem_test_case (
    id          BIGINT   NOT NULL AUTO_INCREMENT PRIMARY KEY,
    problem_id  BIGINT   NOT NULL,
    input       CLOB,
    output      CLOB,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE problem_template (
    id          BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    problem_id  BIGINT      NOT NULL,
    language    VARCHAR(20) NOT NULL,
    code        CLOB,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_problem_language UNIQUE (problem_id, language)
);

CREATE TABLE knowledge_tag (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name        VARCHAR(50)  NOT NULL,
    description VARCHAR(255),
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_tag_name UNIQUE (name)
);

CREATE TABLE problem_tag (
    id          BIGINT   NOT NULL AUTO_INCREMENT PRIMARY KEY,
    problem_id  BIGINT   NOT NULL,
    tag_id      BIGINT   NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_problem_tag UNIQUE (problem_id, tag_id)
);

CREATE TABLE judge_submission (
    id             BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id        BIGINT       NOT NULL,
    problem_id     BIGINT       NOT NULL,
    language       VARCHAR(20)  NOT NULL,
    code           CLOB         NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    time_used_ms   INT          NOT NULL DEFAULT 0,
    memory_used_kb INT          NOT NULL DEFAULT 0,
    error_message  CLOB,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at     DATETIME,
    finished_at    DATETIME,
    lease_owner    VARCHAR(64),
    lease_until    DATETIME,
    attempt_count  INT          NOT NULL DEFAULT 0,
    next_attempt_at DATETIME
);

CREATE TABLE problem_answer (
    problem_id       BIGINT   NOT NULL PRIMARY KEY,
    reference_answer CLOB     NOT NULL,
    create_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE problem_reference_solution (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    problem_id  BIGINT      NOT NULL,
    language    VARCHAR(20) NOT NULL,
    code        CLOB        NOT NULL,
    verified    TINYINT     NOT NULL DEFAULT 1,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_reference_problem_language UNIQUE (problem_id, language)
);

CREATE TABLE judge_case_result (
    id             BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    submission_id  BIGINT       NOT NULL,
    case_no        INT          NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    time_used_ms   INT          NOT NULL DEFAULT 0,
    memory_used_kb INT          NOT NULL DEFAULT 0,
    message        CLOB,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_submission_case UNIQUE (submission_id, case_no)
);

INSERT INTO sys_role (role_code, role_name) VALUES ('USER', '普通用户'), ('ADMIN', '管理员');
