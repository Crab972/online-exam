package com.exam.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.service.IService;
import com.exam.dto.QuestionQueryRequest;
import com.exam.entity.Question;

import java.util.List;

/**
 * 题目服务接口
 */
public interface QuestionService extends IService<Question> {

    /**
     * 分页查询题目
     *
     * @param request 查询条件
     * @return 分页结果
     */
    IPage<Question> queryQuestions(QuestionQueryRequest request);

    /**
     * 根据ID列表批量查询题目
     *
     * @param ids 题目ID列表
     * @return 题目列表
     */
    List<Question> getQuestionsByIds(List<Long> ids);

    /**
     * 级联删除题目（物理删除试卷-题目关联 + 删除答题明细 + 逻辑删除题目）
     *
     * @param id 题目ID
     * @return 是否删除成功
     */
    boolean removeQuestionById(Long id);
}