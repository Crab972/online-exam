package com.exam.controller;

import com.exam.common.Result;
import com.exam.dto.PaperCreateRequest;
import com.exam.dto.RandomPaperRequest;
import com.exam.entity.Paper;
import com.exam.security.SecurityUtils;
import com.exam.service.PaperService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 试卷控制器
 * 处理试卷的创建、发布、查询等请求
 */
@RestController
@RequestMapping("/api/paper")
public class PaperController {

    @Autowired
    private PaperService paperService;

    /**
     * 创建试卷（教师权限）
     *
     * @param request 试卷创建请求
     * @return 创建结果
     */
    @PreAuthorize("hasRole('TEACHER')")
    @PostMapping("/create")
    public Result<Paper> createPaper(@Valid @RequestBody PaperCreateRequest request) {
        try {
            Long userId = SecurityUtils.getCurrentUserId();
            Paper paper = paperService.createPaper(request, userId);
            return Result.success(paper);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 发布/取消发布试卷（教师权限）
     *
     * @param id 试卷ID
     * @param status 目标状态：published / draft
     */
    @PreAuthorize("hasRole('TEACHER')")
    @PutMapping("/{id}/publish")
    public Result<String> publishPaper(@PathVariable Long id, @RequestParam(defaultValue = "published") String status) {
        try {
            paperService.updateStatus(id, status);
            return Result.success("published".equals(status) ? "试卷发布成功" : "已取消发布");
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 获取试卷列表
     *
     * @param status 试卷状态（可选）
     * @return 试卷列表
     */
    @GetMapping("/list")
    public Result<List<Paper>> listPapers(@RequestParam(required = false) String status) {
        List<Paper> papers = paperService.listPapers(status);
        return Result.success(papers);
    }

    /**
     * 获取试卷详情（含题目，学生端不返回答案）
     *
     * @param id 试卷ID
     * @return 试卷详情
     */
    @GetMapping("/{id}")
    public Result<Paper> getPaperDetail(@PathVariable Long id) {
        try {
            Paper paper = paperService.getPaperDetail(id);
            String role = SecurityUtils.getCurrentUserRole();
            // 学生不能预览题目，只有开始考试后才能看到
            if (!"TEACHER".equals(role)) {
                paper.setQuestions(null);
                paper.setQuestionScores(null);
            }
            return Result.success(paper);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 学生端试卷列表（仅已发布，含考试状态）
     *
     * @param filter 筛选条件：all / taken / untaken
     * @return 试卷列表
     */
    @GetMapping("/student-list")
    public Result<List<Paper>> listPapersForStudent(@RequestParam(defaultValue = "all") String filter) {
        Long userId = SecurityUtils.getCurrentUserId();
        List<Paper> papers = paperService.listPapersForStudent(userId, filter);
        return Result.success(papers);
    }

    /**
     * 删除试卷（教师权限）
     *
     * @param id 试卷ID
     * @return 删除结果
     */
    @PreAuthorize("hasRole('TEACHER')")
    @DeleteMapping("/{id}")
    public Result<String> deletePaper(@PathVariable Long id) {
        try {
            paperService.deletePaper(id);
            return Result.success("试卷删除成功");
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 重新发布试卷（教师权限）
     * 清除该试卷下所有考试记录和答案，保持已发布状态，学生可重新参加
     *
     * @param id 试卷ID
     * @return 操作结果
     */
    @PreAuthorize("hasRole('TEACHER')")
    @PostMapping("/{id}/republish")
    public Result<String> republishPaper(@PathVariable Long id) {
        try {
            paperService.republishPaper(id);
            return Result.success("试卷已重新发布，学生可重新参加考试");
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 随机组卷（教师权限）
     * 从题库中随机选取题目自动生成试卷
     *
     * @param request 随机组卷请求
     * @return 创建的试卷
     */
    @PreAuthorize("hasRole('TEACHER')")
    @PostMapping("/random")
    public Result<Paper> createRandomPaper(@Valid @RequestBody RandomPaperRequest request) {
        try {
            Long userId = SecurityUtils.getCurrentUserId();
            Paper paper = paperService.createRandomPaper(request, userId);
            return Result.success(paper);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }
}
