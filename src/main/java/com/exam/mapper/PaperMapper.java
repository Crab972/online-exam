package com.exam.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.exam.entity.Paper;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;

/**
 * 试卷 Mapper 接口
 */
@Mapper
public interface PaperMapper extends BaseMapper<Paper> {

    /** 物理删除：绕过 @TableLogic，直接 DELETE FROM */
    @Delete("DELETE FROM exam_paper WHERE id = #{id}")
    int deleteByIdPhysically(Long id);
}
