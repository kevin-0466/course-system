package edu.course.dao;

import edu.course.model.Course;
import edu.course.model.StudentAccount;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/**
 * 课程系统数据访问层：本实验所有与数据库产品相关的代码只允许出现在本包中。
 *
 * <p>公开契约（不得改动签名）：</p>
 * <ul>
 *   <li>{@code public CourseDao()}：无参构造，连接配置从环境变量读取，构造时不连库</li>
 *   <li>{@code public StudentAccount findStudentById(String)}：按学号精确匹配，查不到返回 null</li>
 *   <li>{@code public List<Course> findAllCourses()}：返回全部课程（含满员），按 courseId 升序</li>
 * </ul>
 *
 * <p>连接配置来自启动 Tomcat 的进程环境变量：COURSE_DB_URL / COURSE_DB_USER / COURSE_DB_PASSWORD。</p>
 */
public class CourseDao {

    /** 连接地址，例如 jdbc:mariadb://127.0.0.1:3306/course_system */
    private static final String ENV_URL = "COURSE_DB_URL";
    /** 实验数据库账号（数据库无需账号时可省略） */
    private static final String ENV_USER = "COURSE_DB_USER";
    /** 实验数据库密码（数据库无需密码时可省略） */
    private static final String ENV_PASSWORD = "COURSE_DB_PASSWORD";

    /** 所用数据库的 JDBC 驱动类名（本机使用 MariaDB 11.4，MySQL 协议兼容） */
    private static final String DRIVER_CLASS = "org.mariadb.jdbc.Driver";

    /**
     * 学号字段以 utf8mb4_nopad_bin 排序规则建表，本身即区分大小写、不忽略尾部空格。
     * 这里再显式指定一次排序规则，使「精确匹配」由 SQL 自身保证，
     * 即使表结构被他人按默认 _ci 规则重建也不会退化为模糊匹配。
     */
    private static final String SQL_FIND_STUDENT =
            "SELECT student_id, student_name, password"
                    + " FROM student_account"
                    + " WHERE student_id COLLATE utf8mb4_nopad_bin = ?";

    /** DAO 返回全部课程，不过滤满员课程；过滤是 Service 的职责。 */
    private static final String SQL_FIND_ALL_COURSES =
            "SELECT course_id, course_name, teacher_name, credits, capacity, remaining"
                    + " FROM course"
                    + " ORDER BY course_id ASC";

    /** 驱动只需注册一次，避免每个请求重复 Class.forName 带来的同步开销 */
    private static volatile boolean driverRegistered = false;

    /**
     * 公开无参构造。按契约要求，构造阶段不建立连接、不执行任何 DDL，
     * 连接推迟到真正查询时建立，避免容器启动期数据库尚未就绪导致部署失败。
     */
    public CourseDao() {
        // 契约要求保留 public 无参构造，无需初始化动作
    }

    /**
     * 按完整学号精确匹配查询学生账号。
     *
     * <p>不校验密码（密码比对属于 Service 的职责）；studentId 为 null、空串
     * 或数据库中不存在时一律返回 null，不抛异常。</p>
     *
     * @param studentId 学号，可能为 null
     * @return 命中的账号（含密码字段，仅供 Service 内部使用），否则 null
     * @throws DataAccessException 数据库连接或查询失败时抛出，不得吞掉异常返回 null
     */
    public StudentAccount findStudentById(String studentId) {
        // 空输入直接返回 null，避免发起无意义的数据库访问
        if (studentId == null || studentId.isEmpty()) {
            return null;
        }

        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_FIND_STUDENT)) {

            // 参数化绑定，绝不拼接 SQL，避免注入并保证输入按字面值比较
            ps.setString(1, studentId);

            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return null;
                }
                return new StudentAccount(
                        rs.getString("student_id"),
                        rs.getString("student_name"),
                        rs.getString("password"));
            }
        } catch (SQLException e) {
            // 基础设施异常向上传递，由 Controller 转成 500，不能伪装成「账号不存在」
            throw new DataAccessException("查询学生账号失败", e);
        }
    }

    /**
     * 查询全部课程，包含 remaining 为 0 的满员课程，按 courseId 升序。
     *
     * @return 课程列表；无数据时返回空列表（永不返回 null）
     * @throws DataAccessException 数据库连接或查询失败时抛出，不得返回空列表充数
     */
    public List<Course> findAllCourses() {
        List<Course> courses = new ArrayList<>();

        try (Connection conn = openConnection();
             PreparedStatement ps = conn.prepareStatement(SQL_FIND_ALL_COURSES);
             ResultSet rs = ps.executeQuery()) {

            while (rs.next()) {
                courses.add(new Course(
                        rs.getString("course_id"),
                        rs.getString("course_name"),
                        rs.getString("teacher_name"),
                        rs.getInt("credits"),
                        rs.getInt("capacity"),
                        rs.getInt("remaining")));
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询课程列表失败", e);
        }

        // 返回不可修改的副本，调用方无法通过返回值影响本层数据
        return List.copyOf(courses);
    }

    /**
     * 建立一条新的数据库连接。
     *
     * <p>每次查询独立创建、由 try-with-resources 关闭，不在请求之间共享可变连接。</p>
     */
    private Connection openConnection() {
        ensureDriverRegistered();

        String url = readEnv(ENV_URL);
        if (url == null || url.isBlank()) {
            throw new IllegalStateException(
                    "未配置数据库连接环境变量 " + ENV_URL + "，请在启动 Tomcat 的进程中设置后重启");
        }

        String user = readEnv(ENV_USER);
        String password = readEnv(ENV_PASSWORD);

        try {
            return DriverManager.getConnection(
                    url,
                    (user == null || user.isBlank()) ? null : user,
                    (password == null) ? "" : password);
        } catch (SQLException e) {
            // 只给出操作语义，不回显 URL/账号/密码
            throw new DataAccessException("获取数据库连接失败", e);
        }
    }

    /** 读取环境变量，未设置时返回 null；空白值按未设置处理 */
    private static String readEnv(String name) {
        String value = System.getenv(name);
        return (value == null || value.isBlank()) ? null : value;
    }

    /**
     * 显式注册 JDBC 驱动。
     *
     * <p>驱动 JAR 位于 WEB-INF/lib，由 Web 应用类加载器加载；显式 Class.forName
     * 可避免某些容器环境下 DriverManager 自动发现失败导致「No suitable driver」。</p>
     */
    private static void ensureDriverRegistered() {
        if (driverRegistered) {
            return;
        }
        synchronized (CourseDao.class) {
            if (driverRegistered) {
                return;
            }
            try {
                Class.forName(DRIVER_CLASS);
                driverRegistered = true;
            } catch (ClassNotFoundException e) {
                throw new IllegalStateException(
                        "未找到 JDBC 驱动 " + DRIVER_CLASS + "，请确认驱动已打包进 WEB-INF/lib", e);
            }
        }
    }
}
