package edu.course.controller;

import edu.course.dao.CourseDao;
import edu.course.model.Student;
import edu.course.service.CourseService;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;

/**
 * 登录接口：POST /api/login
 *
 * <p>只负责 HTTP 层：参数校验、调用 Service、会话管理、状态码与 JSON 响应。
 * 密码比对由 Service 完成，本类不接触数据库。</p>
 */
@WebServlet("/api/login")
public class LoginServlet extends HttpServlet {

    private static final long serialVersionUID = 1L;

    /** 会话最大不活动时间：30 分钟 */
    private static final int SESSION_TIMEOUT_SECONDS = 1800;

    /** 会话属性名，值为已通过验证的学号（String） */
    private static final String ATTR_STUDENT_ID = "studentId";

    private static final String PARAM_STUDENT_ID = "studentId";
    private static final String PARAM_PASSWORD = "password";

    private static final String FORM_CONTENT_TYPE = "application/x-www-form-urlencoded";

    /** 字段初始化即完成 Service/DAO 组装（DAO 无参构造不会连库） */
    private final CourseService service = new CourseService(new CourseDao());

    /**
     * 处理登录请求。
     *
     * <p>判定顺序：请求编码 → 参数合法性（400）→ 身份验证（401）→ 建立新会话（200）。
     * 任何失败分支都会使旧会话失效，保证失败后不留有效登录态。</p>
     */
    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        // 必须在读取表单参数之前指定编码，否则中文会乱码
        request.setCharacterEncoding("UTF-8");

        String[] studentIdValues = request.getParameterValues(PARAM_STUDENT_ID);
        String[] passwordValues = request.getParameterValues(PARAM_PASSWORD);

        if (!isValidLoginRequest(request, studentIdValues, passwordValues)) {
            invalidateSessionIfExists(request);
            ApiResponse.write(response, HttpServletResponse.SC_BAD_REQUEST,
                    "INVALID_PARAMETER", "学号和密码参数无效", null);
            return;
        }

        try {
            Student student = service.login(studentIdValues[0], passwordValues[0]);

            if (student == null) {
                // 学号不存在与密码错误统一返回 401，不泄露账号是否存在
                invalidateSessionIfExists(request);
                ApiResponse.write(response, HttpServletResponse.SC_UNAUTHORIZED,
                        "INVALID_CREDENTIALS", "学号或密码错误", null);
                return;
            }

            // 先销毁旧会话再新建，防止会话固定攻击，也保证登录后会话 ID 焕新
            invalidateSessionIfExists(request);
            HttpSession session = request.getSession(true);
            session.setMaxInactiveInterval(SESSION_TIMEOUT_SECONDS);
            session.setAttribute(ATTR_STUDENT_ID, student.studentId());

            ApiResponse.write(response, HttpServletResponse.SC_OK,
                    "SUCCESS", "登录成功", toStudentJson(student));
        } catch (Exception e) {
            // 数据库故障等未预期异常：不得伪装成密码错误，按 500 处理
            invalidateSessionIfExists(request);
            log("处理 " + request.getRequestURI() + " 时发生未预期异常", e);
            writeInternalError(response);
        }
    }

    /**
     * 校验登录请求是否合法。
     *
     * <p>以下任一情形都返回 400：登录参数出现在 URL 查询字符串中、
     * Content-Type 缺失或不是表单类型、参数缺失、参数重复出现、参数为空白。</p>
     */
    private static boolean isValidLoginRequest(HttpServletRequest request,
                                               String[] studentIdValues,
                                               String[] passwordValues) {
        // 登录参数不得放在查询字符串中
        String queryString = request.getQueryString();
        if (queryString != null && !queryString.isEmpty()) {
            return false;
        }

        // 必须是 application/x-www-form-urlencoded（允许带 charset 参数）
        String contentType = request.getContentType();
        if (contentType == null) {
            return false;
        }
        String mimeType = contentType.split(";", 2)[0].trim();
        if (!FORM_CONTENT_TYPE.equalsIgnoreCase(mimeType)) {
            return false;
        }

        // 每个参数只能出现一次，且必须是非空白字符串
        return isSingleNonBlankValue(studentIdValues) && isSingleNonBlankValue(passwordValues);
    }

    private static boolean isSingleNonBlankValue(String[] values) {
        return values != null && values.length == 1 && values[0] != null && !values[0].isBlank();
    }

    /** 若存在会话则使其失效；登录失败与内部异常时都必须调用 */
    private static void invalidateSessionIfExists(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session == null) {
            return;
        }
        try {
            session.invalidate();
        } catch (IllegalStateException alreadyInvalidated) {
            // 会话已被容器判定失效，忽略即可
        }
    }

    /** 登录成功响应中的 data 部分：只含学号与姓名，不含密码 */
    private static String toStudentJson(Student student) {
        return "{\"studentId\":\"" + ApiResponse.escape(student.studentId())
                + "\",\"studentName\":\"" + ApiResponse.escape(student.studentName()) + "\"}";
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
