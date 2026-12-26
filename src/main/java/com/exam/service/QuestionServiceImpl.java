package com.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.exam.dto.QuestionQueryRequest;
import com.exam.entity.ExamAnswer;
import com.exam.entity.Question;
import com.exam.mapper.ExamAnswerMapper;
import com.exam.mapper.PaperQuestionMapper;
import com.exam.mapper.QuestionMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 题目服务实现类
 */
@Service
public class QuestionServiceImpl extends ServiceImpl<QuestionMapper, Question> implements QuestionService {

    private final QuestionMapper questionMapper;
    private final PaperQuestionMapper paperQuestionMapper;
    private final ExamAnswerMapper examAnswerMapper;

    public QuestionServiceImpl(QuestionMapper questionMapper,
                               PaperQuestionMapper paperQuestionMapper,
                               ExamAnswerMapper examAnswerMapper) {
        this.questionMapper = questionMapper;
        this.paperQuestionMapper = paperQuestionMapper;
        this.examAnswerMapper = examAnswerMapper;
    }

    @Override
    public IPage<Question> queryQuestions(QuestionQueryRequest request) {
        LambdaQueryWrapper<Question> wrapper = new LambdaQueryWrapper<>();

        // 按题型筛选
        if (StringUtils.hasText(request.getType())) {
            wrapper.eq(Question::getType, request.getType());
        }
        // 按难度筛选
        if (StringUtils.hasText(request.getDifficulty())) {
            wrapper.eq(Question::getDifficulty, request.getDifficulty());
        }
        // 按知识点筛选
        if (StringUtils.hasText(request.getKnowledgePoint())) {
            wrapper.eq(Question::getKnowledgePoint, request.getKnowledgePoint());
        }
        // 按关键词搜索（模糊匹配题干）
        if (StringUtils.hasText(request.getKeyword())) {
            wrapper.like(Question::getContent, request.getKeyword());
        }

        wrapper.orderByDesc(Question::getCreateTime);

        // 分页
        int pageNum = (request.getPage() != null && request.getPage() > 0) ? request.getPage() : 1;
        int pageSize = (request.getSize() != null && request.getSize() > 0) ? request.getSize() : 10;
        Page<Question> page = new Page<>(pageNum, pageSize);

        return page(page, wrapper);
    }

    @Override
    public List<Question> getQuestionsByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return listByIds(ids);
    }

    @Transactional
    public boolean removeQuestionById(Long id) {
        // 1. 物理删除试卷-题目关联（绕过 @TableLogic）
        paperQuestionMapper.deleteByQuestionIdPhysically(id);
        // 2. 删除该题目的所有答题明细
        examAnswerMapper.delete(
                new LambdaQueryWrapper<ExamAnswer>()
                        .eq(ExamAnswer::getQuestionId, id));
        // 3. 物理删除题目（绕过 @TableLogic）
        return questionMapper.deleteByIdPhysically(id) > 0;
    }
}
