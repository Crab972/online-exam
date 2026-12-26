package com.exam.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.exam.dto.AiChatRequest;
import com.exam.entity.*;
import com.exam.mapper.*;
import com.exam.security.SecurityUtils;
import com.exam.service.AiService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AI 数据库查询控制器
 * 接收自然语言问题，查询考试系统各表数据，将数据作为上下文注入 AI 对话，返回 AI 自然语言回答
 */
@RestController
@RequestMapping("/api/ai")
public class AiDbController {

    private static final Logger log = LoggerFactory.getLogger(AiDbController.class);

    @Autowired
    private PaperMapper paperMapper;

    @Autowired
    private ExamRecordMapper examRecordMapper;

    @Autowired
    private QuestionMapper questionMapper;

    @Autowired
    private PaperQuestionMapper paperQuestionMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private AiService aiService;

    @Autowired
    private AiChatHistoryMapper aiChatHistoryMapper;

    @Autowired
    private com.exam.service.WebSearchService webSearchService;

    private static final DateTimeFormatter DT_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @PostMapping("/query")
    public SseEmitter query(@RequestBody Map<String, String> body) {
        String question = body.getOrDefault("question", "").trim();
        SseEmitter emitter = new SseEmitter(180000L);
        emitter.onCompletion(() -> log.debug("AiDb SSE 流正常完成"));
        emitter.onTimeout(() -> log.warn("AiDb SSE 流超时"));
        emitter.onError(ex -> log.error("AiDb SSE 流异常", ex));

        if (question.isEmpty()) {
            safeSendAndComplete(emitter, "问题不能为空");
            return emitter;
        }

        // 校验 SecurityContext：未认证用户无法使用 AI 助手
        if (SecurityUtils.getCurrentUserId() == null) {
            safeSendAndComplete(emitter, "请先登录后再使用 AI 助手");
            return emitter;
        }

        String dbContext = null;
        try {
            // ========== 智能路由：判断是否为考试系统相关问题 ==========
            if (isExamRelatedQuestion(question)) {
                Map<String, Object> data = queryDatabaseByRoute(question);
                dbContext = buildDataContext(data);
            }

            // ========== 构建 prompt ==========
            StringBuilder promptBuilder = new StringBuilder();
            promptBuilder.append("你是一个智能助手，请用标准 Markdown 格式简洁回答（# 后留空格、| 表格对齐、- 列表项后留空格、``` 代码块）。控制篇幅：\n\n");
            promptBuilder.append("用户问题：").append(question).append("\n");

            if (dbContext != null && !dbContext.isEmpty()) {
                promptBuilder.append("\n参考上下文：\n").append(dbContext).append("\n");
            }
            promptBuilder.append("\n请给出专业、清晰、有帮助的解答。");

            // 检查是否需要联网搜索
            if (webSearchService.needWebSearch(question)) {
                String searchResult = webSearchService.smartAnswer(question);
                promptBuilder.append("\n\n联网搜索信息：\n").append(searchResult);
                promptBuilder.append("\n请结合以上搜索信息，给出准确、实时的回答。");
            }

            String prompt = promptBuilder.toString();

            // ========== 持久化用户提问 ==========
            Long userId = SecurityUtils.getCurrentUserId();
            AiChatHistory history = new AiChatHistory();
            history.setUserId(userId);
            history.setQuestion(question);
            history.setCreateTime(java.time.LocalDateTime.now());
            if (userId != null) {
                aiChatHistoryMapper.insert(history);
            }

            // ========== 真·流式调用 AI（逐字推送至前端） ==========
            String fullAnswer;
            try {
                fullAnswer = aiService.streamPrompt(emitter, prompt);
            } catch (Exception aiEx) {
                log.warn("AI 流式调用失败，降级输出: {}", aiEx.getMessage());
                if (dbContext != null && !dbContext.isEmpty()) {
                    sendFallbackResponse(emitter, dbContext);
                } else {
                    safeSendAndComplete(emitter, "AI 服务暂时不可用，请稍后重试。");
                }
                return emitter;
            }

            if (fullAnswer == null || fullAnswer.isBlank()) {
                if (dbContext != null && !dbContext.isEmpty()) {
                    sendFallbackResponse(emitter, dbContext);
                } else {
                    safeSendAndComplete(emitter, "AI 未返回有效回答");
                }
                return emitter;
            }

            // ========== 持久化 AI 回答（隔离异常，不影响 SSE 流） ==========
            if (userId != null && fullAnswer != null && !fullAnswer.isBlank()) {
                try {
                    history.setAnswer(fullAnswer);
                    aiChatHistoryMapper.updateById(history);
                } catch (Exception dbEx) {
                    log.error("持久化 AI 回答失败（不影响主流程）", dbEx);
                }
            }

        } catch (Exception e) {
            log.error("AiDb 查询失败", e);
            safeSendAndComplete(emitter, "查询失败：" + e.getMessage());
        }

        return emitter;
    }

