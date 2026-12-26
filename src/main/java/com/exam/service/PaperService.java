package com.exam.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.exam.dto.PaperCreateRequest;
import com.exam.dto.RandomPaperRequest;
import com.exam.entity.Paper;

import java.util.List;

/**
 * 试卷服务接口
 */
public interface PaperService extends IService<Paper> {

    /**
     * 创建试卷（含题目关联）
     *
     * @param request 试卷创建请求
     * @param userId  创建者ID（教师）
     * @return 创建的试卷
     */
    Paper createPaper(PaperCreateRequest request, Long userId);

    /**
     * 更新试卷状态（发布/取消发布）
     *
     * @param paperId 试卷ID
     * @param status 目标状态：published / draft
     */
    void updateStatus(Long paperId, String status);

    /**
     * 查询试卷列表
     *
     * @param status 试卷状态（可选：draft / published）
     * @return 试卷列表
     */
    List<Paper> listPapers(String status);

    /**
     * 获取试卷详情（含关联题目列表）
     *
     * @param paperId 试卷ID
     * @return 试卷详情（含题目信息）
     */
    Paper getPaperDetail(Long paperId);

    /**
     * 学生端试卷列表（仅已发布，含考试状态）
     *
     * @param userId 学生ID
     * @param filter 筛选条件：all / taken / untaken
     * @return 试卷列表（含 hasTaken / examScore / examRecordId）
     */
    List<Paper> listPapersForStudent(Long userId, String filter);

    /**
     * 删除试卷（教师权限，逻辑删除）
     *
     * @param paperId 试卷ID
     */
    void deletePaper(Long paperId);

    /**
     * 重新发布试卷：清除该试卷下所有考试记录和答案，
     * 使试卷状态保持 published，学生可重新参加
     *
     * @param paperId 试卷ID
     */
    void republishPaper(Long paperId);

    /**
     * 随机组卷：从题库中随机选取题目自动生成试卷
     *
     * @param request 随机组卷请求
     * @param userId  创建者ID（教师）
     * @return 创建的试卷
     */
    Paper createRandomPaper(RandomPaperRequest request, Long userId);
}
