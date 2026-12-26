package com.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.exam.dto.ExamStartResponse;
import com.exam.dto.ExamSubmitRequest;
import com.exam.entity.*;
import com.exam.mapper.*;
import com.exam.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 考试服务实现类
 */
@Service
public class ExamServiceImpl implements ExamService {

    private final ExamRecordMapper examRecordMapper;
    private final ExamAnswerMapper examAnswerMapper;
    private final PaperMapper paperMapper;
    private final PaperQuestionMapper paperQuestionMapper;
    private final QuestionMapper questionMapper;

    public ExamServiceImpl(ExamRecordMapper examRecordMapper,
                           ExamAnswerMapper examAnswerMapper,
                           PaperMapper paperMapper,
                           PaperQuestionMapper paperQuestionMapper,
                           QuestionMapper questionMapper) {
        this.examRecordMapper = examRecordMapper;
        this.examAnswerMapper = examAnswerMapper;
        this.paperMapper = paperMapper;
        this.paperQuestionMapper = paperQuestionMapper;
        this.questionMapper = questionMapper;
    }

    @Override
    @Transactional
    public ExamStartResponse startExam(Long paperId, Long userId) {
        // 检查试卷是否存在且已发布
        Paper paper = paperMapper.selectById(paperId);
        if (paper == null) {
            throw new RuntimeException("试卷不存在");
        }
        if (!"published".equals(paper.getStatus())) {
            throw new RuntimeException("试卷尚未发布，无法开始考试");
        }

        // 检查是否已有进行中的考试记录
        ExamRecord existingRecord = examRecordMapper.selectOne(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, paperId)
                        .eq(ExamRecord::getUserId, userId)
                        .eq(ExamRecord::getStatus, "in_progress"));
        if (existingRecord != null) {
            // 返回已有的考试记录及题目
            ExamStartResponse response = new ExamStartResponse();
            response.setRecordId(existingRecord.getId());
            response.setPaperTitle(paper.getTitle());
            response.setDuration(paper.getDuration());
            response.setStartTime(existingRecord.getStartTime());
            response.setEndTime(existingRecord.getEndTime());
            // 加载题目
            List<PaperQuestion> paperQuestions = paperQuestionMapper.selectList(
                    new LambdaQueryWrapper<PaperQuestion>()
                            .eq(PaperQuestion::getPaperId, paperId)
                            .orderByAsc(PaperQuestion::getSortOrder));
            List<Long> questionIds = paperQuestions.stream()
                    .map(PaperQuestion::getQuestionId)
                    .toList();
            List<Question> questions = questionMapper.selectBatchIds(questionIds);
            // 注入分值
            Map<Long, Integer> scoreMap = paperQuestions.stream()
                    .collect(Collectors.toMap(PaperQuestion::getQuestionId, PaperQuestion::getScore));
            questions.forEach(q -> {
                q.setAnswer(null);
                q.setScore(scoreMap.getOrDefault(q.getId(), 0));
            });
            response.setQuestions(questions);
            return response;
        }

