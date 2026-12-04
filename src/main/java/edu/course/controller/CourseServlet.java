package edu.course.controller;

import edu.course.dao.CourseDao;
import edu.course.model.Course;
import edu.course.service.CourseService;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.List;

/**
 * 可选课程接口：GET /api/courses
 *
 * <p>身份完全依赖容器管理的会话：只有会话存在且 studentId 为非空 String 才放行。
 * 未登录时不得为了检查身份而创建新会话。</p>
 */
@WebServlet("/api/courses")
public class CourseServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    private static final String ATTR_STUDENT_ID = "studentId";

    /** 字段初始化即完成 Service/DAO 组装（DAO 无参构造不会连库） */
    private final CourseService service = new CourseService(new CourseDao());

    /**
     * 处理课程查询请求。
     *
     * <p>顺序：会话校验（401）→ 查询课程（200）。过滤满员课程由 Service 完成。</p>
     */
    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        if (!isLoggedIn(request)) {
            ApiResponse.write(response, HttpServletResponse.SC_UNAUTHORIZED,
                    "UNAUTHORIZED", "请先登录", null);
            return;
        }

        try {
            List<Course> courses = service.getAvailableCourses();
            ApiResponse.write(response, HttpServletResponse.SC_OK,
                    "SUCCESS", "查询成功", toCoursesJson(courses));
        } catch (Exception e) {
            // 数据库连接或查询失败必须 500，不得返回 401 或空列表
            log("处理 " + request.getRequestURI() + " 时发生未预期异常", e);
            writeInternalError(response);
        }
    }

    /**
     * 判断是否已登录。
     *
     * <p>使用 getSession(false)：没有会话时返回 null，绝不主动创建；
     * 属性类型必须是 String 且非空白，防止被塞入其他类型蒙混通过。</p>
     */
    private static boolean isLoggedIn(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return false;
        }
        Object studentId = session.getAttribute(ATTR_STUDENT_ID);
        return studentId instanceof String id && !id.isBlank();
    }

    /** 将课程列表序列化为 JSON 数组；整数不加引号，字符串按 JSON 规则转义 */
    private static String toCoursesJson(List<Course> courses) {
        StringBuilder json = new StringBuilder(courses.size() * 128 + 2);
        json.append('[');
        for (int i = 0; i < courses.size(); i++) {
            Course course = courses.get(i);
            if (i > 0) {
                json.append(',');
            }
            json.append("{\"courseId\":\"").append(ApiResponse.escape(course.courseId()))
                    .append("\",\"courseName\":\"").append(ApiResponse.escape(course.courseName()))
                    .append("\",\"teacherName\":\"").append(ApiResponse.escape(course.teacherName()))
                    .append("\",\"credits\":").append(course.credits())
                    .append(",\"capacity\":").append(course.capacity())
                    .append(",\"remaining\":").append(course.remaining())
                    .append('}');
        }
        json.append(']');
        return json.toString();
    }

    /** 响应尚未提交时尽量返回 500；已提交则只能记录日志 */
    private void writeInternalError(HttpServletResponse response) {
        if (response.isCommitted()) {
            return;
        }
        try {
            ApiResponse.write(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "INTERNAL_ERROR", "服务器内部错误", null);
        } catch (IOException writeFailure) {
            log("写出 500 响应失败", writeFailure);
        }
    }
}
