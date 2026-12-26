# 在线考试系统（Online Exam System）

基于 Spring Boot 3 + MyBatis-Plus + Thymeleaf 的全栈在线考试平台，支持题库管理、试卷组卷、在线考试、自动评分和 AI 智能学习建议。

---

## 技术栈

| 层级 | 技术 | 版本 |
|------|------|------|
| 后端框架 | Spring Boot | 3.x |
| ORM | MyBatis-Plus | 3.5+ |
| 安全框架 | Spring Security + JWT | — |
| 模板引擎 | Thymeleaf | — |
| 数据库 | MySQL | 8.0+ |
| AI 接口 | DeepSeek API | — |
| 构建工具 | Maven | — |
| 语言 | Java | 17+ |

---

## 项目结构

```
online-exam/
├── src/main/java/com/exam/
│   ├── common/              # 通用类（Result<T> 统一返回等）
│   ├── config/              # 配置类（Security、MyBatis-Plus、CORS）
│   ├── controller/          # 控制器（REST API + 页面路由）
│   ├── dto/                 # 数据传输对象
│   ├── entity/              # 数据库实体（MyBatis-Plus）
│   ├── mapper/              # 数据访问层（Mapper 接口）
│   ├── security/            # 安全组件（JWT 工具、过滤器）
│   └── service/             # 业务逻辑层（接口 + 实现）
├── src/main/resources/
│   ├── db/
│   │   ├── init.sql         # 建表脚本
│   │   └── data.sql         # 测试数据
│   ├── static/css/          # 样式文件
│   ├── static/js/           # JavaScript 脚本
│   ├── templates/           # Thymeleaf 页面模板
│   └── application.yml      # 应用配置
└── pom.xml                  # Maven 依赖
```

---

## 快速启动

### 1. 环境要求

- JDK 17+
- MySQL 8.0+
- Maven 3.6+

### 2. 数据库初始化

```sql
-- 创建数据库
CREATE DATABASE online_exam CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

-- 执行建表脚本
source src/main/resources/db/init.sql;

-- （可选）导入测试数据
source src/main/resources/db/data.sql;
```

### 3. 修改配置

`src/main/resources/application.yml` 中的敏感项均通过环境变量注入，默认值仅用于本地开发，请勿在仓库中填写真实密钥：

| 环境变量 | 说明 | 默认值 |
|----------|------|--------|
| `DB_USERNAME` | MySQL 用户名 | `root` |
| `DB_PASSWORD` | MySQL 密码 | `root` |
| `JWT_SECRET` | JWT 签名密钥 | 演示用字符串 |
| `AI_API_KEY` | SiliconFlow / DeepSeek API Key | `your-api-key` |

方式一：直接设置环境变量后启动（推荐）。

```bash
export AI_API_KEY=你的密钥        # Windows PowerShell: $env:AI_API_KEY="你的密钥"
mvn spring-boot:run
```

方式二：使用本地 profile。复制 `src/main/resources/application-local.yml.example` 为 `application-local.yml` 并填入自己的值，然后：

```bash
mvn spring-boot:run -Dspring-boot.run.profiles=local
```

`application-local.yml` 已被 `.gitignore` 忽略，不会被提交。

### 4. 启动应用

```bash
mvn spring-boot:run
```

或通过 IDE 运行 `OnlineExamApplication.java` 主类。

访问地址：`http://localhost:8080`

---

## 默认账号

| 角色 | 用户名 | 密码 | 说明 |
|------|--------|------|------|
| 教师 | teacher | 123456 | 题库管理、试卷创建与发布、成绩统计 |
| 学生 | student | 123456 | 参加考试、查看成绩、AI 学习建议 |

> 密码使用 BCrypt 加密存储。若直接执行 `init.sql` 建表而未导入 `data.sql`，请通过注册接口创建账号。

---

## 功能模块

### 用户模块
- 用户注册（教师/学生）
- JWT 登录认证
- 角色权限控制

### 题库管理（教师）
- 题目增删改查（单选/多选/判断）
- 按题型、难度、知识点筛选
- 分页查询

### 试卷管理（教师）
- 创建试卷（选择题库中题目）
- 发布/取消发布试卷
- 查看试卷详情

### 在线考试（学生）
- 选择已发布试卷开始考试
- 实时倒计时
- 单选题/多选题/判断题作答
- 交卷确认

### 自动评分
- 单选题：完全匹配判分
- 多选题：排序后匹配判分
- 判断题：精确匹配判分
- 自动生成考试记录

### 成绩统计（教师）
- 统计概览（题目总数、试卷数、考试人次、平均分）
- 按试卷查看成绩分布

### AI 智能助手
- AI 答疑（DeepSeek 大模型）
- 考试后生成个性化学习建议

---

## API 接口概览

### 认证认证（`/api/auth`）

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| POST | `/api/auth/register` | 用户注册 | 公开 |
| POST | `/api/auth/login` | 用户登录（返回 JWT） | 公开 |
| GET | `/api/auth/me` | 获取当前用户信息 | 登录 |

### 题目管理（`/api/question`）

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| POST | `/api/question/list` | 分页查询题目 | 登录 |
| POST | `/api/question/add` | 新增题目 | 教师 |
| PUT | `/api/question/{id}` | 更新题目 | 教师 |
| DELETE | `/api/question/{id}` | 删除题目 | 教师 |
| GET | `/api/question/{id}` | 获取题目详情 | 登录 |

### 试卷管理（`/api/paper`）

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| POST | `/api/paper/create` | 创建试卷 | 教师 |
| PUT | `/api/paper/{id}/publish` | 发布试卷 | 教师 |
| GET | `/api/paper/list` | 试卷列表 | 登录 |
| GET | `/api/paper/{id}` | 试卷详情 | 登录 |

### 考试（`/api/exam`）

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| POST | `/api/exam/start/{paperId}` | 开始考试 | 学生 |
| POST | `/api/exam/submit` | 提交试卷 | 学生 |
| GET | `/api/exam/result/{recordId}` | 查看考试结果 | 登录 |
| GET | `/api/exam/my-records` | 我的考试记录 | 学生 |
| GET | `/api/exam/paper/{paperId}/records` | 试卷所有记录 | 教师 |

### 统计（`/api/stats`）

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| GET | `/api/stats/overview` | 统计概览 | 教师 |
| GET | `/api/stats/paper/{paperId}` | 试卷成绩分布 | 教师 |

### AI 助手（`/api/ai`）

| 方法 | 路径 | 说明 | 权限 |
|------|------|------|------|
| POST | `/api/ai/chat` | AI 答疑 | 登录 |
| POST | `/api/ai/study-advice/{recordId}` | 生成学习建议 | 登录 |

---

## 页面路由

| 路径 | 页面 | 说明 |
|------|------|------|
| `/` | index.html | 首页/仪表盘 |
| `/auth/login` | auth/login.html | 登录页 |
| `/auth/register` | auth/register.html | 注册页 |
| `/question` | question/list.html | 题库管理 |
| `/paper` | paper/list.html | 试卷管理 |
| `/exam/take/{paperId}` | exam/take.html | 考试答题页 |
| `/exam/result/{recordId}` | exam/result.html | 考试结果页 |
| `/stats` | stats/index.html | 成绩统计 |
| `/ai` | ai/chat.html | AI 助手 |
