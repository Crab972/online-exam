package com.exam.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.exam.common.Result;
import com.exam.entity.*;
import com.exam.mapper.*;
import com.exam.security.SecurityUtils;
import com.exam.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 教师管理控制器
 * 处理学生管理、试卷指派等教师专属功能
 */
@RestController
@RequestMapping("/api/teacher")
@PreAuthorize("hasRole('TEACHER')")
public class TeacherController {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private UserService userService;

    @Autowired
    private PaperMapper paperMapper;

    @Autowired
    private ExamRecordMapper examRecordMapper;

    @Autowired
    private ExamAnswerMapper examAnswerMapper;

    @Autowired
    private PaperQuestionMapper paperQuestionMapper;

    @Autowired
    private ExamAdviceMapper examAdviceMapper;

    /**
     * 获取学生列表（含最近考试时间）
     */
    @GetMapping("/students")
    public Result<List<Map<String, Object>>> getStudents() {
        try {
            List<User> students = userMapper.selectList(
                    new LambdaQueryWrapper<User>()
                            .eq(User::getRole, "student"));

            List<Map<String, Object>> result = new ArrayList<>();
            for (User student : students) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", student.getId());
                item.put("username", student.getUsername());
                item.put("realName", student.getRealName());
                item.put("email", student.getEmail());
                item.put("phone", student.getPhone());

                // 查询最近一次考试时间
                ExamRecord latestRecord = examRecordMapper.selectOne(
                        new LambdaQueryWrapper<ExamRecord>()
                                .eq(ExamRecord::getUserId, student.getId())
                                .eq(ExamRecord::getStatus, "submitted")
                                .orderByDesc(ExamRecord::getSubmitTime)
                                .last("LIMIT 1"));
                item.put("lastExamTime", latestRecord != null ? latestRecord.getSubmitTime() : null);

                // 统计考试次数
                Long examCount = examRecordMapper.selectCount(
                        new LambdaQueryWrapper<ExamRecord>()
                                .eq(ExamRecord::getUserId, student.getId())
                                .eq(ExamRecord::getStatus, "submitted"));
                item.put("examCount", examCount);

                result.add(item);
            }
            return Result.success(result);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 教师指派试卷给学生
     * 接收 paperId 和 studentId，创建一条考试记录（assigned=1）
     */
    @PostMapping("/assign")
    public Result<Map<String, Object>> assignPaper(@RequestBody Map<String, Long> body) {
        try {
            Long paperId = body.get("paperId");
            Long studentId = body.get("studentId");

            if (paperId == null || studentId == null) {
                return Result.error("试卷ID和学生ID不能为空");
            }

            // 验证试卷存在且已发布
            Paper paper = paperMapper.selectById(paperId);
            if (paper == null) {
                return Result.error("试卷不存在");
            }
            if (!"published".equals(paper.getStatus())) {
                return Result.error("只能指派已发布的试卷");
            }

            // 验证学生存在
            User student = userMapper.selectById(studentId);
            if (student == null || !"student".equals(student.getRole())) {
                return Result.error("学生不存在");
            }

            // 检查该学生是否已有进行中的该试卷记录
            ExamRecord inProgress = examRecordMapper.selectOne(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getPaperId, paperId)
                            .eq(ExamRecord::getUserId, studentId)
                            .eq(ExamRecord::getStatus, "in_progress"));
            if (inProgress != null) {
                return Result.error("该学生已有进行中的此试卷考试记录，请等待其提交后再指派");
            }

            // 创建考试记录（assigned=1）
            ExamRecord record = new ExamRecord();
            record.setUserId(studentId);
            record.setPaperId(paperId);
            record.setStartTime(LocalDateTime.now());
            if (paper.getDuration() != null && paper.getDuration() > 0) {
                record.setEndTime(LocalDateTime.now().plusMinutes(paper.getDuration()));
            }
            record.setStatus("in_progress");
            record.setAssigned(1);
            examRecordMapper.insert(record);

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("recordId", record.getId());
            result.put("paperTitle", paper.getTitle());
            result.put("studentName", student.getRealName());
            result.put("assigned", true);
            return Result.success(result);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 获取已发布试卷列表（供指派时选择）
     */
    @GetMapping("/papers")
    public Result<List<Map<String, Object>>> getPublishedPapers() {
        try {
            List<Paper> papers = paperMapper.selectList(
                    new LambdaQueryWrapper<Paper>()
                            .eq(Paper::getStatus, "published")
                            .orderByDesc(Paper::getCreateTime));

            List<Map<String, Object>> result = new ArrayList<>();
            for (Paper paper : papers) {
                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", paper.getId());
                item.put("title", paper.getTitle());
                item.put("totalScore", paper.getTotalScore());
                item.put("duration", paper.getDuration());
                result.add(item);
            }
            return Result.success(result);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 获取指定学生的考试记录（含试卷名称、得分、正确率等）
     */
    @GetMapping("/student/{id}/records")
    public Result<List<Map<String, Object>>> getStudentRecords(@PathVariable Long id) {
        try {
            // 验证学生存在
            User student = userMapper.selectById(id);
            if (student == null || !"student".equals(student.getRole())) {
                return Result.error("学生不存在");
            }

            // 查询该学生所有已提交的考试记录
            List<ExamRecord> records = examRecordMapper.selectList(
                    new LambdaQueryWrapper<ExamRecord>()
                            .eq(ExamRecord::getUserId, id)
                            .eq(ExamRecord::getStatus, "submitted")
                            .orderByDesc(ExamRecord::getSubmitTime));

            // 批量查询试卷信息（空列表直接返回空 Map，避免 MyBatis-Plus WHERE id IN () 错误）
            Map<Long, Paper> paperMap;
            if (records.isEmpty()) {
                paperMap = Collections.emptyMap();
            } else {
                Set<Long> paperIds = records.stream()
                        .map(ExamRecord::getPaperId)
                        .collect(java.util.stream.Collectors.toSet());
                List<Paper> papers = paperMapper.selectBatchIds(paperIds);
                paperMap = papers.stream()
                        .collect(java.util.stream.Collectors.toMap(Paper::getId, p -> p));
            }

            // 组装结果
            List<Map<String, Object>> result = new ArrayList<>();
            for (ExamRecord record : records) {
                Paper paper = paperMap.get(record.getPaperId());
                int totalScore = paper != null && paper.getTotalScore() != null ? paper.getTotalScore() : 100;
                int score = record.getTotalScore() != null ? record.getTotalScore() : 0;
                int correctRate = totalScore > 0 ? (int) Math.round(score * 100.0 / totalScore) : 0;

                Map<String, Object> item = new LinkedHashMap<>();
                item.put("id", record.getId());
                item.put("paperId", record.getPaperId());
                item.put("paperTitle", paper != null ? paper.getTitle() : "未知试卷");
                item.put("paperTotalScore", totalScore);
                item.put("score", score);
                item.put("correctRate", correctRate);
                item.put("submitTime", record.getSubmitTime());
                item.put("status", record.getStatus());
                result.add(item);
            }
            return Result.success(result);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 删除单个考试记录（级联删除答题明细和AI建议）
     */
    @DeleteMapping("/student/records/{recordId}")
    @Transactional
    public Result<?> deleteStudentRecord(@PathVariable Long recordId) {
        try {
            ExamRecord record = examRecordMapper.selectById(recordId);
            if (record == null) {
                return Result.error("考试记录不存在");
            }

            // 1. 删除 AI 学习建议
            examAdviceMapper.delete(
                    new LambdaQueryWrapper<ExamAdvice>()
                            .eq(ExamAdvice::getRecordId, recordId));

            // 2. 删除答题明细
            examAnswerMapper.delete(
                    new LambdaQueryWrapper<ExamAnswer>()
                            .eq(ExamAnswer::getRecordId, recordId));

            // 3. 删除考试记录
            examRecordMapper.deleteById(recordId);

            return Result.success("成绩记录已删除");
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 删除学生（级联清理考试记录、答案、AI 建议、聊天历史）
     */
    @PreAuthorize("hasRole('TEACHER')")
    @DeleteMapping("/students/{id}")
    public Result<?> deleteStudent(@PathVariable Long id) {
        try {
            User student = userMapper.selectById(id);
            if (student == null || !"student".equals(student.getRole())) {
                return Result.error("学生不存在");
            }
            userService.deleteUser(id);
            return Result.success("学生及相关数据已删除");
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }
}
