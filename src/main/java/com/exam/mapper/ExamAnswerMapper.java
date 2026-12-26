package com.exam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.exam.entity.ExamAnswer;
import org.apache.ibatis.annotations.Mapper;

/**
 * 答题明细 Mapper 接口
 */
@Mapper
public interface ExamAnswerMapper extends BaseMapper<ExamAnswer> {
}
