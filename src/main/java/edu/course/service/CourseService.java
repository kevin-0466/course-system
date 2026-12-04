package edu.course.service;

import edu.course.dao.CourseDao;
import edu.course.model.Course;
import edu.course.model.Student;
import edu.course.model.StudentAccount;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 业务逻辑层：登录校验与可选课程筛选。
 *
 * <p>公开契约（不得改动签名）：</p>
 * <ul>
 *   <li>{@code public CourseService(CourseDao dao)}</li>
 *   <li>{@code public Student login(String studentId, String password)}</li>
 *   <li>{@code public List<Course> getAvailableCourses()}</li>
 * </ul>
 *
 * <p>本层只做业务判断：不接触 HttpServletRequest / HttpSession，不返回 HTTP 状态码，
 * 也不维护任何与具体请求相关的状态。DAO 实例由外部注入，本层不自行创建。</p>
 */
public class CourseService {

    /** 数据访问依赖，构造时注入；final 保证实例创建后不会被替换 */
    private final CourseDao dao;

    /**
     * 注入 DAO 依赖。
     *
     * <p>按契约要求，本层不得另行 new 一个 DAO 用于业务处理——所有查询都必须走这个实例，
     * 否则 Controller 注入的替身将失效，也无法统一连接配置。</p>
     *
     * @param dao 非 null 的 DAO 实例
     * @throws NullPointerException dao 为 null 时抛出
     */
    public CourseService(CourseDao dao) {
        this.dao = Objects.requireNonNull(dao, "CourseDao 依赖不能为 null");
    }

    /**
     * 校验学号与密码。
     *
     * <p>学号、密码均按原始字符串精确匹配：不做大小写转换，也不去除首尾空格。
     * 任一参数为 null 或空白（全为空白字符）时直接失败，不发起数据库查询。</p>
     *
     * <p>成功时返回只含学号与姓名的新 {@link Student} 对象，
     * 密码字段绝不向上层传递。</p>
     *
     * @param studentId 学号（原始输入）
     * @param password  密码（原始输入）
     * @return 登录成功返回学生信息，失败返回 null
     * @throws edu.course.dao.DataAccessException 数据库不可用时向上传递，由 Controller 返回 500
     */
    public Student login(String studentId, String password) {
        // 参数为 null 或纯空白即视为非法输入，直接失败（注意：不能 trim 后再比较）
        if (isBlank(studentId) || isBlank(password)) {
            return null;
        }

        StudentAccount account = dao.findStudentById(studentId);

        // 学号不存在，或密码不完全一致（String.equals 区分大小写、逐字符比较）
        if (account == null || !account.password().equals(password)) {
            return null;
        }

        // 脱敏转换：只把学号与姓名交给上层，password 不出本层
        return new Student(account.studentId(), account.studentName());
    }

    /**
     * 查询当前可选课程：仅保留剩余名额大于 0 的课程，按 courseId 升序。
     *
     * <p>过滤满员课程是业务规则，必须在本层完成；DAO 返回的是包含满员课程的全量列表。</p>
     *
     * @return 可选课程列表；无符合条件的课程时返回空列表（不返回 null）
     * @throws edu.course.dao.DataAccessException 数据库不可用时向上传递，不得返回空列表充数
     */
    public List<Course> getAvailableCourses() {
        List<Course> all = dao.findAllCourses();
        List<Course> available = new ArrayList<>(all.size());

        // DAO 已按 courseId 升序返回，此处顺序过滤即可保持升序
        for (Course course : all) {
            if (course.remaining() > 0) {
                available.add(course);
            }
        }

        // 返回独立副本，调用方修改不会影响本层数据
        return List.copyOf(available);
    }

    /** 判断字符串是否为 null 或不含任何非空白字符 */
    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
