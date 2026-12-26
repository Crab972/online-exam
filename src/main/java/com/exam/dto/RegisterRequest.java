package com.exam.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 注册请求 DTO
 */
@Data
public class RegisterRequest {

    /** 用户名（登录账号） */
    @NotBlank(message = "用户名不能为空")
    private String username;

    /** 密码 */
    @NotBlank(message = "密码不能为空")
    private String password;

    /** 真实姓名（可选） */
    private String realName;

    /** 角色：teacher=教师, student=学生 */
    @NotBlank(message = "角色不能为空")
    @Pattern(regexp = "teacher|student", message = "角色必须为 teacher 或 student")
    private String role;

    /** 邮箱 */
    @Email(message = "邮箱格式不正确")
    private String email;

    /** 手机号 */
    private String phone;
}
