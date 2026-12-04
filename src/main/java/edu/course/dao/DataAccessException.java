package edu.course.dao;

/**
 * 数据访问层基础设施异常（运行时异常）。
 *
 * <p>用于区分「查不到数据」与「查询本身失败」两种情形：
 * 前者由 {@link CourseDao} 返回 null 或空 List，后者必须抛本异常向上传递，
 * 最终由 Controller 返回 HTTP 500，严禁伪装成「账号不存在」或「没有课程」。</p>
 *
 * <p>异常信息中不包含数据库地址、账号、密码等敏感内容，
 * 原始 SQLException 仅作为 cause 保留，供开发者排查。</p>
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
