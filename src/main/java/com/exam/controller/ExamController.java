package com.exam.controller;

import com.exam.common.Result;
import com.exam.dto.ExamStartResponse;
import com.exam.dto.ExamSubmitRequest;
import com.exam.entity.ExamRecord;
import com.exam.security.SecurityUtils;
import com.exam.service.ExamService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 考试控制器
 * 处理考试开始、提交、查看结果等请求
 */
@RestController
@RequestMapping("/api/exam")
public class ExamController {

    @Autowired
    private ExamService examService;

    /**
     * 开始考试
     *
     * @param paperId 试卷ID
     * @return 考试记录
     */
    @PostMapping("/start/{paperId}")
    public Result<ExamStartResponse> startExam(@PathVariable Long paperId) {
        try {
            Long userId = SecurityUtils.getCurrentUserId();
            ExamStartResponse record = examService.startExam(paperId, userId);
            return Result.success(record);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 提交试卷
     *
     * @param request 提交请求
     * @return 考试记录（含得分）
     */
    @PostMapping("/submit")
    public Result<ExamRecord> submitExam(@Valid @RequestBody ExamSubmitRequest request) {
        try {
            Long userId = SecurityUtils.getCurrentUserId();
            ExamRecord record = examService.submitExam(request, userId);
            return Result.success(record);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 查看考试结果
     *
     * @param recordId 考试记录ID
     * @return 考试记录
     */
    @GetMapping("/result/{recordId}")
    public Result<Map<String, Object>> getExamResult(@PathVariable Long recordId) {
        try {
            Map<String, Object> record = examService.getExamResult(recordId);
            return Result.success(record);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 获取我的考试记录
     *
     * @return 考试记录列表（含 paperTitle）
     */
    @GetMapping("/my-records")
    public Result<List<Map<String, Object>>> getMyRecords() {
        try {
            Long userId = SecurityUtils.getCurrentUserId();
            List<Map<String, Object>> records = examService.getMyRecords(userId);
            return Result.success(records);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 教师查看某试卷的所有考试记录
     *
     * @param paperId 试卷ID
     * @return 考试记录列表
     */
    @PreAuthorize("hasRole('TEACHER')")
    @GetMapping("/paper/{paperId}/records")
    public Result<List<ExamRecord>> getPaperRecords(@PathVariable Long paperId) {
        try {
            List<ExamRecord> records = examService.getPaperRecords(paperId);
            return Result.success(records);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 获取当前学生的错题集
     *
     * @param paperId 试卷ID（可选，不传则返回全部）
     * @return 错题列表
     */
    @GetMapping("/wrong-answers")
    public Result<List<Map<String, Object>>> getWrongAnswers(@RequestParam(required = false) Long paperId) {
        Long userId = SecurityUtils.getCurrentUserId();
        List<Map<String, Object>> wrongAnswers = examService.getWrongAnswers(userId, paperId);
        return Result.success(wrongAnswers);
    }

    /**
     * 获取当前学生有错题的试卷列表
     *
     * @return 试卷列表（paperId + paperTitle）
     */
    @GetMapping("/wrong-answer-papers")
    public Result<List<Map<String, Object>>> getWrongAnswerPapers() {
        Long userId = SecurityUtils.getCurrentUserId();
        List<Map<String, Object>> papers = examService.getWrongAnswerPapers(userId);
        return Result.success(papers);
    }
}
