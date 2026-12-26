package com.exam.service;

import com.exam.dto.AiChatRequest;
import com.exam.entity.AiChatHistory;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * AI 服务接口
 */
public interface AiService {

    /**
     * AI 答疑
     *
     * @param request AI 答疑请求
     * @return AI 回复内容
     */
    String chat(AiChatRequest request);

    /**
     * AI 答疑（流式输出，SSE）
     *
     * @param request AI 答疑请求
     * @param emitter SSE 发射器
     */
    void chatStream(AiChatRequest request, SseEmitter emitter);

    /**
     * 流式推送 AI 回答（接收已构建好的 prompt，逐字推送，返回完整文本用于持久化）
     */
    String streamPrompt(SseEmitter emitter, String prompt);

    /**
     * 根据考试记录生成学习建议
     *
     * @param recordId 考试记录ID
     * @return 学习建议文本
     */
    String generateStudyAdvice(Long recordId);

    /**
     * 获取当前用户的聊天历史
     */
    List<AiChatHistory> getChatHistory();

    /**
     * 删除单条聊天历史
     */
    void deleteChatHistory(Long id);

    /**
     * 清空当前用户所有聊天历史
     */
    void deleteAllChatHistory();
}
