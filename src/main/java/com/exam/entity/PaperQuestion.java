package com.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/**
 * 试卷题目关联实体类，对应 exam_paper_question 表
 */
@Data
@TableName("exam_paper_question")
public class PaperQuestion {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 试卷ID */
    private Long paperId;

    /** 题目ID */
    private Long questionId;

    /** 该题分值 */
    private Integer score;

    /** 排序号（题目在试卷中的顺序） */
    private Integer sortOrder;

    /** 逻辑删除：0=未删除, 1=已删除 */
    @TableLogic
    private Integer deleted;
}
