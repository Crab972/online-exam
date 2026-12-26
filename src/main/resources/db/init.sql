-- ============================================================
-- 在线考试系统 - 数据库初始化脚本
-- 数据库: online_exam
-- 引擎: InnoDB | 字符集: utf8mb4
-- ============================================================

CREATE DATABASE IF NOT EXISTS online_exam
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE online_exam;

-- ============================================================
-- 1. 用户表 (exam_user)
-- ============================================================
DROP TABLE IF EXISTS exam_user;
CREATE TABLE exam_user (
    id              BIGINT          NOT NULL AUTO_INCREMENT  COMMENT '用户ID',
    username        VARCHAR(50)     NOT NULL                 COMMENT '用户名（登录账号）',
    password        VARCHAR(255)    NOT NULL                 COMMENT '密码（BCrypt加密）',
    real_name       VARCHAR(50)     DEFAULT NULL             COMMENT '真实姓名',
    role            ENUM('teacher','student') NOT NULL       COMMENT '角色：teacher=教师, student=学生',
    email           VARCHAR(100)    DEFAULT NULL             COMMENT '邮箱',
    phone           VARCHAR(20)     DEFAULT NULL             COMMENT '手机号',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT(1)      NOT NULL DEFAULT 0       COMMENT '逻辑删除：0=未删除, 1=已删除',
    PRIMARY KEY (id),
    UNIQUE KEY uk_username (username),
    KEY idx_role (role),
    KEY idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='用户表';

-- ============================================================
-- 2. 题目表 (exam_question)
-- ============================================================
DROP TABLE IF EXISTS exam_question;
CREATE TABLE exam_question (
    id              BIGINT          NOT NULL AUTO_INCREMENT  COMMENT '题目ID',
    content         TEXT            NOT NULL                 COMMENT '题干内容',
    type            ENUM('single','multi','judge') NOT NULL  COMMENT '题型：single=单选, multi=多选, judge=判断',
    options         JSON            DEFAULT NULL             COMMENT '选项（JSON格式，如["A.选项一","B.选项二"]）',
    answer          VARCHAR(500)    NOT NULL                 COMMENT '正确答案（单选/判断存字母，多选存逗号分隔字母）',
    analysis        TEXT            DEFAULT NULL             COMMENT '题目解析',
    difficulty      ENUM('easy','medium','hard') NOT NULL DEFAULT 'medium' COMMENT '难度：easy=简单, medium=中等, hard=困难',
    knowledge_point VARCHAR(200)    DEFAULT NULL             COMMENT '知识点',
    create_user_id  BIGINT          DEFAULT NULL             COMMENT '创建者ID（教师）',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT(1)      NOT NULL DEFAULT 0       COMMENT '逻辑删除：0=未删除, 1=已删除',
    PRIMARY KEY (id),
    KEY idx_type (type),
    KEY idx_difficulty (difficulty),
    KEY idx_knowledge_point (knowledge_point),
    KEY idx_create_user_id (create_user_id),
    KEY idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='题目表';

-- ============================================================
-- 3. 试卷表 (exam_paper)
-- ============================================================
DROP TABLE IF EXISTS exam_paper;
CREATE TABLE exam_paper (
    id              BIGINT          NOT NULL AUTO_INCREMENT  COMMENT '试卷ID',
    title           VARCHAR(200)    NOT NULL                 COMMENT '试卷标题',
    description     TEXT            DEFAULT NULL             COMMENT '试卷描述',
    total_score     INT             NOT NULL DEFAULT 0       COMMENT '试卷总分',
    duration        INT             DEFAULT NULL             COMMENT '考试时长（分钟，NULL表示不限时）',
    create_user_id  BIGINT          NOT NULL                 COMMENT '创建者ID（教师）',
    status          ENUM('draft','published') NOT NULL DEFAULT 'draft' COMMENT '状态：draft=草稿, published=已发布',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    update_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    deleted         TINYINT(1)      NOT NULL DEFAULT 0       COMMENT '逻辑删除：0=未删除, 1=已删除',
    PRIMARY KEY (id),
    KEY idx_create_user_id (create_user_id),
    KEY idx_status (status),
    KEY idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='试卷表';

-- ============================================================
-- 4. 试卷题目关联表 (exam_paper_question)
--    体现试卷与题目的多对多关系
-- ============================================================
DROP TABLE IF EXISTS exam_paper_question;
CREATE TABLE exam_paper_question (
    id              BIGINT          NOT NULL AUTO_INCREMENT  COMMENT '关联ID',
    paper_id        BIGINT          NOT NULL                 COMMENT '试卷ID',
    question_id     BIGINT          NOT NULL                 COMMENT '题目ID',
    score           INT             NOT NULL DEFAULT 0       COMMENT '该题分值',
    sort_order      INT             NOT NULL DEFAULT 0       COMMENT '排序号（题目在试卷中的顺序）',
    deleted         TINYINT(1)      NOT NULL DEFAULT 0       COMMENT '逻辑删除：0=未删除, 1=已删除',
    PRIMARY KEY (id),
    KEY idx_paper_id (paper_id),
    KEY idx_question_id (question_id),
    KEY idx_deleted (deleted)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='试卷题目关联表';

-- ============================================================
-- 5. 考试记录表 (exam_record)
-- ============================================================
DROP TABLE IF EXISTS exam_record;
CREATE TABLE exam_record (
    id              BIGINT          NOT NULL AUTO_INCREMENT  COMMENT '考试记录ID',
    user_id         BIGINT          NOT NULL                 COMMENT '考生ID',
    paper_id        BIGINT          NOT NULL                 COMMENT '试卷ID',
    start_time      DATETIME        DEFAULT NULL             COMMENT '开始答题时间',
    end_time        DATETIME        DEFAULT NULL             COMMENT '结束答题时间（截止时间）',
    submit_time     DATETIME        DEFAULT NULL             COMMENT '实际提交时间',
    status          ENUM('in_progress','submitted') NOT NULL DEFAULT 'in_progress' COMMENT '状态：in_progress=进行中, submitted=已提交',
    total_score     INT             NOT NULL DEFAULT 0       COMMENT '得分',
    correct_count   INT             NOT NULL DEFAULT 0       COMMENT '答对题数',
    question_count  INT             NOT NULL DEFAULT 0       COMMENT '总题数',
    correct_rate    DECIMAL(5,2)    DEFAULT 0.00             COMMENT '正确率(答对题数/总题数*100)',
    assigned        INT             NOT NULL DEFAULT 0       COMMENT '剩余指派次数：教师指派+1，学生重做-1',
    create_time     DATETIME        NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (id),
    KEY idx_user_id (user_id),
    KEY idx_paper_id (paper_id),
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='考试记录表';

-- 兼容已存在的 exam_record 表，增量添加新字段（忽略字段已存在的错误）
ALTER TABLE exam_record
    ADD COLUMN IF NOT EXISTS correct_count INT NOT NULL DEFAULT 0 COMMENT '答对题数' AFTER total_score,
    ADD COLUMN IF NOT EXISTS question_count INT NOT NULL DEFAULT 0 COMMENT '总题数' AFTER correct_count,
    ADD COLUMN IF NOT EXISTS correct_rate DECIMAL(5,2) DEFAULT 0.00 COMMENT '正确率(答对题数/总题数*100)' AFTER question_count;

-- ============================================================
-- 6. 答题明细表 (exam_answer)
-- ============================================================
DROP TABLE IF EXISTS exam_answer;
CREATE TABLE exam_answer (
    id              BIGINT          NOT NULL AUTO_INCREMENT  COMMENT '答题明细ID',
    record_id       BIGINT          NOT NULL                 COMMENT '考试记录ID',
    question_id     BIGINT          NOT NULL                 COMMENT '题目ID',
    user_answer     VARCHAR(500)    DEFAULT NULL             COMMENT '考生答案',
    is_correct      TINYINT(1)      NOT NULL DEFAULT 0       COMMENT '是否答对：0=错误, 1=正确',
    score           INT             NOT NULL DEFAULT 0       COMMENT '该题得分',
    PRIMARY KEY (id),
    KEY idx_record_id (record_id),
    KEY idx_question_id (question_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='答题明细表';

-- ============================================================
-- 初始化测试数据（可选）
-- ============================================================
-- 插入一个默认教师账号（密码: admin123，BCrypt加密后）
-- INSERT INTO exam_user (username, password, real_name, role) VALUES
-- ('admin', '$2a$10$...', '管理员', 'teacher');
