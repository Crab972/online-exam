package com.exam.config;

import com.exam.common.Result;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * 全局异常处理器
 * 统一处理 Spring Security 异常，防止 SSE 流式响应场景下
 * ExceptionTranslationFilter 尝试修改已提交的响应导致 "response already committed" 错误
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    /**
     * 处理访问拒绝异常（403）
     */
    @ExceptionHandler(AccessDeniedException.class)
    public Result<?> handleAccessDenied(HttpServletResponse response, AccessDeniedException e) {
        if (response.isCommitted()) {
            log.warn("响应已提交，无法处理 AccessDeniedException: {}", e.getMessage());
            return null;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        return Result.error(403, "无权限访问");
    }

    /**
     * 处理认证异常（401）
     */
    @ExceptionHandler(AuthenticationException.class)
    public Result<?> handleAuthentication(HttpServletResponse response, AuthenticationException e) {
        if (response.isCommitted()) {
            log.warn("响应已提交，无法处理 AuthenticationException: {}", e.getMessage());
            return null;
        }
        response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
        return Result.error(401, "未登录或登录已过期");
    }

    /**
     * 兜底异常处理（500）
     */
    @ExceptionHandler(Exception.class)
    public Result<?> handleException(HttpServletResponse response, Exception e) {
        if (response.isCommitted()) {
            log.warn("响应已提交，无法处理 Exception: {}", e.getMessage());
            return null;
        }
        log.error("未捕获的异常", e);
        response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
        return Result.error("服务器内部错误：" + e.getMessage());
    }
}