    private void safeSendAndComplete(SseEmitter emitter, String data) {
        try {
            emitter.send(SseEmitter.event().data(data));
        } catch (Exception ignored) {}
        try {
            emitter.complete();
        } catch (Exception ignored) {}
    }

    /**
     * 判断问题是否涉及考试系统数据（只有这类问题才需要查数据库）
     */
    private boolean isExamRelatedQuestion(String question) {
        String q = question.toLowerCase();
        return containsAny(q,
            "试卷", "卷子", "考题", "题目", "试题", "考试", "成绩", "分数", "得分",
            "及格", "平均分", "多少题", "题目数", "学生", "老师", "教师",
            "考试时间", "时长", "考试记录", "错题", "正确率", "排名", "名次",
            "考得", "考了多少", "怎么样", "测试"
        );
    }

    /**
     * 根据问题类型路由到对应的数据库查询
     */
    private Map<String, Object> queryDatabaseByRoute(String question) {
        Map<String, Object> data = new LinkedHashMap<>();
        if (containsAny(question, "考试时间", "时长", "考试时长", "多长时间", "多久")) {
            data.putAll(queryPaperInfo(question));
        } else if (containsAny(question, "成绩", "得分", "分数", "考了多少", "考的怎么样", "考得怎么样",
                "考得如何", "考试结果", "考试成绩", "得了多少", "多少分", "及格", "平均分", "排名", "名次",
                "怎么样", "考了多少分")) {
            data.putAll(queryStudentScores(question));
        } else if (containsAny(question, "题目", "试题", "多少题", "题目数", "有哪些题", "题目内容") &&
                   containsAny(question, "试卷", "卷子")) {
            data.putAll(queryPaperQuestions(question));
        } else if (containsAny(question, "试卷列表", "所有试卷", "有哪些试卷", "试卷清单")) {
            data.putAll(queryAllPapers());
        } else if (containsAny(question, "学生列表", "所有学生", "有哪些学生", "学生清单")) {
            data.putAll(queryAllStudents());
        } else if (containsAny(question, "考试记录", "考试情况", "最近考试")) {
            data.putAll(queryRecentRecords(question));
        } else if (containsAny(question, "试卷", "卷子", "考试")) {
            data.putAll(queryPaperAndRecords(question));
        } else if (containsAny(question, "学生", "用户", "教师", "老师")) {
            data.putAll(queryUsers(question));
        } else {
            data.putAll(queryGeneral(question));
        }
        return data;
    }

    // ==================== 查询方法 ====================

    /**
     * 查询试卷信息（考试时间、时长等）
     */
    private Map<String, Object> queryPaperInfo(String question) {
        Map<String, Object> data = new LinkedHashMap<>();
        List<Paper> papers = paperMapper.selectList(
                new LambdaQueryWrapper<Paper>().orderByDesc(Paper::getCreateTime));

        // 尝试从问题中匹配试卷名
        Paper matched = null;
        String qLower = question.toLowerCase();
        for (Paper p : papers) {
            if (p.getTitle() != null && qLower.contains(p.getTitle().toLowerCase())) {
                matched = p;
                break;
            }
        }

        if (matched != null) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("id", matched.getId());
            info.put("title", matched.getTitle());
            info.put("description", matched.getDescription());
            info.put("totalScore", matched.getTotalScore());
            info.put("duration", matched.getDuration());
            info.put("status", matched.getStatus());
            info.put("createTime", matched.getCreateTime() != null ? matched.getCreateTime().format(DT_FMT) : null);

            // 题目数量
            Long questionCount = paperQuestionMapper.selectCount(
                    new LambdaQueryWrapper<PaperQuestion>()
                            .eq(PaperQuestion::getPaperId, matched.getId()));
            info.put("questionCount", questionCount);

            // 考试人次
            Long recordCount = examRecordMapper.selectCount(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getPaperId, matched.getId()));
            info.put("examCount", recordCount);

