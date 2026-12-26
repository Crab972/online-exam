package com.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.exam.dto.AiChatRequest;
import com.exam.entity.*;
import com.exam.mapper.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import com.exam.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * AI 服务实现类 — OpenAI 兼容格式（硅基流动 / DeepSeek 等国内 API）
 */
@Service
public class AiServiceImpl implements AiService {

    private static final Logger log = LoggerFactory.getLogger(AiServiceImpl.class);

    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final ExamRecordMapper examRecordMapper;
    private final ExamAnswerMapper examAnswerMapper;
    private final QuestionMapper questionMapper;
    private final ExamAdviceMapper examAdviceMapper;
    private final AiChatHistoryMapper aiChatHistoryMapper;
    private final WebSearchService webSearchService;

    @Value("${ai.api-key}")
    private String apiKey;

    @Value("${ai.api-url}")
    private String apiUrl;

    @Value("${ai.model}")
    private String model;

    public AiServiceImpl(ExamRecordMapper examRecordMapper,
                         ExamAnswerMapper examAnswerMapper,
                         QuestionMapper questionMapper,
                         ExamAdviceMapper examAdviceMapper,
                         AiChatHistoryMapper aiChatHistoryMapper,
                         WebSearchService webSearchService) {
        this.examRecordMapper = examRecordMapper;
        this.examAnswerMapper = examAnswerMapper;
        this.questionMapper = questionMapper;
        this.examAdviceMapper = examAdviceMapper;
        this.aiChatHistoryMapper = aiChatHistoryMapper;
        this.webSearchService = webSearchService;
        this.objectMapper = new ObjectMapper();
        this.httpClient = new OkHttpClient.Builder()
                .connectTimeout(30, TimeUnit.SECONDS)
                .readTimeout(120, TimeUnit.SECONDS)
                .writeTimeout(30, TimeUnit.SECONDS)
                .build();
    }

    @Override
    public String chat(AiChatRequest request) {
        // 保存用户提问到数据库（未认证用户跳过持久化）
        Long userId = SecurityUtils.getCurrentUserId();
        AiChatHistory history = new AiChatHistory();
        history.setUserId(userId);
        history.setQuestion(request.getQuestion());
        history.setCreateTime(java.time.LocalDateTime.now());
        if (userId != null) {
            aiChatHistoryMapper.insert(history);
        }

        // AI助手页面：不限制身份，通用智能助手
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一个智能助手，请用标准 Markdown 格式简洁回答（# 后留空格、| 表格对齐、- 列表项后留空格、``` 代码块）。控制篇幅：\n\n");
        prompt.append("用户问题：").append(request.getQuestion()).append("\n");

        if (request.getContext() != null && !request.getContext().isEmpty()) {
            prompt.append("\n参考上下文：\n").append(request.getContext()).append("\n");
        }

        prompt.append("\n请给出专业、清晰、有帮助的解答。");

        // 检查是否需要联网搜索
        String answer;
        if (webSearchService.needWebSearch(request.getQuestion())) {
            // 获取搜索信息
            String searchResult = webSearchService.smartAnswer(request.getQuestion());
            prompt.append("\n\n联网搜索信息：\n").append(searchResult);
            prompt.append("\n请结合以上搜索信息，给出准确、实时的回答。");
        }

        answer = callAiApi(prompt.toString());

        // 更新 AI 回答到数据库（仅已认证用户）
        if (userId != null) {
            history.setAnswer(answer);
            aiChatHistoryMapper.updateById(history);
        }

        return answer;
    }

