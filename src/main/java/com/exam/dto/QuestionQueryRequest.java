package com.exam.dto;

import lombok.Data;

/**
 * 题目查询请求 DTO
 */
@Data
public class QuestionQueryRequest {

    /** 题型：single=单选, multi=多选, judge=判断 */
    private String type;

    /** 难度：easy=简单, medium=中等, hard=困难 */
    private String difficulty;

    /** 知识点 */
    private String knowledgePoint;

    /** 关键词搜索（匹配题干内容） */
    private String keyword;

    /** 当前页码（从1开始） */
    private Integer page;

    /** 每页条数 */
    private Integer size;
}
