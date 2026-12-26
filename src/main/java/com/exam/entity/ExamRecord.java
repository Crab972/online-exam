package com.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 考试记录实体类，对应 exam_record 表
 */
@Data
@TableName("exam_record")
public class ExamRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 考生ID */
    private Long userId;

    /** 试卷ID */
    private Long paperId;

    /** 开始答题时间 */
    private LocalDateTime startTime;

    /** 结束答题时间（截止时间） */
    private LocalDateTime endTime;

    /** 实际提交时间 */
    private LocalDateTime submitTime;

    /** 状态：in_progress=进行中, submitted=已提交 */
    private String status;

    /** 得分 */
    private Integer totalScore;

    /** 答对题数 */
    @TableField("correct_count")
    private Integer correctCount;

    /** 总题数 */
    @TableField("question_count")
    private Integer questionCount;

    /** 正确率(答对题数/总题数*100) */
    @TableField("correct_rate")
    private BigDecimal correctRate;

    /** 剩余指派次数：教师每指派一次+1，学生每重做一次-1，0表示无剩余指派 */
    private Integer assigned;

    /** 创建时间 */
    private LocalDateTime createTime;
}
