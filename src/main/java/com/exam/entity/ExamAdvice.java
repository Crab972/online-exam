package com.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 学习建议缓存表
 */
@Data
@TableName("exam_advice")
public class ExamAdvice {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 考试记录ID */
    private Long recordId;

    /** AI 建议内容 */
    private String advice;

    /** 创建时间 */
    private LocalDateTime createTime;
}