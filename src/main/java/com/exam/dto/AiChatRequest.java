package com.exam.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * AI 答疑请求 DTO
 */
@Data
public class AiChatRequest {

    /** 用户问题 */
    @NotBlank(message = "问题不能为空")
    private String question;

    /** 上下文信息（可选，如当前题目内容等） */
    private String context;
}
