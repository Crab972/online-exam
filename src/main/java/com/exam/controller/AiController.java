package com.exam.controller;

import com.exam.common.Result;
import com.exam.dto.AiChatRequest;
import com.exam.entity.AiChatHistory;
import com.exam.service.AiService;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;

/**
 * AI 控制器
 * 处理 AI 答疑、学习建议生成等请求
 */
@RestController
@RequestMapping("/api/ai")
public class AiController {

    private static final Logger log = LoggerFactory.getLogger(AiController.class);

    @Autowired
    private AiService aiService;

    /**
     * AI 答疑
     *
     * @param request AI 答疑请求
     * @return AI 回复内容
     */
    @PostMapping("/chat")
    public Result<String> chat(@Valid @RequestBody AiChatRequest request) {
        try {
            String reply = aiService.chat(request);
            return Result.success(reply);
        } catch (Exception e) {
            return Result.error("AI 答疑失败：" + e.getMessage());
        }
    }

    /**
     * AI 答疑（流式输出，SSE）
     */
    @PostMapping("/chat/stream")
    public SseEmitter chatStream(@Valid @RequestBody AiChatRequest request) {
        SseEmitter emitter = new SseEmitter(180000L);
        emitter.onCompletion(() -> log.info("SSE 流正常完成"));
        emitter.onTimeout(() -> log.warn("SSE 流超时"));
        emitter.onError(ex -> log.error("SSE 流异常", ex));
        aiService.chatStream(request, emitter);
        return emitter;
    }

    /**
     * 生成学习建议
     *
     * @param recordId 考试记录ID
     * @return 学习建议文本
     */
    @PostMapping("/study-advice/{recordId}")
    public Result<String> generateStudyAdvice(@PathVariable Long recordId) {
        try {
            String advice = aiService.generateStudyAdvice(recordId);
            return Result.success(advice);
        } catch (Exception e) {
            return Result.error("生成学习建议失败：" + e.getMessage());
        }
    }

    /**
     * 获取当前用户的聊天历史
     */
    @GetMapping("/chat-history")
    public Result<List<AiChatHistory>> getChatHistory() {
        try {
            List<AiChatHistory> history = aiService.getChatHistory();
            return Result.success(history);
        } catch (Exception e) {
            return Result.error("获取历史失败：" + e.getMessage());
        }
    }

    /**
     * 删除单条聊天历史
     */
    @DeleteMapping("/chat-history/{id}")
    public Result<String> deleteChatHistory(@PathVariable Long id) {
        try {
            aiService.deleteChatHistory(id);
            return Result.success("OK");
        } catch (Exception e) {
            return Result.error("删除失败：" + e.getMessage());
        }
    }

    /**
     * 清空当前用户所有聊天历史
     */
    @DeleteMapping("/chat-history")
    public Result<String> deleteAllChatHistory() {
        try {
            aiService.deleteAllChatHistory();
            return Result.success("OK");
        } catch (Exception e) {
            return Result.error("清空失败：" + e.getMessage());
        }
    }
}
