package com.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.exam.dto.PaperCreateRequest;
import com.exam.dto.RandomPaperRequest;
import com.exam.entity.Paper;
import com.exam.entity.PaperQuestion;
import com.exam.entity.ExamRecord;
import com.exam.entity.ExamAdvice;
import com.exam.entity.ExamAnswer;
import com.exam.entity.Question;
import com.exam.mapper.ExamAdviceMapper;
import com.exam.mapper.ExamAnswerMapper;
import com.exam.mapper.ExamRecordMapper;
import com.exam.mapper.PaperMapper;
import com.exam.mapper.PaperQuestionMapper;
import com.exam.security.SecurityUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 试卷服务实现类
 */
@Service
public class PaperServiceImpl extends ServiceImpl<PaperMapper, Paper> implements PaperService {

    private final PaperQuestionMapper paperQuestionMapper;
    private final QuestionService questionService;
    private final ExamRecordMapper examRecordMapper;
    private final ExamAnswerMapper examAnswerMapper;
    private final ExamAdviceMapper examAdviceMapper;

    public PaperServiceImpl(PaperQuestionMapper paperQuestionMapper,
                            QuestionService questionService,
                            ExamRecordMapper examRecordMapper,
                            ExamAnswerMapper examAnswerMapper,
                            ExamAdviceMapper examAdviceMapper) {
        this.paperQuestionMapper = paperQuestionMapper;
        this.questionService = questionService;
        this.examRecordMapper = examRecordMapper;
        this.examAnswerMapper = examAnswerMapper;
        this.examAdviceMapper = examAdviceMapper;
    }

    @Override
    @Transactional
    public Paper createPaper(PaperCreateRequest request, Long userId) {
        // 创建试卷
        Paper paper = new Paper();
        paper.setTitle(request.getTitle());
        paper.setDescription(request.getDescription());
        paper.setTotalScore(request.getTotalScore());
        paper.setDuration(request.getDuration());
        paper.setCreateUserId(userId);
        paper.setStatus("draft");
        save(paper);

        // 关联题目
        List<Long> questionIds = request.getQuestionIds();
        List<Integer> scores = request.getScores();
        List<PaperQuestion> paperQuestions = new ArrayList<>();

        for (int i = 0; i < questionIds.size(); i++) {
            PaperQuestion pq = new PaperQuestion();
            pq.setPaperId(paper.getId());
            pq.setQuestionId(questionIds.get(i));
            pq.setScore(i < scores.size() ? scores.get(i) : 0);
            pq.setSortOrder(i + 1);
            paperQuestions.add(pq);
        }

        // 批量保存关联
        for (PaperQuestion pq : paperQuestions) {
            paperQuestionMapper.insert(pq);
        }

        return paper;
    }

    @Override
    public void updateStatus(Long paperId, String status) {
        Paper paper = getById(paperId);
        if (paper == null) {
            throw new RuntimeException("试卷不存在");
        }
        paper.setStatus(status);
        updateById(paper);
    }

    @Override
    public List<Paper> listPapers(String status) {
        LambdaQueryWrapper<Paper> wrapper = new LambdaQueryWrapper<>();
        if (status != null && !status.isEmpty()) {
            wrapper.eq(Paper::getStatus, status);
        }
        wrapper.orderByDesc(Paper::getCreateTime);
        List<Paper> papers = list(wrapper);

        // 填充每个试卷的题目数量
        for (Paper paper : papers) {
            Long count = paperQuestionMapper.selectCount(
                    new LambdaQueryWrapper<PaperQuestion>()
                            .eq(PaperQuestion::getPaperId, paper.getId()));
            paper.setQuestionCount(count != null ? count.intValue() : 0);
        }

        return papers;
    }

    @Override
    public Paper getPaperDetail(Long paperId) {
        Paper paper = getById(paperId);
        if (paper == null) {
            throw new RuntimeException("试卷不存在");
        }

        // 查询关联的题目
        List<PaperQuestion> paperQuestions = paperQuestionMapper.selectList(
                new LambdaQueryWrapper<PaperQuestion>()
                        .eq(PaperQuestion::getPaperId, paperId)
                        .orderByAsc(PaperQuestion::getSortOrder));

        // 查询题目详情
        List<Long> questionIds = paperQuestions.stream()
                .map(PaperQuestion::getQuestionId)
                .toList();
        List<Question> questions = questionService.getQuestionsByIds(questionIds);

        // 提取分值列表
        List<Integer> questionScores = paperQuestions.stream()
                .map(PaperQuestion::getScore)
                .toList();

        // 设置到 Paper 的扩展字段中
        paper.setQuestions(questions);
        paper.setQuestionScores(questionScores);
        paper.setQuestionCount(questions.size());

        // 查询当前用户的考试记录（如有）
        Long currentUserId = SecurityUtils.getCurrentUserId();
        if (currentUserId != null) {
            ExamRecord record = examRecordMapper.selectOne(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getPaperId, paperId)
                            .eq(ExamRecord::getUserId, currentUserId)
                            .eq(ExamRecord::getStatus, "submitted")
                            .orderByDesc(ExamRecord::getId)
                            .last("LIMIT 1"));
            if (record != null) {
                paper.setHasTaken(true);
                paper.setExamScore(record.getTotalScore());
                paper.setExamRecordId(record.getId());
            }
        }

