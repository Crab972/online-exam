package com.exam.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

/**
 * 页面路由控制器
 * 负责 Thymeleaf 模板页面跳转，非 REST API
 *
 * @author ExamHub
 */
@Controller
public class PageController {

    /**
     * 首页 - 仪表盘
     */
    @GetMapping("/")
    public String index() {
        return "index";
    }

    /**
     * 登录页
     */
    @GetMapping("/auth/login")
    public String login() {
        return "auth/login";
    }

    /**
     * 注册页
     */
    @GetMapping("/auth/register")
    public String register() {
        return "auth/register";
    }

    /**
     * 题库管理页
     */
    @GetMapping("/question")
    public String question() {
        return "question/list";
    }

    /**
     * 试卷管理页
     */
    @GetMapping("/paper")
    public String paper() {
        return "paper/list";
    }

    /**
     * 考试页面
     *
     * @param paperId 试卷 ID
     * @param model   传递 paperId 到模板
     */
    @GetMapping("/exam/take/{paperId}")
    public String takeExam(@PathVariable Long paperId, Model model) {
        model.addAttribute("paperId", paperId);
        return "exam/take";
    }

    /**
     * 考试结果页
     *
     * @param recordId 考试记录 ID
     * @param model    传递 recordId 到模板
     */
    @GetMapping("/exam/result/{recordId}")
    public String examResult(@PathVariable Long recordId, Model model) {
        model.addAttribute("recordId", recordId);
        return "exam/result";
    }

    /**
     * 统计页
     */
    @GetMapping("/stats")
    public String stats() {
        return "stats/index";
    }

    /**
     * AI 助手页
     */
    @GetMapping("/ai")
    public String ai() {
        return "ai/chat";
    }

    /**
     * 错题集页
     */
    @GetMapping("/wrong-answers")
    public String wrongAnswers() {
        return "wrong-answers";
    }

    /**
     * 学生管理页（教师专属）
     */
    @GetMapping("/teacher/students")
    public String teacherStudents() {
        return "teacher/students";
    }
}
