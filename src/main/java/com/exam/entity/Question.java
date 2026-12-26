package com.exam.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 题目实体类，对应 exam_question 表
 */
@Data
@TableName("exam_question")
public class Question {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 题干内容 */
    private String content;

    /** 题型：single=单选, multi=多选, judge=判断 */
    private String type;

    /** 选项（JSON格式，如 ["A.选项一","B.选项二"]） */
    private String options;

    /** 正确答案 */
    private String answer;

    /** 题目解析 */
    private String analysis;

    /** 难度：easy=简单, medium=中等, hard=困难 */
    private String difficulty;

    /** 知识点 */
    private String knowledgePoint;

    /** 创建者ID（教师） */
    private Long createUserId;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    /** 逻辑删除：0=未删除, 1=已删除 */
    @TableLogic
    private Integer deleted;

    /** 本题在试卷中的分值（非数据库字段，考试时动态注入） */
    @TableField(exist = false)
    private Integer score;
}
