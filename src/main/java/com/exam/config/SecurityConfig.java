package com.exam.config;

import com.exam.security.JwtAuthenticationFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Map;

/**
 * Spring Security 安全配置类
 * 本项目采用前后端分离的 JWT 无状态认证，不使用 formLogin/httpBasic
 */
@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthenticationFilter;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public SecurityConfig(JwtAuthenticationFilter jwtAuthenticationFilter) {
        this.jwtAuthenticationFilter = jwtAuthenticationFilter;
    }

    /**
     * 安全过滤器链配置
     */
    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                // 禁用 CSRF（前后端分离，基于 Token 认证）
                .csrf(csrf -> csrf.disable())
                // 仅对 REQUEST 分发类型应用安全过滤（排除 ASYNC/FORWARD/ERROR 等）
                // 避免 SseEmitter 异步完成时 ExceptionTranslationFilter 向已提交响应写入错误
                .securityMatcher(request ->
                        request.getDispatcherType() == DispatcherType.REQUEST)
                // 无状态会话（不创建 HttpSession）
                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // 请求授权规则
                .authorizeHttpRequests(auth -> auth
                        // 认证接口放行
                        .requestMatchers("/api/auth/**").permitAll()
                        // 其余 API 需认证
                        .requestMatchers("/api/**").authenticated()
                        // 所有页面和静态资源放行（由前端 JS 控制路由权限）
                        .anyRequest().permitAll()
                )
                // 未认证/无权限访问 API 时返回 JSON，而非重定向
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            try {
                                if (!response.isCommitted()) {
                                    response.setStatus(HttpStatus.UNAUTHORIZED.value());
                                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                                    response.setCharacterEncoding("UTF-8");
                                    response.getWriter().write(
                                        objectMapper.writeValueAsString(Map.of(
                                            "code", 401, "message", "未认证，请先登录",
                                            "data", null)));
                                }
                            } catch (Exception ignored) {
                                // 响应已提交或写入失败，静默处理
                            }
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            try {
                                if (!response.isCommitted()) {
                                    response.setStatus(HttpStatus.FORBIDDEN.value());
                                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                                    response.setCharacterEncoding("UTF-8");
                                    response.getWriter().write(
                                        objectMapper.writeValueAsString(Map.of(
                                            "code", 403, "message", "无权限访问",
                                            "data", null)));
                                }
                            } catch (Exception ignored) {
                                // 响应已提交或写入失败，静默处理
                            }
                        })
                )
                // 在 UsernamePasswordAuthenticationFilter 之前添加 JWT 过滤器
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    /**
     * 密码编码器（BCrypt）
     */
    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    /**
     * 认证管理器 Bean
     */
    @Bean
    public AuthenticationManager authenticationManager(
            AuthenticationConfiguration authenticationConfiguration) throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }
}
