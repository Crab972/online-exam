package com.exam.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 试卷创建请求 DTO
 */
@Data
public class PaperCreateRequest {

    /** 试卷标题 */
    @NotBlank(message = "试卷标题不能为空")
    private String title;

    /** 试卷描述 */
    private String description;

    /** 试卷总分 */
    @NotNull(message = "试卷总分不能为空")
    private Integer totalScore;

    /** 考试时长（分钟） */
    private Integer duration;

    /** 题目ID列表 */
    @NotEmpty(message = "题目列表不能为空")
    private List<Long> questionIds;

    /** 每题分值（与 questionIds 一一对应） */
    @NotEmpty(message = "分值列表不能为空")
    private List<Integer> scores;
}
