package com.exam.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.exam.common.Result;
import com.exam.entity.*;
import com.exam.mapper.*;
import com.exam.security.SecurityUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 统计控制器
 * 处理统计概览、成绩分布等请求，教师和学生均可用
 */
@RestController
@RequestMapping("/api/stats")
public class StatsController {

    @Autowired
    private ExamRecordMapper examRecordMapper;

    @Autowired
    private ExamAnswerMapper examAnswerMapper;

    @Autowired
    private PaperMapper paperMapper;

    @Autowired
    private QuestionMapper questionMapper;

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private ExamAdviceMapper examAdviceMapper;

    /**
     * 统计概览
     * 教师：查看全部数据；学生：仅查看自己的数据
     */
    @GetMapping("/overview")
    public Result<Map<String, Object>> getOverview() {
        try {
            User currentUser = SecurityUtils.getCurrentUser();
            if (currentUser == null) {
                return Result.error("未登录");
            }
            String role = currentUser.getRole();
            Long userId = currentUser.getId();
            boolean isStudent = "STUDENT".equalsIgnoreCase(role);

            Map<String, Object> overview = new LinkedHashMap<>();

            // 总题目数
            Long questionCount = questionMapper.selectCount(null);
            overview.put("questionCount", questionCount);

            // 已发布试卷数
            Long paperCount = paperMapper.selectCount(
                    new LambdaQueryWrapper<Paper>().eq(Paper::getStatus, "published"));
            overview.put("paperCount", paperCount);

            // 已提交的考试记录（教师看全部，学生看自己）
            LambdaQueryWrapper<ExamRecord> recordWrapper = new LambdaQueryWrapper<ExamRecord>()
                    .eq(ExamRecord::getStatus, "submitted");
            if (isStudent) {
                recordWrapper.eq(ExamRecord::getUserId, userId);
            }
            List<ExamRecord> records = examRecordMapper.selectList(recordWrapper);

            // 考试次数
            long examCount = records.size();
            overview.put("examCount", examCount);

            // 平均分
            double avgScore = records.stream()
                    .mapToInt(r -> r.getTotalScore() != null ? r.getTotalScore() : 0)
                    .average()
                    .orElse(0.0);
            overview.put("avgScore", Math.round(avgScore * 10.0) / 10.0);

            // 分数分布
            Map<String, Long> scoreDistribution = new LinkedHashMap<>();
            scoreDistribution.put("0-59", records.stream().filter(r -> getScore(r) < 60).count());
            scoreDistribution.put("60-69", records.stream().filter(r -> getScore(r) >= 60 && getScore(r) < 70).count());
            scoreDistribution.put("70-79", records.stream().filter(r -> getScore(r) >= 70 && getScore(r) < 80).count());
            scoreDistribution.put("80-89", records.stream().filter(r -> getScore(r) >= 80 && getScore(r) < 90).count());
            scoreDistribution.put("90-100", records.stream().filter(r -> getScore(r) >= 90).count());
            overview.put("scoreDistribution", scoreDistribution);

            // 各试卷统计（所有已发布试卷）
            List<Paper> publishedPapers = paperMapper.selectList(
                    new LambdaQueryWrapper<Paper>().eq(Paper::getStatus, "published"));

            List<Map<String, Object>> papers = new ArrayList<>();
            for (Paper paper : publishedPapers) {
                LambdaQueryWrapper<ExamRecord> paperRecordWrapper = new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getPaperId, paper.getId())
                        .eq(ExamRecord::getStatus, "submitted");
                if (isStudent) {
                    paperRecordWrapper.eq(ExamRecord::getUserId, userId);
                }
                List<ExamRecord> paperRecords = examRecordMapper.selectList(paperRecordWrapper);

                double paperAvg = paperRecords.stream()
                        .mapToInt(r -> r.getTotalScore() != null ? r.getTotalScore() : 0)
                        .average()
                        .orElse(0.0);

                Map<String, Object> paperStats = new LinkedHashMap<>();
                paperStats.put("id", paper.getId());
                paperStats.put("title", paper.getTitle());
                paperStats.put("examCount", paperRecords.size());
                paperStats.put("avgScore", Math.round(paperAvg * 10.0) / 10.0);
                papers.add(paperStats);
            }
            overview.put("papers", papers);

            return Result.success(overview);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 成绩明细列表（按提交时间倒序）
     * paperId 为空则返回全部试卷记录，非空则按试卷筛选
     * 学生自动过滤本人，教师查看全部
     */
    @GetMapping("/records")
    public Result<List<Map<String, Object>>> getRecords(@RequestParam(required = false) Long paperId) {
        try {
            String role = SecurityUtils.getCurrentUserRole();
            Long userId = SecurityUtils.getCurrentUserId();
            boolean isStudent = "STUDENT".equalsIgnoreCase(role);

            LambdaQueryWrapper<ExamRecord> wrapper = new LambdaQueryWrapper<ExamRecord>()
                    .eq(ExamRecord::getStatus, "submitted")
                    .orderByDesc(ExamRecord::getSubmitTime);
            if (paperId != null) {
                wrapper.eq(ExamRecord::getPaperId, paperId);
            }
            if (isStudent) {
                wrapper.eq(ExamRecord::getUserId, userId);
            }
            List<ExamRecord> records = examRecordMapper.selectList(wrapper);

            Map<Long, Paper> paperMap = paperMapper.selectList(null).stream()
                    .collect(Collectors.toMap(Paper::getId, p -> p));

            List<Map<String, Object>> result = new ArrayList<>();
            for (ExamRecord record : records) {
                User user = userMapper.selectById(record.getUserId());
                Paper paper = paperMap.get(record.getPaperId());

                // 跳过已删除试卷的考试记录
                if (paper == null) {
                    continue;
                }

                List<ExamAnswer> answers = examAnswerMapper.selectList(
                        new LambdaQueryWrapper<ExamAnswer>()
                                .eq(ExamAnswer::getRecordId, record.getId()));
                long correctCount = answers.stream()
                        .filter(a -> a.getIsCorrect() != null && a.getIsCorrect() == 1).count();

                long durationSeconds = 0;
                if (record.getStartTime() != null && record.getSubmitTime() != null) {
                    durationSeconds = Duration.between(record.getStartTime(), record.getSubmitTime()).getSeconds();
                }
                String durationText;
                if (durationSeconds < 60) {
                    durationText = durationSeconds + " 秒";
                } else {
                    long min = durationSeconds / 60;
                    long sec = durationSeconds % 60;
                    durationText = min + " 分" + (sec > 0 ? " " + sec + " 秒" : "");
                }

                Map<String, Object> item = new LinkedHashMap<>();
                item.put("userName", user != null ? user.getRealName() : "未知");
                item.put("paperTitle", paper != null ? paper.getTitle() : "未知试卷");
                item.put("totalScore", record.getTotalScore());
                item.put("correctCount", correctCount);
                item.put("totalQuestions", answers.size());
                item.put("durationMinutes", durationText);
                item.put("id", record.getId());
                item.put("submitTime", record.getSubmitTime() != null ? record.getSubmitTime().toString() : null);
                result.add(item);
            }

            return Result.success(result);
        } catch (Exception e) {
            return Result.error(e.getMessage());
        }
    }

    /**
     * 删除考试记录（级联删除答题明细和AI建议）
     * 仅教师可操作，学生无权删除任何记录
     */
    @DeleteMapping("/records/{recordId}")
    @Transactional
    public Result<?> deleteRecord(@PathVariable Long recordId) {
        try {
            ExamRecord record = examRecordMapper.selectById(recordId);
            if (record == null) {
                return Result.error("考试记录不存在");
            }

            String role = SecurityUtils.getCurrentUserRole();
            if (!"TEACHER".equalsIgnoreCase(role)) {
                return Result.error("无权删除成绩记录，仅教师可操作");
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

    private int getScore(ExamRecord r) {
        return r.getTotalScore() != null ? r.getTotalScore() : 0;
    }
}
