package com.exam.service;

import com.exam.dto.ExamStartResponse;
import com.exam.dto.ExamSubmitRequest;
import com.exam.entity.ExamRecord;

import java.util.List;
import java.util.Map;

/**
 * 考试服务接口
 */
public interface ExamService {

    /**
     * 开始考试
     *
     * @param paperId 试卷ID
     * @param userId  考生ID
     * @return 考试响应数据
     */
    ExamStartResponse startExam(Long paperId, Long userId);

    /**
     * 提交试卷并自动评分
     *
     * @param request 提交请求
     * @param userId  考生ID
     * @return 更新后的考试记录
     */
    ExamRecord submitExam(ExamSubmitRequest request, Long userId);

    /**
     * 获取考试结果（含正确/错误计数、逐题详情）
     *
     * @param recordId 考试记录ID
     * @return 结果数据
     */
    Map<String, Object> getExamResult(Long recordId);

    /**
     * 获取我的考试记录
     *
     * @param userId 考生ID
     * @return 考试记录列表（含 paperTitle）
     */
    List<Map<String, Object>> getMyRecords(Long userId);

    /**
     * 教师查看某试卷的所有考试记录
     *
     * @param paperId 试卷ID
     * @return 考试记录列表
     */
    List<ExamRecord> getPaperRecords(Long paperId);

    /**
     * 获取当前学生的错题集
     *
     * @param userId  学生ID
     * @param paperId 试卷ID（可为null，null表示全部）
     * @return 错题列表
     */
    List<Map<String, Object>> getWrongAnswers(Long userId, Long paperId);

    /**
     * 获取有错题的试卷列表
     *
     * @param userId 学生ID
     * @return 试卷列表（paperId + paperTitle）
     */
    List<Map<String, Object>> getWrongAnswerPapers(Long userId);
}
