-- H2（MySQL 模式）测试库结构，对应线上表；只保留被测字段
DROP TABLE IF EXISTS user_activity_event;
DROP TABLE IF EXISTS user_activity_daily;
DROP TABLE IF EXISTS daily_stats;
DROP TABLE IF EXISTS daily_recommend_config;
DROP TABLE IF EXISTS user_problem_favorite;
DROP TABLE IF EXISTS problem_favorite_item;
DROP TABLE IF EXISTS problem_favorite_folder;
DROP TABLE IF EXISTS user_session;
DROP TABLE IF EXISTS learning_event;
DROP TABLE IF EXISTS problem_version_validation;
DROP TABLE IF EXISTS problem_version_reference_solution;
DROP TABLE IF EXISTS problem_version_hint;
DROP TABLE IF EXISTS problem_version_tag;
DROP TABLE IF EXISTS problem_version_template;
DROP TABLE IF EXISTS problem_version_test_case;
DROP TABLE IF EXISTS problem_version;
DROP TABLE IF EXISTS judge_case_result;
DROP TABLE IF EXISTS judge_submission;
DROP TABLE IF EXISTS problem_hint;
DROP TABLE IF EXISTS problem_answer;
DROP TABLE IF EXISTS problem_solution_post;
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
    problem_no    INT          NOT NULL DEFAULT 0,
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
    published_version_id BIGINT,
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

