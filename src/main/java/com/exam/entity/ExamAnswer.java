package com.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 答题明细实体类，对应 exam_answer 表
 */
@Data
@TableName("exam_answer")
public class ExamAnswer {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 考试记录ID */
    private Long recordId;

    /** 题目ID */
    private Long questionId;

    /** 考生答案 */
    private String userAnswer;

    /** 是否答对：0=错误, 1=正确 */
    private Integer isCorrect;

    /** 该题得分 */
    private Integer score;
}