    @Override
    public void chatStream(AiChatRequest request, SseEmitter emitter) {
        // 保存用户提问到数据库（未认证用户跳过持久化）
        Long userId = SecurityUtils.getCurrentUserId();
        AiChatHistory history = new AiChatHistory();
        history.setUserId(userId);
        history.setQuestion(request.getQuestion());
        history.setCreateTime(java.time.LocalDateTime.now());
        if (userId != null) {
            aiChatHistoryMapper.insert(history);
        }

        // AI助手页面：不限制身份，通用智能助手
        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一个智能助手，请用标准 Markdown 格式简洁回答（# 后留空格、| 表格对齐、- 列表项后留空格、``` 代码块）。控制篇幅：\n\n");
        prompt.append("用户问题：").append(request.getQuestion()).append("\n");

        if (request.getContext() != null && !request.getContext().isEmpty()) {
            prompt.append("\n参考上下文：\n").append(request.getContext()).append("\n");
        }

        prompt.append("\n请给出专业、清晰、有帮助的解答。");

        // 检查是否需要联网搜索
        if (webSearchService.needWebSearch(request.getQuestion())) {
            // 获取搜索信息
            String searchResult = webSearchService.smartAnswer(request.getQuestion());
            prompt.append("\n\n联网搜索信息：\n").append(searchResult);
            prompt.append("\n请结合以上搜索信息，给出准确、实时的回答。");
        }

        try {
            String requestBody = objectMapper.writeValueAsString(
                    Map.of(
                            "model", model,
                            "messages", List.of(
                                    Map.of("role", "user", "content", prompt.toString())
                            ),
                            "temperature", 0.7,
                            "max_tokens", 1024,
                            "stream", true
                    ));

            Request httpRequest = new Request.Builder()
                    .url(apiUrl)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .post(RequestBody.create(
                            requestBody,
                            MediaType.parse("application/json")))
                    .build();

            try (Response response = httpClient.newCall(httpRequest).execute()) {
                int code = response.code();
                if (!response.isSuccessful()) {
                    String errorBody = response.body() != null ? response.body().string() : "";
                    log.error("AI 流式 API 返回错误 {}, 响应体: {}", code, errorBody);
                    emitter.send(SseEmitter.event().data("AI API 返回 HTTP " + code));
                    emitter.complete();
                    return;
                }

                ResponseBody responseBody = response.body();
                if (responseBody == null) {
                    emitter.send(SseEmitter.event().data("AI API 未返回数据"));
                    emitter.complete();
                    return;
                }

                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(responseBody.byteStream()));
                String line;
                StringBuilder fullContent = new StringBuilder();

                while ((line = reader.readLine()) != null) {
                    if (line.isEmpty()) continue;
                    if (line.startsWith("data:")) {
                        String data = line.substring(5).trim();
                        if ("[DONE]".equals(data)) continue;

                        try {
                            JsonNode root = objectMapper.readTree(data);
                            JsonNode delta = root.at("/choices/0/delta/content");
                            if (!delta.isMissingNode()) {
                                String chunk = delta.asText();
                                fullContent.append(chunk);
                                emitter.send(SseEmitter.event().data(chunk));
                            }
                        } catch (Exception e) {
                            log.debug("解析 SSE 行失败: {}", line, e);
                        }
                    }
                }

                log.info("AI 流式调用完成, 总长度: {}", fullContent.length());
                // 更新 AI 回答到数据库（仅已认证用户）
                if (userId != null) {
                    history.setAnswer(fullContent.toString());
                    aiChatHistoryMapper.updateById(history);
                }
                emitter.complete();
            }
        } catch (Exception e) {
            log.error("AI 流式调用异常", e);
            try {
                emitter.send(SseEmitter.event().data("服务异常: " + e.getMessage()));
            } catch (Exception ignored) {}
            try {
                emitter.complete();
            } catch (Exception ignored) {}
        }
    }

    @Override
    public String streamPrompt(SseEmitter emitter, String prompt) {
        StringBuilder fullContent = new StringBuilder();
        try {
            String requestBody = objectMapper.writeValueAsString(
                    Map.of(
                            "model", model,
                            "messages", List.of(
                                    Map.of("role", "user", "content", prompt)
                            ),
                            "temperature", 0.7,
                            "max_tokens", 1024,
                            "stream", true
                    ));

            Request httpRequest = new Request.Builder()
                    .url(apiUrl)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .post(RequestBody.create(
                            requestBody,
                            MediaType.parse("application/json")))
                    .build();

            try (Response response = httpClient.newCall(httpRequest).execute()) {
                int code = response.code();
                if (!response.isSuccessful()) {
                    String errorBody = response.body() != null ? response.body().string() : "";
                    log.error("AI 流式 API 返回错误 {}, 响应体: {}", code, errorBody);
                    emitter.send(SseEmitter.event().data("AI API 返回 HTTP " + code));
                    emitter.complete();
                    return "";
                }

                ResponseBody responseBody = response.body();
                if (responseBody == null) {
                    emitter.send(SseEmitter.event().data("AI API 未返回数据"));
                    emitter.complete();
                    return "";
                }

                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(responseBody.byteStream()));
                String line;

                while ((line = reader.readLine()) != null) {
                    if (line.isEmpty()) continue;
                    if (line.startsWith("data:")) {
                        String data = line.substring(5).trim();
                        if ("[DONE]".equals(data)) continue;

                        try {
                            JsonNode root = objectMapper.readTree(data);
                            JsonNode delta = root.at("/choices/0/delta/content");
                            if (!delta.isMissingNode()) {
                                String chunk = delta.asText();
                                fullContent.append(chunk);
                                emitter.send(SseEmitter.event().data(chunk));
                            }
                        } catch (Exception e) {
                            log.debug("解析 SSE 行失败: {}", line, e);
                        }
                    }
                }
                emitter.complete();
            }
        } catch (Exception e) {
            log.error("AI 流式调用异常", e);
            try {
                emitter.send(SseEmitter.event().data("\n\n[AI 服务异常: " + e.getMessage() + "]"));
            } catch (Exception ignored) {}
            try {
                emitter.complete();
            } catch (Exception ignored) {}
            return fullContent.toString();
        }

        log.info("AI 流式调用完成, 总长度: {}", fullContent.length());
        return fullContent.toString();
    }

    @Override
    public String generateStudyAdvice(Long recordId) {
        ExamRecord record = examRecordMapper.selectById(recordId);
        if (record == null) {
            throw new RuntimeException("考试记录不存在");
        }

        // 权限校验：学生只能看自己的记录，教师可查看所有
        String role = SecurityUtils.getCurrentUserRole();
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (!"TEACHER".equalsIgnoreCase(role) && !record.getUserId().equals(currentUserId)) {
            throw new RuntimeException("无权查看该考试记录");
        }

        // 先查当前记录的缓存
        ExamAdvice cached = examAdviceMapper.selectOne(
                new LambdaQueryWrapper<ExamAdvice>()
                        .eq(ExamAdvice::getRecordId, recordId));
        if (cached != null) {
            return cached.getAdvice();
        }

        // 去重：同一学生+同一试卷只保留最新一条建议，删除旧记录的建议
        List<ExamRecord> sameUserPaperRecords = examRecordMapper.selectList(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getUserId, record.getUserId())
                        .eq(ExamRecord::getPaperId, record.getPaperId())
                        .ne(ExamRecord::getId, recordId));
        if (!sameUserPaperRecords.isEmpty()) {
            List<Long> oldRecordIds = sameUserPaperRecords.stream()
                    .map(ExamRecord::getId).toList();
            examAdviceMapper.delete(
                    new LambdaQueryWrapper<ExamAdvice>()
                            .in(ExamAdvice::getRecordId, oldRecordIds));
        }

        List<ExamAnswer> answers = examAnswerMapper.selectList(
                new LambdaQueryWrapper<ExamAnswer>()
                        .eq(ExamAnswer::getRecordId, recordId));

        List<ExamAnswer> wrongAnswers = answers.stream()
                .filter(a -> a.getIsCorrect() == 0)
                .toList();

        StringBuilder prompt = new StringBuilder();
        prompt.append("你是一位专业的在线教育辅导老师。请基于以下考试情况，为学生生成个性化的学习建议。\n\n");
        prompt.append("考试总分：").append(record.getTotalScore()).append("分\n");
        prompt.append("错题数量：").append(wrongAnswers.size()).append("题\n\n");

        if (!wrongAnswers.isEmpty()) {
            prompt.append("错题详情：\n");
            for (int i = 0; i < wrongAnswers.size(); i++) {
                ExamAnswer answer = wrongAnswers.get(i);
                Question question = questionMapper.selectById(answer.getQuestionId());
                if (question != null) {
                    prompt.append((i + 1)).append(". 【")
                            .append(question.getType()).append("】")
                            .append(question.getContent()).append("\n");
                    prompt.append("   正确答案：").append(question.getAnswer()).append("\n");
                    prompt.append("   考生答案：").append(answer.getUserAnswer()).append("\n");
                    if (question.getKnowledgePoint() != null) {
                        prompt.append("   知识点：").append(question.getKnowledgePoint()).append("\n");
                    }
                    prompt.append("\n");
                }
            }
        }

        prompt.append("\n请从以下几个方面给出建议：\n");
        prompt.append("1. 薄弱知识点分析\n");
        prompt.append("2. 针对性学习建议\n");
        prompt.append("3. 练习方向推荐\n");
        prompt.append("4. 鼓励与总结\n");
        prompt.append("\n请用标准 Markdown 格式输出，不要使用任何特殊符号或表情。");

        String advice = callAiApi(prompt.toString());

        // 保存到数据库
        ExamAdvice examAdvice = new ExamAdvice();
        examAdvice.setRecordId(recordId);
        examAdvice.setAdvice(advice);
        examAdvice.setCreateTime(java.time.LocalDateTime.now());
        examAdviceMapper.insert(examAdvice);

        return advice;
    }

    @Override
    public List<AiChatHistory> getChatHistory() {
        Long userId = SecurityUtils.getCurrentUserId();
        return aiChatHistoryMapper.selectList(
                new LambdaQueryWrapper<AiChatHistory>()
                        .eq(AiChatHistory::getUserId, userId)
                        .orderByDesc(AiChatHistory::getCreateTime)
                        .last("LIMIT 50"));
    }

    @Override
    public void deleteChatHistory(Long id) {
        AiChatHistory record = aiChatHistoryMapper.selectById(id);
        if (record == null) {
            throw new RuntimeException("记录不存在");
        }
        // 只能删除自己的记录
        if (!record.getUserId().equals(SecurityUtils.getCurrentUserId())) {
            throw new RuntimeException("无权限删除他人记录");
        }
        aiChatHistoryMapper.deleteById(id);
    }

    @Override
    public void deleteAllChatHistory() {
        Long userId = SecurityUtils.getCurrentUserId();
        aiChatHistoryMapper.delete(
                new LambdaQueryWrapper<AiChatHistory>()
                        .eq(AiChatHistory::getUserId, userId));
    }

    /**
     * 调用 OpenAI 兼容 API（硅基流动/DeepSeek 等）
     */
    private String callAiApi(String prompt) {
        log.info("调用 AI API, model={}, url={}", model, apiUrl);

        try {
            String requestBody = objectMapper.writeValueAsString(
                    Map.of(
                            "model", model,
                            "messages", List.of(
                                    Map.of("role", "user", "content", prompt)
                            ),
                            "temperature", 0.7,
                            "max_tokens", 1024
                    ));

            log.debug("请求体: {}", requestBody);

            Request request = new Request.Builder()
                    .url(apiUrl)
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .post(RequestBody.create(
                            requestBody,
                            MediaType.parse("application/json")))
                    .build();

            try (Response response = httpClient.newCall(request).execute()) {
                int code = response.code();
                String responseBody = response.body() != null
                        ? response.body().string() : "";

                log.info("AI API 响应状态: {}", code);

                if (!response.isSuccessful()) {
                    log.error("AI API 返回错误 {}, 响应体: {}", code, responseBody);
                    throw new RuntimeException(
                            "AI API 返回 HTTP " + code + ": " + responseBody);
                }

                JsonNode root = objectMapper.readTree(responseBody);
                String content = root.at("/choices/0/message/content").asText();

                if (content == null || content.isEmpty()) {
                    log.error("AI API 返回空内容, 完整响应: {}", responseBody);
                    throw new RuntimeException("AI API 未返回有效内容");
                }

                log.info("AI API 调用成功, 返回长度: {}", content.length());
                return content;
            }
        } catch (IOException e) {
            log.error("AI API 网络异常", e);
            throw new RuntimeException("AI API 网络异常: " + e.getMessage(), e);
        }
    }
}
