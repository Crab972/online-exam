package com.exam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.exam.entity.Question;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

/**
 * 题目 Mapper 接口
 */
@Mapper
public interface QuestionMapper extends BaseMapper<Question> {

    /**
     * 物理删除题目（绕过 @TableLogic 逻辑删除）
     */
    @Delete("DELETE FROM exam_question WHERE id = #{id}")
    int deleteByIdPhysically(@Param("id") Long id);
}