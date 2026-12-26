package com.exam.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.exam.common.Result;
import com.exam.dto.QuestionQueryRequest;
import com.exam.entity.Question;
import com.exam.service.QuestionService;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * 题目控制器
 * 处理题目的增删改查请求
 */
@RestController
@RequestMapping("/api/question")
public class QuestionController {

    @Autowired
    private QuestionService questionService;

    /**
     * 分页查询题目列表（支持筛选）
     *
     * @param request 查询条件
     * @return 分页结果
     */
    @PostMapping("/list")
    public Result<IPage<Question>> listQuestions(@Valid @RequestBody QuestionQueryRequest request) {
        IPage<Question> page = questionService.queryQuestions(request);
        return Result.success(page);
    }

    /**
     * GET 分页查询题目列表（适配前端 GET 请求）
     */
    @GetMapping("/list")
    public Result<IPage<Question>> listQuestionsGet(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String difficulty,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "1") Integer page,
            @RequestParam(defaultValue = "10") Integer size) {
        QuestionQueryRequest request = new QuestionQueryRequest();
        request.setType(type);
        request.setDifficulty(difficulty);
        request.setKeyword(keyword);
        request.setPage(page);
        request.setSize(size);
        IPage<Question> result = questionService.queryQuestions(request);
        return Result.success(result);
    }

    /**
     * 新增题目（教师权限）
     *
     * @param question 题目信息
     * @return 新增结果
     */
    @PreAuthorize("hasRole('TEACHER')")
    @PostMapping("/add")
    public Result<String> addQuestion(@Valid @RequestBody Question question) {
        if (question.getContent() == null || question.getContent().isEmpty()) {
            return Result.error("题干内容不能为空！");
        }
        boolean save = questionService.save(question);
        return save ? Result.success("新增题目成功") : Result.error("新增失败");
    }

    /**
     * 更新题目（教师权限）
     *
     * @param id       题目ID
     * @param question 题目信息
     * @return 更新结果
     */
    @PreAuthorize("hasRole('TEACHER')")
    @PutMapping("/{id}")
    public Result<String> updateQuestion(@PathVariable Long id, @Valid @RequestBody Question question) {
        question.setId(id);
        boolean update = questionService.updateById(question);
        return update ? Result.success("更新题目成功") : Result.error("更新失败");
    }

    /**
     * 删除题目（教师权限，逻辑删除）
     *
     * @param id 题目ID
     * @return 删除结果
     */
    @PreAuthorize("hasRole('TEACHER')")
    @DeleteMapping("/{id}")
    public Result<String> deleteQuestion(@PathVariable Long id) {
        boolean remove = questionService.removeQuestionById(id);
        return remove ? Result.success("删除题目成功（已同步清理关联数据）") : Result.error("删除失败");
    }

    /**
     * 获取题目详情
     *
     * @param id 题目ID
     * @return 题目详情
     */
    @GetMapping("/{id}")
    public Result<Question> getQuestionDetail(@PathVariable Long id) {
        Question question = questionService.getById(id);
        if (question == null) {
            return Result.error("题目不存在");
        }
        return Result.success(question);
    }
}
