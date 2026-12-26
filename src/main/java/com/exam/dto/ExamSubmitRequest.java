package com.exam.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

/**
 * 考试提交请求 DTO
 */
@Data
public class ExamSubmitRequest {

    /** 考试记录ID */
    @NotNull(message = "考试记录ID不能为空")
    private Long recordId;

    /** 答题列表 */
    @NotEmpty(message = "答题列表不能为空")
    private List<AnswerItem> answers;

    /**
     * 答题项内部类
     */
    @Data
    public static class AnswerItem {

        /** 题目ID */
        private Long questionId;

        /** 考生答案 */
        private String userAnswer;
    }
}
