-- ============================================================
-- 迁移：将 exam_record.assigned 从 TINYINT(1) 改为 INT
-- 原因：assigned 语义从布尔值改为可消耗的指派次数
-- ============================================================
ALTER TABLE exam_record
    MODIFY COLUMN assigned INT NOT NULL DEFAULT 0 COMMENT '剩余指派次数：教师指派+1，学生重做-1';
