-- 创建 AI 学习建议缓存表
CREATE TABLE IF NOT EXISTS `exam_advice` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
    `record_id` bigint NOT NULL COMMENT '考试记录ID',
    `advice` text NOT NULL COMMENT 'AI 建议内容',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_record_id` (`record_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 学习建议缓存表';

-- 创建 AI 聊天历史表
CREATE TABLE IF NOT EXISTS `ai_chat_history` (
    `id` bigint NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id` bigint NOT NULL COMMENT '用户ID',
    `question` text NOT NULL COMMENT '用户提问',
    `answer` text COMMENT 'AI 回答',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_id` (`user_id`),
    KEY `idx_create_time` (`create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci COMMENT='AI 助手聊天历史';