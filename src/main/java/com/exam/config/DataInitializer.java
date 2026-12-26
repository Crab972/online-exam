package com.exam.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.exam.entity.Paper;
import com.exam.entity.PaperQuestion;
import com.exam.entity.Question;
import com.exam.entity.User;
import com.exam.mapper.PaperMapper;
import com.exam.mapper.PaperQuestionMapper;
import com.exam.mapper.QuestionMapper;
import com.exam.mapper.UserMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 数据初始化组件
 * 启动时检查，若用户表为空则插入初始测试数据
 */
@Component
public class DataInitializer {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private QuestionMapper questionMapper;

    @Autowired
    private PaperMapper paperMapper;

    @Autowired
    private PaperQuestionMapper paperQuestionMapper;

    @PostConstruct
    public void init() {
        // 检查用户表是否已有数据
        Long userCount = userMapper.selectCount(null);
        if (userCount != null && userCount > 0) {
            return; // 已有数据，跳过初始化
        }

        // 额外检查：PaperQuestion 表是否已有数据，防止重复插入
        Long pqCount = paperQuestionMapper.selectCount(null);
        if (pqCount != null && pqCount > 0) {
            return;
        }

        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        String teacherPwd = encoder.encode("123456");
        String studentPwd = encoder.encode("123456");

        // 1. 插入用户
        User teacher = new User();
        teacher.setUsername("teacher");
        teacher.setPassword(teacherPwd);
        teacher.setRealName("张老师");
        teacher.setRole("teacher");
        teacher.setEmail("teacher@exam.com");
        teacher.setPhone("13800000001");
        teacher.setCreateTime(LocalDateTime.now());
        teacher.setUpdateTime(LocalDateTime.now());
        teacher.setDeleted(0);
        userMapper.insert(teacher);

        User student = new User();
        student.setUsername("student");
        student.setPassword(studentPwd);
        student.setRealName("李同学");
        student.setRole("student");
        student.setEmail("student@exam.com");
        student.setPhone("13800000002");
        student.setCreateTime(LocalDateTime.now());
        student.setUpdateTime(LocalDateTime.now());
        student.setDeleted(0);
        userMapper.insert(student);

        // 2. 插入题目（18道）
        List<Question> questions = new ArrayList<>();
        // 单选题（10道）
        questions.add(makeQuestion("Java中String类是否可被继承？", "single",
                "[\"A. 可以\", \"B. 不可以\"]", "B",
                "String类使用final修饰，因此无法被继承。final关键字修饰的类不可派生子类。", "easy", "Java基础", teacher.getId()));
        questions.add(makeQuestion("Java中哪个关键字用于实现接口？", "single",
                "[\"A. extends\", \"B. implements\", \"C. abstract\", \"D. static\"]", "B",
                "implements关键字用于类实现接口，extends用于继承父类。", "easy", "Java基础", teacher.getId()));
        questions.add(makeQuestion("以下哪个不是Java的基本数据类型？", "single",
                "[\"A. int\", \"B. String\", \"C. boolean\", \"D. char\"]", "B",
                "Java基本数据类型包括：byte、short、int、long、float、double、char、boolean。String是引用类型。", "easy", "Java基础", teacher.getId()));
        questions.add(makeQuestion("Spring Boot的默认内嵌服务器端口是？", "single",
                "[\"A. 80\", \"B. 443\", \"C. 8080\", \"D. 3306\"]", "C",
                "Spring Boot默认使用Tomcat作为内嵌服务器，默认端口为8080。", "easy", "Spring框架", teacher.getId()));
        questions.add(makeQuestion("MySQL中InnoDB存储引擎支持的核心特性是？", "single",
                "[\"A. 全文索引（5.6前）\", \"B. 事务（ACID）\", \"C. 哈希索引\", \"D. 地理空间索引\"]", "B",
                "InnoDB是MySQL默认存储引擎，支持事务（ACID）、行级锁和外键约束。", "medium", "数据库", teacher.getId()));
        questions.add(makeQuestion("MyBatis中能防止SQL注入的参数占位符是？", "single",
                "[\"A. #{}\", \"B. ${}\", \"C. 两者都可以\", \"D. 两者都不可以\"]", "A",
                "#{}使用预编译语句（PreparedStatement），会对参数进行转义，有效防止SQL注入。${}是字符串直接拼接，存在注入风险。", "medium", "MyBatis", teacher.getId()));
        questions.add(makeQuestion("数据库事务ACID特性中，C代表什么？", "single",
                "[\"A. Consistency\", \"B. Concurrency\", \"C. Caching\", \"D. Clustering\"]", "A",
                "ACID：Atomicity原子性、Consistency一致性、Isolation隔离性、Durability持久性。", "medium", "数据库", teacher.getId()));
        questions.add(makeQuestion("Spring中用于依赖注入的核心注解是？", "single",
                "[\"A. @Override\", \"B. @Deprecated\", \"C. @Autowired\", \"D. @SuppressWarnings\"]", "C",
                "@Autowired是Spring提供的依赖注入注解，可标注在构造器、字段或Setter方法上，实现自动装配。", "easy", "Spring框架", teacher.getId()));
        questions.add(makeQuestion("Java中ArrayList的底层数据结构是？", "single",
                "[\"A. 链表\", \"B. 数组\", \"C. 哈希表\", \"D. 二叉树\"]", "B",
                "ArrayList底层使用Object数组实现，支持随机访问，查询效率高（O(1)），增删效率较低（O(n)）。", "medium", "Java基础", teacher.getId()));
        questions.add(makeQuestion("以下哪种方式可以实现Spring Boot的异步任务？", "single",
                "[\"A. @Async\", \"B. @Schedule\", \"C. @Transactional\", \"D. @RestController\"]", "A",
                "@Async注解用于标记异步方法，需在主配置类添加@EnableAsync。@Schedule用于定时任务。", "hard", "Spring框架", teacher.getId()));

        // 多选题（5道）
        questions.add(makeQuestion("以下哪些是Spring框架的注解？", "multi",
                "[\"A. @Autowired\", \"B. @Component\", \"C. @Override\", \"D. @Service\"]", "ABD",
                "@Autowired用于依赖注入，@Component是通用组件注解，@Service是业务层注解。@Override是Java内置注解，不属于Spring。", "easy", "Spring框架", teacher.getId()));
        questions.add(makeQuestion("以下哪些是Java集合框架中的接口？", "multi",
                "[\"A. List\", \"B. Map\", \"C. Vector\", \"D. Set\"]", "ABD",
                "List、Map、Set都是java.util包中的集合接口。Vector是实现类而非接口（实现List接口）。", "medium", "Java基础", teacher.getId()));
        questions.add(makeQuestion("Spring Boot的核心特性包括？", "multi",
                "[\"A. 自动配置\", \"B. 嵌入式服务器\", \"C. 复杂的XML配置\", \"D. 起步依赖（Starter）\"]", "ABD",
                "Spring Boot的核心理念是约定优于配置，通过自动配置、起步依赖和内嵌服务器简化开发，摒弃了传统Spring繁琐的XML配置。", "medium", "Spring框架", teacher.getId()));
        questions.add(makeQuestion("以下哪些是有效的HTTP请求方法？", "multi",
                "[\"A. GET\", \"B. POST\", \"C. SEND\", \"D. DELETE\"]", "ABD",
                "HTTP标准方法包括：GET（获取）、POST（新增）、PUT（更新）、DELETE（删除）、PATCH、HEAD、OPTIONS等。SEND不是标准方法。", "easy", "Web基础", teacher.getId()));
        questions.add(makeQuestion("MySQL中以下哪些数据类型的值是有效的？", "multi",
                "[\"A. VARCHAR存储可变长字符串\", \"B. INT存储整数\", \"C. BOOLEAN存储true/false\", \"D. TEXT存储长文本\"]", "ABCD",
                "VARCHAR是可变长字符串，INT是整数类型，MySQL中BOOLEAN是TINYINT(1)的别名，TEXT用于存储长文本。", "medium", "数据库", teacher.getId()));

        // 判断题（3道）
        questions.add(makeQuestion("MySQL中InnoDB存储引擎支持事务。", "judge",
                "[\"正确\", \"错误\"]", "正确",
                "InnoDB支持事务（ACID），是MySQL默认存储引擎。MyISAM不支持事务。", "easy", "数据库", teacher.getId()));
        questions.add(makeQuestion("Java中一个类可以同时实现多个接口。", "judge",
                "[\"正确\", \"错误\"]", "正确",
                "Java支持多实现：一个类可以实现多个接口，用逗号分隔。但一个类只能继承一个父类（单继承）。", "easy", "Java基础", teacher.getId()));
        questions.add(makeQuestion("Java中的ArrayList是线程安全的集合类。", "judge",
                "[\"正确\", \"错误\"]", "错误",
                "ArrayList不是线程安全的。若需要线程安全的List，可使用Vector、Collections.synchronizedList()或CopyOnWriteArrayList。", "medium", "Java基础", teacher.getId()));

        for (Question q : questions) {
            questionMapper.insert(q);
        }

        // 3. 插入试卷
        Paper paper = new Paper();
        paper.setTitle("Java & 数据库基础综合测试");
        paper.setDescription("本试卷涵盖Java基础、Spring框架和MySQL数据库核心知识点，共18道题，包括单选题、多选题和判断题。适合检验基础阶段学习成果。");
        paper.setTotalScore(100);
        paper.setDuration(60);
        paper.setCreateUserId(teacher.getId());
        paper.setStatus("published");
        paper.setCreateTime(LocalDateTime.now());
        paper.setUpdateTime(LocalDateTime.now());
        paper.setDeleted(0);
        paperMapper.insert(paper);

        // 4. 插入试卷-题目关联（单选5分×10=50，多选7分×5=35，判断5分×3=15）
        int[] scores = {5,5,5,5,5,5,5,5,5,5, 7,7,7,7,7, 5,5,5};
        for (int i = 0; i < questions.size(); i++) {
            PaperQuestion pq = new PaperQuestion();
            pq.setPaperId(paper.getId());
            pq.setQuestionId(questions.get(i).getId());
            pq.setScore(scores[i]);
            pq.setSortOrder(i + 1);
            pq.setDeleted(0);
            paperQuestionMapper.insert(pq);
        }
    }

    private Question makeQuestion(String content, String type, String options, String answer,
                                 String analysis, String difficulty, String knowledgePoint, Long userId) {
        Question q = new Question();
        q.setContent(content);
        q.setType(type);
        q.setOptions(options);
        q.setAnswer(answer);
        q.setAnalysis(analysis);
        q.setDifficulty(difficulty);
        q.setKnowledgePoint(knowledgePoint);
        q.setCreateUserId(userId);
        q.setCreateTime(LocalDateTime.now());
        q.setUpdateTime(LocalDateTime.now());
        q.setDeleted(0);
        return q;
    }
}
