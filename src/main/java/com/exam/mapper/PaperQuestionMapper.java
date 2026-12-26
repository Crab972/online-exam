package com.exam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.exam.entity.PaperQuestion;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试卷题目关联 Mapper 接口
 */
@Mapper
public interface PaperQuestionMapper extends BaseMapper<PaperQuestion> {

    /** 物理删除：绕过 @TableLogic，直接 DELETE FROM */
    @Delete("DELETE FROM exam_paper_question WHERE paper_id = #{paperId}")
    int deleteByPaperIdPhysically(Long paperId);

    /** 物理删除：绕过 @TableLogic，直接 DELETE FROM */
    @Delete("DELETE FROM exam_paper_question WHERE question_id = #{questionId}")
    int deleteByQuestionIdPhysically(Long questionId);
}
