package com.exam.service;

import com.baomidou.mybatisplus.extension.service.IService;
import com.exam.dto.LoginRequest;
import com.exam.dto.RegisterRequest;
import com.exam.entity.User;

/**
 * 用户服务接口
 */
public interface UserService extends IService<User> {

    /**
     * 用户注册
     *
     * @param request 注册请求
     * @return 注册成功的用户信息
     */
    User register(RegisterRequest request);

    /**
     * 用户登录
     *
     * @param request 登录请求
     * @return JWT Token 字符串
     */
    String login(LoginRequest request);

    /**
     * 获取当前登录用户
     *
     * @return 当前用户信息
     */
    User getCurrentUser();

    /**
     * 删除用户（级联清理考试记录、答案、AI 建议、聊天历史）
     *
     * @param userId 用户ID
     */
    void deleteUser(Long userId);
}