        return paper;
    }

    @Override
    public List<Paper> listPapersForStudent(Long userId, String filter) {
        // 只查已发布的试卷
        LambdaQueryWrapper<Paper> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(Paper::getStatus, "published");
        wrapper.orderByDesc(Paper::getCreateTime);
        List<Paper> papers = list(wrapper);

        // 查询该学生对每份试卷的考试记录
        for (Paper paper : papers) {
            // 题目数
            Long count = paperQuestionMapper.selectCount(
                    new LambdaQueryWrapper<PaperQuestion>()
                            .eq(PaperQuestion::getPaperId, paper.getId()));
            paper.setQuestionCount(count != null ? count.intValue() : 0);

            // 考试状态
            ExamRecord record = examRecordMapper.selectOne(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getPaperId, paper.getId())
                            .eq(ExamRecord::getUserId, userId)
                            .eq(ExamRecord::getStatus, "submitted")
                            .orderByDesc(ExamRecord::getId)
                            .last("LIMIT 1"));
            if (record != null) {
                paper.setHasTaken(true);
                paper.setExamScore(record.getTotalScore());
                paper.setExamRecordId(record.getId());
            } else {
                paper.setHasTaken(false);
            }

            // 检查是否存在剩余指派次数：任意一条 assigned>0 即允许重做
            boolean canRetake = examRecordMapper.selectCount(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getPaperId, paper.getId())
                            .eq(ExamRecord::getUserId, userId)
                            .gt(ExamRecord::getAssigned, 0)) > 0;
            paper.setCanRetake(canRetake);
        }

        // 根据筛选条件过滤
        if ("taken".equals(filter)) {
            papers = papers.stream().filter(p -> Boolean.TRUE.equals(p.getHasTaken())).toList();
        } else if ("untaken".equals(filter)) {
            papers = papers.stream().filter(p -> !Boolean.TRUE.equals(p.getHasTaken())).toList();
        }

        return papers;
    }

    @Override
    @Transactional
    public void deletePaper(Long paperId) {
        Paper paper = getById(paperId);
        if (paper == null) {
            throw new RuntimeException("试卷不存在");
        }

        // 1. 删除该试卷所有考试答案 + AI 建议
        List<ExamRecord> records = examRecordMapper.selectList(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, paperId));
        if (!records.isEmpty()) {
            List<Long> recordIds = records.stream().map(ExamRecord::getId).toList();
            examAnswerMapper.delete(
                    new LambdaQueryWrapper<ExamAnswer>()
                            .in(ExamAnswer::getRecordId, recordIds));
            examAdviceMapper.delete(
                    new LambdaQueryWrapper<ExamAdvice>()
                            .in(ExamAdvice::getRecordId, recordIds));
        }

        // 2. 删除该试卷所有考试记录
        examRecordMapper.delete(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, paperId));

        // 3. 物理删除试卷-题目关联（绕过 @TableLogic）
        paperQuestionMapper.deleteByPaperIdPhysically(paperId);

        // 4. 物理删除试卷（绕过 @TableLogic）
        PaperMapper paperMapper = (PaperMapper) getBaseMapper();
        paperMapper.deleteByIdPhysically(paperId);
    }

    @Override
    @Transactional
    public void republishPaper(Long paperId) {
        Paper paper = getById(paperId);
        if (paper == null) {
            throw new RuntimeException("试卷不存在");
        }
        if (!"published".equals(paper.getStatus())) {
            throw new RuntimeException("只有已发布的试卷才能重新发布");
        }

        // 1. 删除该试卷所有考试答案 + AI 建议
        List<ExamRecord> records = examRecordMapper.selectList(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, paperId));
        if (!records.isEmpty()) {
            List<Long> recordIds = records.stream().map(ExamRecord::getId).toList();
            examAnswerMapper.delete(
                    new LambdaQueryWrapper<ExamAnswer>()
                            .in(ExamAnswer::getRecordId, recordIds));
            examAdviceMapper.delete(
                    new LambdaQueryWrapper<ExamAdvice>()
                            .in(ExamAdvice::getRecordId, recordIds));
        }

        // 2. 删除该试卷所有考试记录
        examRecordMapper.delete(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, paperId));

        // 3. 保持试卷已发布状态，不修改
    }

    @Override
    @Transactional
    public Paper createRandomPaper(RandomPaperRequest request, Long userId) {
        // 计算各题型需要抽取的数量
        int qTotal = 0;
        int singleNeed = request.getSingleCount() != null ? request.getSingleCount() : 0;
        int multiNeed = request.getMultiCount() != null ? request.getMultiCount() : 0;
        int judgeNeed = request.getJudgeCount() != null ? request.getJudgeCount() : 0;
        qTotal = singleNeed + multiNeed + judgeNeed;

        // 如果传了 questionCount 但没有分题型数量，则均分
        if (qTotal == 0 && request.getQuestionCount() != null && request.getQuestionCount() > 0) {
            int total = request.getQuestionCount();
            singleNeed = total / 3 + (total % 3 > 0 ? 1 : 0);
            multiNeed = total / 3 + (total % 3 > 1 ? 1 : 0);
            judgeNeed = total / 3;
        }

        // 至少需要 1 道题
        if (singleNeed + multiNeed + judgeNeed == 0) {
            singleNeed = 5;
            multiNeed = 3;
            judgeNeed = 2;
        }

        // 从题库中按条件查询题目
        LambdaQueryWrapper<Question> singleWrapper = new LambdaQueryWrapper<Question>()
                .eq(Question::getType, "single");
        if (request.getDifficulty() != null && !request.getDifficulty().isEmpty()) {
            singleWrapper.eq(Question::getDifficulty, request.getDifficulty());
        }
        List<Question> singlePool = questionService.list(singleWrapper);

        LambdaQueryWrapper<Question> multiWrapper = new LambdaQueryWrapper<Question>()
                .eq(Question::getType, "multi");
        if (request.getDifficulty() != null && !request.getDifficulty().isEmpty()) {
            multiWrapper.eq(Question::getDifficulty, request.getDifficulty());
        }
        List<Question> multiPool = questionService.list(multiWrapper);

        LambdaQueryWrapper<Question> judgeWrapper = new LambdaQueryWrapper<Question>()
                .eq(Question::getType, "judge");
        if (request.getDifficulty() != null && !request.getDifficulty().isEmpty()) {
            judgeWrapper.eq(Question::getDifficulty, request.getDifficulty());
        }
        List<Question> judgePool = questionService.list(judgeWrapper);

        // 校验题库是否充足
        if (singleNeed > singlePool.size()) {
            throw new RuntimeException("题库中单选题不足（需要" + singleNeed + "道，仅" + singlePool.size() + "道可用）");
        }
        if (multiNeed > multiPool.size()) {
            throw new RuntimeException("题库中多选题不足（需要" + multiNeed + "道，仅" + multiPool.size() + "道可用）");
        }
        if (judgeNeed > judgePool.size()) {
            throw new RuntimeException("题库中判断题不足（需要" + judgeNeed + "道，仅" + judgePool.size() + "道可用）");
        }

        // 随机选取
        Collections.shuffle(singlePool);
        Collections.shuffle(multiPool);
        Collections.shuffle(judgePool);
        List<Question> selected = new ArrayList<>();
        selected.addAll(singlePool.subList(0, singleNeed));
        selected.addAll(multiPool.subList(0, multiNeed));
        selected.addAll(judgePool.subList(0, judgeNeed));

        // 打乱最终顺序
        Collections.shuffle(selected);

        // 按总分计算每题分值（均分）
        int totalScore = request.getTotalScore() != null ? request.getTotalScore() : 100;
        int totalCount = selected.size();
        int baseScore = totalScore / totalCount;
        int remainder = totalScore % totalCount;

        // 创建试卷
        Paper paper = new Paper();
        paper.setTitle(request.getTitle() != null && !request.getTitle().isEmpty()
                ? request.getTitle()
                : "随机试卷 - " + LocalDateTime.now().toString().substring(0, 16));
        paper.setDescription(request.getDescription());
        paper.setTotalScore(totalScore);
        paper.setDuration(request.getDuration() != null ? request.getDuration() : 60);
        paper.setCreateUserId(userId);
        paper.setStatus("draft");
        save(paper);

        // 关联题目
        List<PaperQuestion> paperQuestions = new ArrayList<>();
        for (int i = 0; i < selected.size(); i++) {
            Question q = selected.get(i);
            int score = baseScore + (i < remainder ? 1 : 0);
            PaperQuestion pq = new PaperQuestion();
            pq.setPaperId(paper.getId());
            pq.setQuestionId(q.getId());
            pq.setScore(score);
            pq.setSortOrder(i + 1);
            paperQuestions.add(pq);
        }

        for (PaperQuestion pq : paperQuestions) {
            paperQuestionMapper.insert(pq);
        }

        paper.setQuestionCount(totalCount);
        return paper;
    }
}