            data.put("paper", info);
            data.put("type", "paper_info");
        } else {
            // 返回所有试卷的简要列表
            List<Map<String, Object>> list = new ArrayList<>();
            for (Paper p : papers) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", p.getId());
                item.put("title", p.getTitle());
                item.put("duration", p.getDuration());
                item.put("totalScore", p.getTotalScore());
                item.put("status", p.getStatus());
                item.put("createTime", p.getCreateTime() != null ? p.getCreateTime().format(DT_FMT) : null);
                list.add(item);
            }
            data.put("papers", list);
            data.put("type", "paper_list");
        }
        return data;
    }

    /**
     * 查询学生/用户的考试成绩
     */
    private Map<String, Object> queryStudentScores(String question) {
        Map<String, Object> data = new LinkedHashMap<>();

        // 尝试从问题中识别学生姓名或用户名
        List<User> students = userMapper.selectList(
                new LambdaQueryWrapper<User>().eq(User::getRole, "student"));
        User matchedStudent = null;
        String qLower = question.toLowerCase();
        for (User u : students) {
            if ((u.getRealName() != null && qLower.contains(u.getRealName().toLowerCase())) ||
                (u.getUsername() != null && qLower.contains(u.getUsername().toLowerCase()))) {
                matchedStudent = u;
                break;
            }
        }

        // 未匹配到具体姓名但包含自指代词 → 使用当前登录用户
        if (matchedStudent == null && containsAny(question, "我的", "我", "自己", "本人")) {
            Long currentUserId = SecurityUtils.getCurrentUserId();
            if (currentUserId != null) {
                User currentUser = userMapper.selectById(currentUserId);
                if (currentUser != null) {
                    matchedStudent = currentUser;
                }
            }
        }

        // 仍未匹配到学生且当前用户是学生 → 默认查自己的成绩
        if (matchedStudent == null) {
            String role = SecurityUtils.getCurrentUserRole();
            Long currentUserId = SecurityUtils.getCurrentUserId();
            if (!"TEACHER".equalsIgnoreCase(role) && currentUserId != null) {
                User currentUser = userMapper.selectById(currentUserId);
                if (currentUser != null) {
                    matchedStudent = currentUser;
                }
            }
        }

        // 尝试从问题中识别试卷
        Paper matchedPaper = null;
        List<Paper> papers = paperMapper.selectList(new LambdaQueryWrapper<Paper>());
        for (Paper p : papers) {
            if (p.getTitle() != null && qLower.contains(p.getTitle().toLowerCase())) {
                matchedPaper = p;
                break;
            }
        }

        LambdaQueryWrapper<ExamRecord> wrapper = new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getStatus, "submitted")
                .orderByDesc(ExamRecord::getSubmitTime)
                .last("LIMIT 100");

        if (matchedStudent != null) {
            wrapper.eq(ExamRecord::getUserId, matchedStudent.getId());
        }
        if (matchedPaper != null) {
            wrapper.eq(ExamRecord::getPaperId, matchedPaper.getId());
        }

        List<ExamRecord> records = examRecordMapper.selectList(wrapper);
        data.put("type", "exam_records");
        data.put("totalRecords", records.size());

        // 批量获取试卷信息
        Map<Long, Paper> paperMap;
        if (records.isEmpty()) {
            paperMap = Collections.emptyMap();
        } else {
            Set<Long> paperIds = records.stream().map(ExamRecord::getPaperId).collect(Collectors.toSet());
            paperMap = paperMapper.selectBatchIds(paperIds).stream()
                    .collect(Collectors.toMap(Paper::getId, p -> p));
        }
        // 批量获取用户信息
        Map<Long, User> userMap;
        if (records.isEmpty()) {
            userMap = Collections.emptyMap();
        } else {
            Set<Long> userIds = records.stream().map(ExamRecord::getUserId).collect(Collectors.toSet());
            userMap = userMapper.selectBatchIds(userIds).stream()
                    .collect(Collectors.toMap(User::getId, u -> u));
        }

        if (matchedStudent != null) {
            data.put("studentName", matchedStudent.getRealName());
            data.put("studentUsername", matchedStudent.getUsername());
        }
        if (matchedPaper != null) {
            data.put("paperTitle", matchedPaper.getTitle());
        }

        List<Map<String, Object>> recordList = new ArrayList<>();
        int totalScoreSum = 0;
        for (ExamRecord r : records) {
            Paper paper = paperMap.get(r.getPaperId());
            User user = userMap.get(r.getUserId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("recordId", r.getId());
            item.put("studentName", user != null ? user.getRealName() : "未知");
            item.put("paperTitle", paper != null ? paper.getTitle() : "未知试卷");
            item.put("paperTotalScore", paper != null ? paper.getTotalScore() : 100);
            item.put("score", r.getTotalScore());
            item.put("submitTime", r.getSubmitTime() != null ? r.getSubmitTime().format(DT_FMT) : null);
            // 使用 exam_record 表持久化的真实正确率数据
            item.put("correctCount", r.getCorrectCount());
            item.put("questionCount", r.getQuestionCount());
            item.put("correctRate", r.getCorrectRate() != null ? r.getCorrectRate() : BigDecimal.ZERO);
            recordList.add(item);
            totalScoreSum += r.getTotalScore() != null ? r.getTotalScore() : 0;
        }
        data.put("records", recordList);

        if (!records.isEmpty()) {
            data.put("averageScore", Math.round(totalScoreSum * 100.0 / records.size()) / 100.0);
            // 最高分、最低分
            int maxScore = records.stream().mapToInt(r -> r.getTotalScore() != null ? r.getTotalScore() : 0).max().orElse(0);
            int minScore = records.stream().mapToInt(r -> r.getTotalScore() != null ? r.getTotalScore() : 0).min().orElse(0);
            data.put("maxScore", maxScore);
            data.put("minScore", minScore);
            data.put("examineeCount", records.size());
        }

        return data;
    }

    /**
     * 查询试卷的题目信息
     */
    private Map<String, Object> queryPaperQuestions(String question) {
        Map<String, Object> data = new LinkedHashMap<>();

        List<Paper> papers = paperMapper.selectList(new LambdaQueryWrapper<Paper>());
        Paper matched = null;
        String qLower = question.toLowerCase();
        for (Paper p : papers) {
            if (p.getTitle() != null && qLower.contains(p.getTitle().toLowerCase())) {
                matched = p;
                break;
            }
        }

        if (matched == null) {
            data.put("type", "paper_list_hint");
            data.put("message", "请指定试卷名称，当前系统共有 " + papers.size() + " 份试卷");
            List<Map<String, Object>> list = new ArrayList<>();
            for (Paper p : papers) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", p.getId());
                item.put("title", p.getTitle());
                list.add(item);
            }
            data.put("papers", list);
            return data;
        }

        data.put("type", "paper_questions");
        data.put("paperTitle", matched.getTitle());
        data.put("paperId", matched.getId());

        List<PaperQuestion> pqs = paperQuestionMapper.selectList(
                new LambdaQueryWrapper<PaperQuestion>()
                        .eq(PaperQuestion::getPaperId, matched.getId())
                        .orderByAsc(PaperQuestion::getSortOrder));
        data.put("questionCount", pqs.size());

        if (!pqs.isEmpty()) {
            List<Long> qids = pqs.stream().map(PaperQuestion::getQuestionId).toList();
            Map<Long, Question> qMap = questionMapper.selectBatchIds(qids).stream()
                    .collect(Collectors.toMap(Question::getId, q -> q));
            Map<Long, Integer> scoreMap = pqs.stream()
                    .collect(Collectors.toMap(PaperQuestion::getQuestionId, PaperQuestion::getScore));

            List<Map<String, Object>> questionList = new ArrayList<>();
            for (PaperQuestion pq : pqs) {
                Question q = qMap.get(pq.getQuestionId());
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("questionId", pq.getQuestionId());
                item.put("type", q != null ? q.getType() : "");
                item.put("content", q != null ? q.getContent() : "");
                item.put("score", pq.getScore());
                item.put("difficulty", q != null ? q.getDifficulty() : "");
                item.put("knowledgePoint", q != null ? q.getKnowledgePoint() : "");
                questionList.add(item);
            }
            data.put("questions", questionList);
        }

        return data;
    }

    /**
     * 查询所有试卷列表
     */
    private Map<String, Object> queryAllPapers() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "paper_list");

        List<Paper> papers = paperMapper.selectList(
                new LambdaQueryWrapper<Paper>().orderByDesc(Paper::getCreateTime));
        data.put("totalCount", papers.size());

        List<Map<String, Object>> list = new ArrayList<>();
        for (Paper p : papers) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", p.getId());
            item.put("title", p.getTitle());
            item.put("description", p.getDescription());
            item.put("totalScore", p.getTotalScore());
            item.put("duration", p.getDuration());
            item.put("status", p.getStatus());
            item.put("createTime", p.getCreateTime() != null ? p.getCreateTime().format(DT_FMT) : null);
            Long qCount = paperQuestionMapper.selectCount(
                    new LambdaQueryWrapper<PaperQuestion>().eq(PaperQuestion::getPaperId, p.getId()));
            item.put("questionCount", qCount);
            list.add(item);
        }
        data.put("papers", list);
        return data;
    }

    /**
     * 查询所有学生列表（含考试次数 + 最近考试时间）
     */
    private Map<String, Object> queryAllStudents() {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "student_list");

        List<User> students = userMapper.selectList(
                new LambdaQueryWrapper<User>().eq(User::getRole, "student"));
        data.put("totalCount", students.size());

        List<Map<String, Object>> list = new ArrayList<>();
        // 批量查询：一次查出所有学生的考试记录，避免 N+1
        List<Long> studentIds = students.stream().map(User::getId).toList();
        Map<Long, Long> examCountMap = new java.util.HashMap<>();
        Map<Long, ExamRecord> latestExamMap = new java.util.HashMap<>();
        if (!studentIds.isEmpty()) {
            List<ExamRecord> allSubmitted = examRecordMapper.selectList(
                    new LambdaQueryWrapper<ExamRecord>()
                            .in(ExamRecord::getUserId, studentIds)
                            .eq(ExamRecord::getStatus, "submitted")
                            .orderByDesc(ExamRecord::getSubmitTime));
            for (ExamRecord er : allSubmitted) {
                Long uid = er.getUserId();
                examCountMap.merge(uid, 1L, Long::sum);
                if (!latestExamMap.containsKey(uid)) {
                    latestExamMap.put(uid, er);
                }
            }
        }
        for (User u : students) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("id", u.getId());
            item.put("username", u.getUsername());
            item.put("realName", u.getRealName());
            item.put("email", u.getEmail());
            item.put("phone", u.getPhone());
            item.put("examCount", examCountMap.getOrDefault(u.getId(), 0L));
            ExamRecord latest = latestExamMap.get(u.getId());
            item.put("lastExamTime", latest != null && latest.getSubmitTime() != null
                    ? latest.getSubmitTime().format(DT_FMT) : null);
            list.add(item);
        }
        data.put("students", list);
        return data;
    }

    /**
     * 查询最近考试记录
     */
    private Map<String, Object> queryRecentRecords(String question) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "recent_records");

        LambdaQueryWrapper<ExamRecord> wrapper = new LambdaQueryWrapper<ExamRecord>()
                .eq(ExamRecord::getStatus, "submitted")
                .orderByDesc(ExamRecord::getSubmitTime)
                .last("LIMIT 20");

        // 学生角色：只查自己的考试记录
        String role = SecurityUtils.getCurrentUserRole();
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (!"TEACHER".equalsIgnoreCase(role) && currentUserId != null) {
            wrapper.eq(ExamRecord::getUserId, currentUserId);
        }

        List<ExamRecord> records = examRecordMapper.selectList(wrapper);
        data.put("totalCount", records.size());

        Set<Long> paperIds = records.stream().map(ExamRecord::getPaperId).collect(Collectors.toSet());
        Map<Long, Paper> paperMap;
        if (paperIds.isEmpty()) {
            paperMap = Collections.emptyMap();
        } else {
            paperMap = paperMapper.selectBatchIds(paperIds).stream()
                    .collect(Collectors.toMap(Paper::getId, p -> p));
        }
        Set<Long> userIds = records.stream().map(ExamRecord::getUserId).collect(Collectors.toSet());
        Map<Long, User> userMap;
        if (userIds.isEmpty()) {
            userMap = Collections.emptyMap();
        } else {
            userMap = userMapper.selectBatchIds(userIds).stream()
                    .collect(Collectors.toMap(User::getId, u -> u));
        }

        List<Map<String, Object>> list = new ArrayList<>();
        for (ExamRecord r : records) {
            Paper p = paperMap.get(r.getPaperId());
            User u = userMap.get(r.getUserId());
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("recordId", r.getId());
            item.put("studentName", u != null ? u.getRealName() : "未知");
            item.put("paperTitle", p != null ? p.getTitle() : "未知试卷");
            item.put("score", r.getTotalScore());
            item.put("submitTime", r.getSubmitTime() != null ? r.getSubmitTime().format(DT_FMT) : null);
            list.add(item);
        }
        data.put("records", list);
        return data;
    }

    /**
     * 查询试卷及考试记录
     */
    private Map<String, Object> queryPaperAndRecords(String question) {
        Map<String, Object> data = new LinkedHashMap<>();

        List<Paper> papers = paperMapper.selectList(new LambdaQueryWrapper<Paper>());
        Paper matched = null;
        String qLower = question.toLowerCase();
        for (Paper p : papers) {
            if (p.getTitle() != null && qLower.contains(p.getTitle().toLowerCase())) {
                matched = p;
                break;
            }
        }

        if (matched != null) {
            data.putAll(queryPaperInfo(question));
            // 附上该试卷的考试统计（限制最多100条以防上下文溢出）
            List<ExamRecord> records = examRecordMapper.selectList(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getPaperId, matched.getId())
                            .eq(ExamRecord::getStatus, "submitted")
                            .orderByDesc(ExamRecord::getSubmitTime)
                            .last("LIMIT 100"));
            if (!records.isEmpty()) {
                int sum = records.stream().mapToInt(r -> r.getTotalScore() != null ? r.getTotalScore() : 0).sum();
                data.put("examRecordCount", records.size());
                data.put("examAverageScore", Math.round(sum * 100.0 / records.size()) / 100.0);
            }
            // 如果问题中提到了学生姓名，附加该学生的成绩
            appendStudentScoresIfNamed(data, question, matched.getId());
        } else {
            data.putAll(queryAllPapers());
        }
        return data;
    }

    /**
     * 如果问题中提到学生，附加该学生在指定试卷下的成绩
     */
    private void appendStudentScoresIfNamed(Map<String, Object> data, String question, Long paperId) {
        List<User> students = userMapper.selectList(
                new LambdaQueryWrapper<User>().eq(User::getRole, "student"));
        User matchedStudent = null;
        String qLower = question.toLowerCase();
        for (User u : students) {
            if ((u.getRealName() != null && qLower.contains(u.getRealName().toLowerCase())) ||
                (u.getUsername() != null && qLower.contains(u.getUsername().toLowerCase()))) {
                matchedStudent = u;
                break;
            }
        }
        if (matchedStudent == null) return;

        data.put("studentName", matchedStudent.getRealName());
        List<ExamRecord> studentRecords = examRecordMapper.selectList(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getUserId, matchedStudent.getId())
                        .eq(ExamRecord::getPaperId, paperId)
                        .eq(ExamRecord::getStatus, "submitted")
                        .orderByDesc(ExamRecord::getSubmitTime));
        if (!studentRecords.isEmpty()) {
            ExamRecord r = studentRecords.get(0);
            data.put("studentScore", r.getTotalScore());
            data.put("studentCorrectCount", r.getCorrectCount());
            data.put("studentQuestionCount", r.getQuestionCount());
            data.put("studentCorrectRate", r.getCorrectRate());
        }
    }

    /**
     * 查询用户信息
     */
    private Map<String, Object> queryUsers(String question) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "user_info");

        List<User> allUsers = userMapper.selectList(new LambdaQueryWrapper<User>());
        User matched = null;
        String qLower = question.toLowerCase();
        for (User u : allUsers) {
            if ((u.getRealName() != null && qLower.contains(u.getRealName().toLowerCase())) ||
                (u.getUsername() != null && qLower.contains(u.getUsername().toLowerCase()))) {
                matched = u;
                break;
            }
        }

        if (matched != null) {
            Map<String, Object> info = new LinkedHashMap<>();
            info.put("id", matched.getId());
            info.put("username", matched.getUsername());
            info.put("realName", matched.getRealName());
            info.put("role", matched.getRole());
            info.put("email", matched.getEmail());
            info.put("phone", matched.getPhone());
            info.put("createTime", matched.getCreateTime() != null ? matched.getCreateTime().format(DT_FMT) : null);
            Long examCount = examRecordMapper.selectCount(
                    new LambdaQueryWrapper<ExamRecord>().eq(ExamRecord::getUserId, matched.getId()));
            info.put("examCount", examCount);
            data.put("user", info);
        } else {
            // 返回角色统计
            long teacherCount = allUsers.stream().filter(u -> "teacher".equals(u.getRole())).count();
            long studentCount = allUsers.stream().filter(u -> "student".equals(u.getRole())).count();
            data.put("teacherCount", teacherCount);
            data.put("studentCount", studentCount);
            data.put("totalCount", allUsers.size());
        }
        return data;
    }

    /**
     * 通用查询：尝试从各表获取概要信息
     */
    private Map<String, Object> queryGeneral(String question) {
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("type", "general");

        long paperCount = paperMapper.selectCount(new LambdaQueryWrapper<Paper>());
        long questionCount = questionMapper.selectCount(new LambdaQueryWrapper<Question>());
        long userCount = userMapper.selectCount(new LambdaQueryWrapper<User>());
        long recordCount = examRecordMapper.selectCount(new LambdaQueryWrapper<ExamRecord>());

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("paperCount", paperCount);
        overview.put("questionCount", questionCount);
        overview.put("userCount", userCount);
        overview.put("examRecordCount", recordCount);
        data.put("overview", overview);
        data.put("message", "您的查询暂未匹配到具体数据类别，以下是系统概览");
        return data;
    }

    // ==================== 上下文构建 ====================

    /**
     * 将数据库查询结构转为自然语言上下文文本，供 AI 参考回答
     */
    private String buildDataContext(Map<String, Object> data) {
        StringBuilder sb = new StringBuilder();
        sb.append("以下是从考试系统数据库查询到的数据，请基于这些数据回答用户问题：\n\n");
        String type = (String) data.getOrDefault("type", "");

        switch (type) {
            case "paper_info" -> {
                @SuppressWarnings("unchecked")
                Map<String, Object> paper = (Map<String, Object>) data.get("paper");
                if (paper != null) {
                    Object duration = paper.get("duration");
                    sb.append("试卷名称：").append(paper.get("title"))
                      .append("，总分：").append(paper.get("totalScore")).append("分")
                      .append("，考试时长：").append(duration != null ? duration + "分钟" : "不限时")
                      .append("，状态：").append("published".equals(paper.get("status")) ? "已发布" : "草稿")
                      .append("，共").append(paper.get("questionCount")).append("道题")
                      .append("，已有").append(paper.get("examCount")).append("人次参加考试")
                      .append("，创建于").append(paper.get("createTime")).append("。\n");
                }
                // 渲染 queryPaperAndRecords 附加的考试统计
                if (data.containsKey("examRecordCount")) {
                    sb.append("该试卷考试统计：共").append(data.get("examRecordCount")).append("人次已提交");
                    if (data.containsKey("examAverageScore")) {
                        sb.append("，平均分").append(data.get("examAverageScore")).append("分");
                    }
                    sb.append("。\n");
                }
                // 渲染 queryPaperAndRecords 附加的学生个人成绩
                if (data.containsKey("studentScore")) {
                    sb.append("学生").append(data.get("studentName"))
                      .append(" 该试卷成绩：").append(data.get("studentScore")).append("分")
                      .append("，答对").append(data.get("studentCorrectCount")).append("/")
                      .append(data.get("studentQuestionCount")).append("题")
                      .append("，正确率").append(data.get("studentCorrectRate")).append("%")
                      .append("。\n");
                }
            }
            case "exam_records" -> {
                sb.append("共有").append(data.get("totalRecords")).append("条考试记录");
                if (data.containsKey("averageScore")) {
                    sb.append("，平均分").append(data.get("averageScore"))
                      .append("，最高分").append(data.get("maxScore"))
                      .append("，最低分").append(data.get("minScore"));
                }
                sb.append("。\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> records = (List<Map<String, Object>>) data.get("records");
                if (records != null) {
                    for (Map<String, Object> r : records) {
                        sb.append("- ").append(r.get("studentName"))
                          .append(" 在试卷「").append(r.get("paperTitle"))
                          .append("」中得分").append(r.get("score")).append("/").append(r.get("paperTotalScore"));
                        // 有真实正确率数据时展示答对题数/总题数
                        Object correctCount = r.get("correctCount");
                        Object questionCount = r.get("questionCount");
                        Object correctRate = r.get("correctRate");
                        if (correctCount != null && questionCount != null &&
                            (Integer)correctCount > 0 && (Integer)questionCount > 0) {
                            sb.append("，答对").append(correctCount).append("题/共").append(questionCount).append("题")
                              .append("，正确率").append(correctRate).append("%");
                        }
                        sb.append("，提交于").append(r.get("submitTime")).append("\n");
                    }
                }
            }
            case "paper_questions" -> {
                sb.append("试卷「").append(data.get("paperTitle"))
                  .append("」共").append(data.get("questionCount")).append("道题目：\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> questions = (List<Map<String, Object>>) data.get("questions");
                if (questions != null) {
                    int idx = 1;
                    for (Map<String, Object> q : questions) {
                        String content = (String) q.get("content");
                        if (content != null && content.length() > 60) {
                            content = content.substring(0, 60) + "...";
                        }
                        sb.append(idx++).append(". 【").append(q.get("type")).append("】")
                          .append(content).append("（").append(q.get("score")).append("分")
                          .append("，难度：").append(q.get("difficulty"))
                          .append("，知识点：").append(q.get("knowledgePoint")).append("）\n");
                    }
                }
            }
            case "paper_list" -> {
                sb.append("系统共有").append(data.get("totalCount")).append("份试卷：\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> papers = (List<Map<String, Object>>) data.get("papers");
                if (papers != null) {
                    for (Map<String, Object> p : papers) {
                        sb.append("- ").append(p.get("title"))
                          .append("（总分").append(p.get("totalScore")).append("分")
                          .append("，时长").append(p.get("duration") != null ? p.get("duration") + "分钟" : "不限")
                          .append("，").append(p.get("questionCount")).append("题")
                          .append("，").append("published".equals(p.get("status")) ? "已发布" : "草稿").append("）\n");
                    }
                }
            }
            case "student_list" -> {
                sb.append("系统共有").append(data.get("totalCount")).append("名学生：\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> students = (List<Map<String, Object>>) data.get("students");
                if (students != null) {
                    for (Map<String, Object> s : students) {
                        sb.append("- ").append(s.get("realName"))
                          .append("（").append(s.get("username")).append("）")
                          .append("，考试次数：").append(s.get("examCount")).append("\n");
                    }
                }
            }
            case "recent_records" -> {
                sb.append("最近").append(data.get("totalCount")).append("条考试记录：\n");
                @SuppressWarnings("unchecked")
                List<Map<String, Object>> records = (List<Map<String, Object>>) data.get("records");
                if (records != null) {
                    for (Map<String, Object> r : records) {
                        sb.append("- ").append(r.get("studentName"))
                          .append(" 在「").append(r.get("paperTitle"))
                          .append("」得分").append(r.get("score"))
                          .append("，提交于").append(r.get("submitTime")).append("\n");
                    }
                }
            }
            case "user_info" -> {
                @SuppressWarnings("unchecked")
                Map<String, Object> user = (Map<String, Object>) data.get("user");
                if (user != null) {
                    sb.append("用户：").append(user.get("realName"))
                      .append("（").append(user.get("username")).append("）")
                      .append("，角色：").append("teacher".equals(user.get("role")) ? "教师" : "学生")
                      .append("，考试次数：").append(user.get("examCount"))
                      .append("，注册于").append(user.get("createTime")).append("。\n");
                } else {
                    sb.append("系统用户统计：教师").append(data.get("teacherCount")).append("人")
                      .append("，学生").append(data.get("studentCount")).append("人")
                      .append("，共").append(data.get("totalCount")).append("人。\n");
                }
            }
            case "general" -> {
                @SuppressWarnings("unchecked")
                Map<String, Object> overview = (Map<String, Object>) data.get("overview");
                sb.append("系统概览：试卷").append(overview.get("paperCount")).append("份")
                  .append("，题目").append(overview.get("questionCount")).append("道")
                  .append("，用户").append(overview.get("userCount")).append("人")
                  .append("，考试记录").append(overview.get("examRecordCount")).append("条。\n");
            }
            default -> {
                sb.append("未匹配到具体数据类别。\n");
            }
        }

        sb.append("\n请基于以上数据，用自然语言简洁地回答用户的问题。如果数据不足以回答，请诚实说明。");
        return sb.toString();
    }

    // ==================== 工具方法 ====================

    /**
     * AI 调用失败时的降级响应：将数据库查询结果直接以 SSE 流式发送给前端
     */
    private void sendFallbackResponse(SseEmitter emitter, String dbContext) {
        try {
            emitter.send(SseEmitter.event().data("**AI 服务暂不可用，以下为数据库查询结果：**\n\n"));
            // 移除给 AI 的提示词部分，只保留纯数据
            String cleanContext = dbContext.replace("以下是从考试系统数据库查询到的数据，请基于这些数据回答用户问题：\n\n", "");
            cleanContext = cleanContext.replaceAll("\n请基于以上数据.*$", "");
            // 模拟流式输出，每次发送一小段
            int chunkSize = 80;
            for (int i = 0; i < cleanContext.length(); i += chunkSize) {
                int end = Math.min(i + chunkSize, cleanContext.length());
                emitter.send(SseEmitter.event().data(cleanContext.substring(i, end)));
                // 小延迟模拟流式体验
                try { Thread.sleep(10); } catch (InterruptedException ignored) { break; }
            }
            emitter.send(SseEmitter.event().data("\n\n> *以上为数据库原始数据，AI 摘要生成失败，请稍后重试。*"));
            emitter.complete();
        } catch (Exception e) {
            log.error("降级响应发送失败", e);
            try { emitter.complete(); } catch (Exception ignored) {}
        }
    }

    private boolean containsAny(String text, String... keywords) {
        String lower = text.toLowerCase();
        for (String kw : keywords) {
            if (lower.contains(kw.toLowerCase())) {
                return true;
            }
        }
        return false;
    }
}