CREATE TABLE problem_hint (
    id          BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    problem_id  BIGINT       NOT NULL,
    hint_no     INT          NOT NULL,
    content     VARCHAR(500) NOT NULL,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_problem_hint_no UNIQUE (problem_id, hint_no)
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
    problem_version_id BIGINT,
    language       VARCHAR(20)  NOT NULL,
    code           CLOB         NOT NULL,
    status         VARCHAR(16)  NOT NULL,
    time_used_ms   INT          NOT NULL DEFAULT 0,
    memory_used_kb INT          NOT NULL DEFAULT 0,
    error_message  CLOB,
    diagnosis_category VARCHAR(32),
    diagnosis_case_no INT,
    create_time    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    started_at     DATETIME,
    finished_at    DATETIME,
    lease_owner    VARCHAR(64),
    lease_until    DATETIME,
    attempt_count  INT          NOT NULL DEFAULT 0,
    next_attempt_at DATETIME,
    admission_ticket VARCHAR(36),
    CONSTRAINT uk_judge_admission_ticket UNIQUE (admission_ticket)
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

CREATE TABLE problem_solution_post (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    problem_id  BIGINT       NOT NULL,
    user_id     BIGINT       NOT NULL,
    title       VARCHAR(100) NOT NULL,
    content     CLOB         NOT NULL,
    language    VARCHAR(20)  NOT NULL,
    code        CLOB,
    create_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted     TINYINT      NOT NULL DEFAULT 0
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

CREATE TABLE problem_version (
    id                 BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    problem_id         BIGINT       NOT NULL,
    version_no         INT          NOT NULL,
    status             VARCHAR(24)  NOT NULL,
    title              VARCHAR(200) NOT NULL,
    difficulty         TINYINT      NOT NULL,
    problem_type       VARCHAR(20)  NOT NULL,
    description        CLOB,
    input_desc         CLOB,
    output_desc        CLOB,
    sample_input       CLOB,
    sample_output      CLOB,
    time_complexity    VARCHAR(50),
    space_complexity   VARCHAR(50),
    time_limit_ms      INT          NOT NULL,
    memory_limit_mb    INT          NOT NULL,
    reference_answer   CLOB         NOT NULL,
    validation_status  VARCHAR(20)  NOT NULL,
    validation_message VARCHAR(2048),
    create_time        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at       DATETIME,
    CONSTRAINT uk_problem_version_no UNIQUE (problem_id, version_no)
);

CREATE TABLE problem_version_test_case (
    id         BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version_id BIGINT NOT NULL,
    case_no    INT    NOT NULL,
    input      CLOB,
    output     CLOB,
    CONSTRAINT uk_version_case_no UNIQUE (version_id, case_no)
);

CREATE TABLE problem_version_template (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version_id BIGINT      NOT NULL,
    language   VARCHAR(20) NOT NULL,
    code       CLOB,
    CONSTRAINT uk_version_template_language UNIQUE (version_id, language)
);

CREATE TABLE problem_version_tag (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version_id BIGINT      NOT NULL,
    tag_id     BIGINT      NOT NULL,
    tag_name   VARCHAR(50) NOT NULL,
    CONSTRAINT uk_version_tag UNIQUE (version_id, tag_id)
);

CREATE TABLE problem_version_hint (
    id         BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version_id BIGINT       NOT NULL,
    hint_no    INT          NOT NULL,
    content    VARCHAR(500) NOT NULL,
    CONSTRAINT uk_version_hint_no UNIQUE (version_id, hint_no)
);

CREATE TABLE problem_version_reference_solution (
    id         BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version_id BIGINT      NOT NULL,
    language   VARCHAR(20) NOT NULL,
    code       CLOB        NOT NULL,
    CONSTRAINT uk_version_solution_language UNIQUE (version_id, language)
);

CREATE TABLE problem_version_validation (
    id           BIGINT      NOT NULL AUTO_INCREMENT PRIMARY KEY,
    version_id   BIGINT      NOT NULL,
    language     VARCHAR(20) NOT NULL,
    status       VARCHAR(20) NOT NULL,
    passed_cases INT         NOT NULL DEFAULT 0,
    total_cases  INT         NOT NULL DEFAULT 0,
    time_used_ms INT         NOT NULL DEFAULT 0,
    message      VARCHAR(2048),
    create_time  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE learning_event (
    id            BIGINT       NOT NULL AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT       NOT NULL,
    problem_id    BIGINT       NOT NULL,
    problem_version_id BIGINT,
    submission_id BIGINT,
    event_type    VARCHAR(32)  NOT NULL,
    detail        VARCHAR(500),
    create_time   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE user_activity_event (
    event_id      VARCHAR(64) NOT NULL PRIMARY KEY,
    user_id       BIGINT      NOT NULL,
    activity_date DATE        NOT NULL,
    delta         INT         NOT NULL,
    occurred_at   TIMESTAMP WITH TIME ZONE NOT NULL,
    create_time   DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE user_activity_daily (
    user_id        BIGINT   NOT NULL,
    activity_date  DATE     NOT NULL,
    activity_count INT      NOT NULL DEFAULT 0,
    create_time    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time    DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, activity_date)
);

CREATE TABLE daily_stats (
    stat_date        DATE   NOT NULL,
    problem_id       BIGINT NOT NULL,
    submission_count BIGINT NOT NULL DEFAULT 0,
    user_count       BIGINT NOT NULL DEFAULT 0,
    create_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time      DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (stat_date, problem_id)
);

CREATE TABLE daily_recommend_config (
    config_date           DATE        NOT NULL PRIMARY KEY,
    limit_n               INT         NOT NULL,
    yesterday_submissions BIGINT      NOT NULL DEFAULT 0,
    algorithm_mode        VARCHAR(32) NOT NULL,
    previous_limit_n      INT,
    source_date           DATE,
    candidate_count       INT         NOT NULL DEFAULT 0,
    create_time           DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time           DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE user_problem_favorite (
    user_id     BIGINT   NOT NULL,
    problem_id  BIGINT   NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (user_id, problem_id)
);

CREATE TABLE problem_favorite_folder (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id     BIGINT      NOT NULL,
    name        VARCHAR(50) NOT NULL,
    create_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_favorite_folder_name UNIQUE (user_id, name)
);

CREATE TABLE problem_favorite_item (
    user_id     BIGINT   NOT NULL,
    folder_id   BIGINT   NOT NULL,
    problem_id  BIGINT   NOT NULL,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (folder_id, problem_id)
);

INSERT INTO sys_role (role_code, role_name) VALUES ('USER', '普通用户'), ('ADMIN', '管理员');
