package com.exam.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户实体类，对应 exam_user 表
 */
@Data
@TableName("exam_user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 用户名（登录账号） */
    private String username;

    /** 密码（BCrypt加密），序列化时忽略 */
    @JsonIgnore
    private String password;

    /** 真实姓名 */
    private String realName;

    /** 角色：teacher=教师, student=学生 */
    private String role;

    /** 邮箱 */
    private String email;

    /** 手机号 */
    private String phone;

    /** 创建时间 */
    private LocalDateTime createTime;

    /** 更新时间 */
    private LocalDateTime updateTime;

    /** 逻辑删除：0=未删除, 1=已删除 */
    @TableLogic
    private Integer deleted;
}
