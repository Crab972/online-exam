package com.exam.dto;

import lombok.Data;

/**
 * 随机试卷生成请求
 */
@Data
public class RandomPaperRequest {

    /** 试卷标题 */
    private String title;

    /** 试卷描述 */
    private String description;

    /** 总分 */
    private Integer totalScore = 100;

    /** 考试时长（分钟） */
    private Integer duration = 60;

    /** 题目总数 */
    private Integer questionCount;

    /** 单选题数量 */
    private Integer singleCount;

    /** 多选题数量 */
    private Integer multiCount;

    /** 判断题数量 */
    private Integer judgeCount;

    /** 难度：easy / medium / hard，不传则不限 */
    private String difficulty;
}
