package com.exam.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.exam.dto.LoginRequest;
import com.exam.dto.RegisterRequest;
import com.exam.entity.*;
import com.exam.mapper.*;
import com.exam.security.JwtUtils;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 用户服务实现类
 */
@Service
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {

    private final PasswordEncoder passwordEncoder;
    private final JwtUtils jwtUtils;
    private final AuthenticationManager authenticationManager;
    private final ExamRecordMapper examRecordMapper;
    private final ExamAnswerMapper examAnswerMapper;
    private final ExamAdviceMapper examAdviceMapper;
    private final AiChatHistoryMapper aiChatHistoryMapper;

    public UserServiceImpl(PasswordEncoder passwordEncoder,
                           JwtUtils jwtUtils,
                           AuthenticationManager authenticationManager,
                           ExamRecordMapper examRecordMapper,
                           ExamAnswerMapper examAnswerMapper,
                           ExamAdviceMapper examAdviceMapper,
                           AiChatHistoryMapper aiChatHistoryMapper) {
        this.passwordEncoder = passwordEncoder;
        this.jwtUtils = jwtUtils;
        this.authenticationManager = authenticationManager;
        this.examRecordMapper = examRecordMapper;
        this.examAnswerMapper = examAnswerMapper;
        this.examAdviceMapper = examAdviceMapper;
        this.aiChatHistoryMapper = aiChatHistoryMapper;
    }

    @Override
    public User register(RegisterRequest request) {
        // 检查用户名是否已存在
        Long count = baseMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getUsername, request.getUsername()));
        if (count > 0) {
            throw new RuntimeException("用户名已存在");
        }

        // 构建用户对象
        User user = new User();
        user.setUsername(request.getUsername());
        user.setPassword(passwordEncoder.encode(request.getPassword()));
        user.setRealName(request.getRealName());
        user.setRole(request.getRole());
        user.setEmail(request.getEmail());
        user.setPhone(request.getPhone());

        save(user);
        // 不返回密码
        user.setPassword(null);
        return user;
    }

    @Override
    public String login(LoginRequest request) {
        // 使用 Spring Security 进行认证
        Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(
                        request.getUsername(), request.getPassword()));

        // 将认证结果写入 SecurityContext，供 getCurrentUser() 读取
        SecurityContextHolder.getContext().setAuthentication(authentication);

        // 认证通过后查询用户信息生成 JWT
        User user = getOne(new LambdaQueryWrapper<User>()
                .eq(User::getUsername, request.getUsername()));
        if (user == null) {
            throw new RuntimeException("用户不存在");
        }

        return jwtUtils.generateToken(user.getUsername(), user.getRole(), user.getId());
    }

    @Override
    public User getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new RuntimeException("用户未登录");
        }

        String username = authentication.getName();
        User user = getOne(new LambdaQueryWrapper<User>().eq(User::getUsername, username));
        if (user == null) {
            throw new RuntimeException("用户不存在");
        }
        user.setPassword(null);
        return user;
    }

    @Override
    @Transactional
    public void deleteUser(Long userId) {
        // 1. 查询该用户所有考试记录
        List<ExamRecord> records = examRecordMapper.selectList(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getUserId, userId));
        if (!records.isEmpty()) {
            List<Long> recordIds = records.stream().map(ExamRecord::getId).toList();
            // 1a. 删除 AI 学习建议
            examAdviceMapper.delete(
                    new LambdaQueryWrapper<ExamAdvice>()
                            .in(ExamAdvice::getRecordId, recordIds));
            // 1b. 删除答题明细
            examAnswerMapper.delete(
                    new LambdaQueryWrapper<ExamAnswer>()
                            .in(ExamAnswer::getRecordId, recordIds));
        }
        // 1c. 删除考试记录
        examRecordMapper.delete(
                new LambdaQueryWrapper<ExamRecord>()
                        .eq(ExamRecord::getUserId, userId));

        // 2. 删除 AI 聊天历史
        aiChatHistoryMapper.delete(
                new LambdaQueryWrapper<AiChatHistory>()
                        .eq(AiChatHistory::getUserId, userId));

        // 3. 逻辑删除用户
        removeById(userId);
    }
}