        // 重做授权检查：已有已提交记录时，必须存在 assigned>0 的记录才允许重做
        long submittedCount = examRecordMapper.selectCount(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, paperId)
                        .eq(ExamRecord::getUserId, userId)
                        .eq(ExamRecord::getStatus, "submitted"));
        if (submittedCount > 0) {
            boolean hasAssigned = examRecordMapper.selectCount(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getPaperId, paperId)
                            .eq(ExamRecord::getUserId, userId)
                            .gt(ExamRecord::getAssigned, 0)) > 0;
            if (!hasAssigned) {
                throw new RuntimeException("该试卷已提交，如需重做请联系教师指派");
            }
        }

        // 创建考试记录
        ExamRecord record = new ExamRecord();
        record.setUserId(userId);
        record.setPaperId(paperId);
        record.setStartTime(LocalDateTime.now());
        // 计算结束时间
        if (paper.getDuration() != null && paper.getDuration() > 0) {
            record.setEndTime(LocalDateTime.now().plusMinutes(paper.getDuration()));
        }
        record.setStatus("in_progress");
        examRecordMapper.insert(record);

        // 构建响应
        ExamStartResponse response = new ExamStartResponse();
        response.setRecordId(record.getId());
        response.setPaperTitle(paper.getTitle());
        response.setDuration(paper.getDuration());
        response.setStartTime(record.getStartTime());
        response.setEndTime(record.getEndTime());

        // 获取题目列表（不含答案）
        List<PaperQuestion> paperQuestions = paperQuestionMapper.selectList(
                new LambdaQueryWrapper<PaperQuestion>()
                        .eq(PaperQuestion::getPaperId, paperId)
                        .orderByAsc(PaperQuestion::getSortOrder));
        List<Long> questionIds = paperQuestions.stream()
                .map(PaperQuestion::getQuestionId)
                .toList();
        List<Question> questions = questionMapper.selectBatchIds(questionIds);
        // 注入分值，不返回答案
        Map<Long, Integer> scoreMapNew = paperQuestions.stream()
                .collect(Collectors.toMap(PaperQuestion::getQuestionId, PaperQuestion::getScore));
        questions.forEach(q -> {
            q.setAnswer(null);
            q.setScore(scoreMapNew.getOrDefault(q.getId(), 0));
        });
        response.setQuestions(questions);

        return response;
    }

    @Override
    @Transactional
    public ExamRecord submitExam(ExamSubmitRequest request, Long userId) {
        ExamRecord record = examRecordMapper.selectById(request.getRecordId());
        if (record == null) {
            throw new RuntimeException("考试记录不存在");
        }
        if (!record.getUserId().equals(userId)) {
            throw new RuntimeException("无权操作该考试记录");
        }
        if ("submitted".equals(record.getStatus())) {
            throw new RuntimeException("该试卷已提交，不可重复提交");
        }

        // 获取试卷关联的题目和分值
        List<PaperQuestion> paperQuestions = paperQuestionMapper.selectList(
                new LambdaQueryWrapper<PaperQuestion>()
                        .eq(PaperQuestion::getPaperId, record.getPaperId())
                        .orderByAsc(PaperQuestion::getSortOrder));

        // 构建 questionId -> PaperQuestion 的映射
        Map<Long, PaperQuestion> pqMap = paperQuestions.stream()
                .collect(Collectors.toMap(PaperQuestion::getQuestionId, pq -> pq));

        // 获取所有题目详情
        List<Long> questionIds = paperQuestions.stream()
                .map(PaperQuestion::getQuestionId)
                .toList();
        List<Question> questions = questionMapper.selectBatchIds(questionIds);
        Map<Long, Question> questionMap = questions.stream()
                .collect(Collectors.toMap(Question::getId, q -> q));

        // 逐题比对答案并评分
        int totalScore = 0;
        List<ExamAnswer> answers = new ArrayList<>();

        for (ExamSubmitRequest.AnswerItem item : request.getAnswers()) {
            Question question = questionMap.get(item.getQuestionId());
            PaperQuestion pq = pqMap.get(item.getQuestionId());
            int score = pq != null ? pq.getScore() : 0;

            boolean isCorrect = checkAnswer(question, item.getUserAnswer());

            ExamAnswer answer = new ExamAnswer();
            answer.setRecordId(record.getId());
            answer.setQuestionId(item.getQuestionId());
            answer.setUserAnswer(item.getUserAnswer());
            answer.setIsCorrect(isCorrect ? 1 : 0);
            answer.setScore(isCorrect ? score : 0);
            answers.add(answer);

            if (isCorrect) {
                totalScore += score;
            }
        }

        // 统计答对题数、总题数、正确率
        int correctCount = 0;
        for (ExamAnswer answer : answers) {
            if (answer.getIsCorrect() != null && answer.getIsCorrect() == 1) {
                correctCount++;
            }
        }
        int questionCount = answers.size();
        BigDecimal correctRate = questionCount > 0
                ? BigDecimal.valueOf(correctCount * 100.0 / questionCount).setScale(2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        // 错题去重：清理该学生同试卷的旧错题记录
        // 查询本次之前的考试记录（同学生、同试卷、不同记录ID）
        List<ExamRecord> oldRecords = examRecordMapper.selectList(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, record.getPaperId())
                        .eq(ExamRecord::getUserId, userId)
                        .ne(ExamRecord::getId, request.getRecordId()));
        if (!oldRecords.isEmpty()) {
            List<Long> oldRecordIds = oldRecords.stream().map(ExamRecord::getId).toList();
            // 查询旧记录中的所有错题
            List<ExamAnswer> oldWrongAnswers = examAnswerMapper.selectList(
                    new LambdaQueryWrapper<ExamAnswer>()
                            .eq(ExamAnswer::getIsCorrect, 0)
                            .in(ExamAnswer::getRecordId, oldRecordIds));
            // 收集本次答题的题目ID集合
            Set<Long> currentQids = answers.stream()
                    .map(ExamAnswer::getQuestionId)
                    .collect(Collectors.toSet());
            // 删除旧错题：只要本次重新作答了（无论对错），旧的错题记录都应移除
            List<Long> toDeleteIds = oldWrongAnswers.stream()
                    .filter(a -> currentQids.contains(a.getQuestionId()))
                    .map(ExamAnswer::getId)
                    .toList();
            if (!toDeleteIds.isEmpty()) {
                examAnswerMapper.deleteBatchIds(toDeleteIds);
            }
        }

        // 批量保存答题明细
        for (ExamAnswer answer : answers) {
            examAnswerMapper.insert(answer);
        }

        // 消耗指派次数
        // 优先消耗当前记录自身的 assigned（教师直接创建 in_progress 记录并 assigned=1 的场景）
        // 若当前记录无指派，则从旧记录中消耗
        if (record.getAssigned() != null && record.getAssigned() > 0) {
            record.setAssigned(record.getAssigned() - 1);
        } else {
            long otherSubmittedCount = examRecordMapper.selectCount(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getPaperId, record.getPaperId())
                            .eq(ExamRecord::getUserId, userId)
                            .eq(ExamRecord::getStatus, "submitted")
                            .ne(ExamRecord::getId, request.getRecordId()));
            if (otherSubmittedCount > 0) {
                List<ExamRecord> otherRecords = examRecordMapper.selectList(
                        new LambdaQueryWrapper<ExamRecord>()
                                .eq(ExamRecord::getPaperId, record.getPaperId())
                                .eq(ExamRecord::getUserId, userId)
                                .gt(ExamRecord::getAssigned, 0)
                                .ne(ExamRecord::getId, request.getRecordId())
                                .orderByAsc(ExamRecord::getId)
                                .last("LIMIT 1"));
                if (!otherRecords.isEmpty()) {
                    ExamRecord target = otherRecords.get(0);
                    target.setAssigned(target.getAssigned() - 1);
                    examRecordMapper.updateById(target);
                }
            }
        }

        // 更新考试记录
        record.setSubmitTime(LocalDateTime.now());
        record.setStatus("submitted");
        record.setTotalScore(totalScore);
        record.setCorrectCount(correctCount);
        record.setQuestionCount(questionCount);
        record.setCorrectRate(correctRate);
        examRecordMapper.updateById(record);

        return record;
    }

    /**
     * 判断答案是否正确
     */
    private boolean checkAnswer(Question question, String userAnswer) {
        if (question == null || userAnswer == null) {
            return false;
        }

        String correctAnswer = question.getAnswer();
        String type = question.getType();

        switch (type) {
            case "single":
                // 单选题：完全匹配
                return correctAnswer != null && correctAnswer.trim().equalsIgnoreCase(userAnswer.trim());

            case "multi":
                // 多选题：答案排序后匹配
                if (correctAnswer == null) return false;
                // 去除逗号后再排序比对（前端多选用逗号分隔如"A,B,D"，数据库存"ABD"）
                String sortedCorrect = sortString(correctAnswer.trim().replace(",", ""));
                String sortedUser = sortString(userAnswer.trim().replace(",", ""));
                return sortedCorrect.equalsIgnoreCase(sortedUser);

            case "judge":
                // 判断题：匹配
                return correctAnswer != null && correctAnswer.trim().equalsIgnoreCase(userAnswer.trim());

            default:
                return false;
        }
    }

    /**
     * 对字符串中的字符排序（用于多选题答案比对）
     */
    private String sortString(String str) {
        char[] chars = str.toCharArray();
        Arrays.sort(chars);
        return new String(chars);
    }

    @Override
    public Map<String, Object> getExamResult(Long recordId) {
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

        Paper paper = paperMapper.selectById(record.getPaperId());

        // 查询答题明细
        List<ExamAnswer> answers = examAnswerMapper.selectList(
                new LambdaQueryWrapper<ExamAnswer>()
                        .eq(ExamAnswer::getRecordId, recordId));

        int correctCount = 0;
        int wrongCount = 0;
        for (ExamAnswer a : answers) {
            if (a.getIsCorrect() != null && a.getIsCorrect() == 1) {
                correctCount++;
            } else {
                wrongCount++;
            }
        }

        // 逐题详情
        List<Map<String, Object>> answerDetails = new ArrayList<>();
        if (!answers.isEmpty()) {
            List<Long> questionIds = answers.stream()
                    .map(ExamAnswer::getQuestionId).toList();
            Map<Long, Question> questionMap = questionMapper.selectBatchIds(questionIds)
                    .stream().collect(Collectors.toMap(Question::getId, q -> q));

            // 获取试卷分值的映射
            List<PaperQuestion> paperQuestions = paperQuestionMapper.selectList(
                    new LambdaQueryWrapper<PaperQuestion>()
                            .eq(PaperQuestion::getPaperId, record.getPaperId()));
            Map<Long, Integer> scoreMap = paperQuestions.stream()
                    .collect(Collectors.toMap(PaperQuestion::getQuestionId, PaperQuestion::getScore));

            for (ExamAnswer a : answers) {
                Question q = questionMap.get(a.getQuestionId());
                Map<String, Object> detail = new HashMap<>();
                detail.put("questionId", a.getQuestionId());
                detail.put("questionType", q != null ? q.getType() : "");
                detail.put("questionContent", q != null ? q.getContent() : "");
                detail.put("userAnswer", a.getUserAnswer());
                detail.put("correctAnswer", q != null ? q.getAnswer() : "");
                detail.put("isCorrect", a.getIsCorrect());
                detail.put("score", a.getScore());
                detail.put("questionScore", scoreMap.getOrDefault(a.getQuestionId(), 0));
                answerDetails.add(detail);
            }
        }

        // 组装结果
        Map<String, Object> result = new HashMap<>();
        result.put("id", record.getId());
        result.put("userId", record.getUserId());
        result.put("paperId", record.getPaperId());
        result.put("startTime", record.getStartTime());
        result.put("endTime", record.getEndTime());
        result.put("submitTime", record.getSubmitTime());
        result.put("status", record.getStatus());
        result.put("totalScore", record.getTotalScore());
        result.put("createTime", record.getCreateTime());
        result.put("paperTitle", paper != null ? paper.getTitle() : "");
        result.put("paperTotalScore", paper != null ? paper.getTotalScore() : 100);
        result.put("correctCount", correctCount);
        result.put("wrongCount", wrongCount);
        result.put("answers", answerDetails);

        return result;
    }

    @Override
    public List<Map<String, Object>> getMyRecords(Long userId) {
        List<ExamRecord> records = examRecordMapper.selectList(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getUserId, userId)
                        .orderByDesc(ExamRecord::getCreateTime));

        List<Map<String, Object>> result = new ArrayList<>();
        for (ExamRecord record : records) {
            Map<String, Object> map = new HashMap<>();
            map.put("id", record.getId());
            map.put("userId", record.getUserId());
            map.put("paperId", record.getPaperId());
            map.put("startTime", record.getStartTime());
            map.put("endTime", record.getEndTime());
            map.put("submitTime", record.getSubmitTime());
            map.put("status", record.getStatus());
            map.put("totalScore", record.getTotalScore());
            map.put("createTime", record.getCreateTime());

            Paper paper = paperMapper.selectById(record.getPaperId());
            map.put("paperTitle", paper != null ? paper.getTitle() : "");

            result.add(map);
        }
        return result;
    }

    @Override
    public List<ExamRecord> getPaperRecords(Long paperId) {
        return examRecordMapper.selectList(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, paperId)
                        .orderByDesc(ExamRecord::getCreateTime));
    }

    @Override
    public List<Map<String, Object>> getWrongAnswers(Long userId, Long paperId) {
        // 构建子查询：查询该用户的考试记录
        String subQuery = "SELECT id FROM exam_record WHERE user_id = " + userId;
        if (paperId != null) {
            subQuery += " AND paper_id = " + paperId;
        }
        // 查询该用户所有错误答案
        List<ExamAnswer> wrongAnswers = examAnswerMapper.selectList(
                new LambdaQueryWrapper<ExamAnswer>()
                        .eq(ExamAnswer::getIsCorrect, 0)
                        .inSql(ExamAnswer::getRecordId, subQuery));

        if (wrongAnswers.isEmpty()) {
            return Collections.emptyList();
        }

        List<Long> recordIds = wrongAnswers.stream()
                .map(ExamAnswer::getRecordId)
                .distinct()
                .toList();
        List<Long> questionIds = wrongAnswers.stream()
                .map(ExamAnswer::getQuestionId)
                .distinct()
                .toList();

        // 批量查询关联数据
        Map<Long, ExamRecord> recordMap = examRecordMapper.selectBatchIds(recordIds).stream()
                .collect(Collectors.toMap(ExamRecord::getId, r -> r));
        Map<Long, Question> questionMap = questionMapper.selectBatchIds(questionIds).stream()
                .collect(Collectors.toMap(Question::getId, q -> q));
        List<Paper> papers = paperMapper.selectList(
                new LambdaQueryWrapper<Paper>()
                        .eq(Paper::getDeleted, 0)
                        .in(Paper::getId, recordMap.values().stream()
                                .map(ExamRecord::getPaperId).distinct().toList()));
        Map<Long, Paper> paperMap = papers.stream()
                .collect(Collectors.toMap(Paper::getId, p -> p));

        // 组装结果
        List<Map<String, Object>> result = new ArrayList<>();
        for (ExamAnswer answer : wrongAnswers) {
            Map<String, Object> item = new HashMap<>();
            Question q = questionMap.get(answer.getQuestionId());
            ExamRecord r = recordMap.get(answer.getRecordId());
            Paper p = r != null ? paperMap.get(r.getPaperId()) : null;

            item.put("id", answer.getId());
            item.put("questionId", answer.getQuestionId());
            item.put("questionContent", q != null ? q.getContent() : "");
            item.put("questionType", q != null ? q.getType() : "");
            item.put("userAnswer", answer.getUserAnswer());
            item.put("correctAnswer", q != null ? q.getAnswer() : "");
            item.put("analysis", q != null ? q.getAnalysis() : "");
            item.put("paperTitle", p != null ? p.getTitle() : "");
            item.put("examTime", r != null ? r.getSubmitTime() : null);
            result.add(item);
        }
        return result;
    }

    @Override
    public List<Map<String, Object>> getWrongAnswerPapers(Long userId) {
        // 查询该用户所有错误答案
        List<ExamAnswer> wrongAnswers = examAnswerMapper.selectList(
                new LambdaQueryWrapper<ExamAnswer>()
                        .eq(ExamAnswer::getIsCorrect, 0)
                        .inSql(ExamAnswer::getRecordId,
                                "SELECT id FROM exam_record WHERE user_id = " + userId));

        if (wrongAnswers.isEmpty()) {
            return Collections.emptyList();
        }

        Set<Long> recordIds = wrongAnswers.stream()
                .map(ExamAnswer::getRecordId)
                .collect(Collectors.toSet());

        List<ExamRecord> records = examRecordMapper.selectBatchIds(recordIds);
        Set<Long> paperIds = records.stream()
                .map(ExamRecord::getPaperId)
                .collect(Collectors.toSet());

        // PaperMapper 有 @TableLogic，自动过滤已删除的试卷
        List<Paper> papers = paperMapper.selectBatchIds(paperIds);

        return papers.stream().map(p -> {
            Map<String, Object> item = new HashMap<>();
            item.put("paperId", p.getId());
            item.put("paperTitle", p.getTitle());
            return item;
        }).collect(Collectors.toList());
    }
}
