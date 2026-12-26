package com.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 试卷实体类，对应 exam_paper 表
 */
@Data
@TableName("exam_paper")
public class Paper {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 试卷标题 */
    private String title;

    /** 试卷描述 */
    private String description;

    /** 试卷总分 */
    private Integer totalScore;

    /** 考试时长（分钟，NULL表示不限时） */
    private Integer duration;

    /** 创建者ID（教师） */
    private Long createUserId;

    /** 状态：draft=草稿, published=已发布 */
    private String status;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    /** 逻辑删除：0=未删除, 1=已删除 */
    @TableLogic
    private Integer deleted;

    @TableField(exist = false)
    private List<Question> questions;

    @TableField(exist = false)
    private List<Integer> questionScores;

    @TableField(exist = false)
    private Integer questionCount;

    @TableField(exist = false)
    private Boolean hasTaken;

    @TableField(exist = false)
    private Integer examScore;

    @TableField(exist = false)
    private Long examRecordId;

    @TableField(exist = false)
    private Boolean canRetake;
}
