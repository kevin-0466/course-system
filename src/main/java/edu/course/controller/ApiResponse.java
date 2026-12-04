package edu.course.controller;

import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.Locale;

/**
 * 控制层内部的 JSON 响应助手（包内私有，不属于跨层工具包）。
 *
 * <p>本实验禁止引入任何 JSON 库，因此统一响应结构由本类手工拼接：
 * {@code {"code":"...","message":"...","data":...}}。
 * 两个 Servlet 共用同一套状态码、Content-Type、Cache-Control 与转义规则，
 * 避免各写一份导致契约不一致。</p>
 */
final class ApiResponse {

    private static final String CONTENT_TYPE = "application/json; charset=UTF-8";

    private ApiResponse() {
    }

    /**
     * 写出统一格式的 JSON 响应。
     *
     * @param response HTTP 响应
     * @param status   HTTP 状态码
     * @param code     业务码：SUCCESS / INVALID_PARAMETER / INVALID_CREDENTIALS / UNAUTHORIZED / INTERNAL_ERROR
     * @param message  提示文本（前端不得以此作为唯一判断依据）
     * @param dataJson 已序列化好的 data 部分；传 null 表示 data 为 JSON null
     */
    static void write(HttpServletResponse response, int status, String code, String message, String dataJson)
            throws IOException {
        response.setStatus(status);
        // 契约要求：application/json; charset=UTF-8，且不缓存
        // 只设置 Content-Type 中的 charset，避免再调 setCharacterEncoding 导致容器重写头部格式
        response.setContentType(CONTENT_TYPE);
        response.setHeader("Cache-Control", "no-store");

        StringBuilder body = new StringBuilder(128);
        body.append("{\"code\":\"").append(escape(code))
                .append("\",\"message\":\"").append(escape(message))
                .append("\",\"data\":").append(dataJson == null ? "null" : dataJson)
                .append('}');

        response.getWriter().write(body.toString());
    }

    /**
     * 将字符串转义为合法的 JSON 字符串内容（不含首尾引号）。
     *
     * <p>处理双引号、反斜杠、常用控制字符的短转义，
     * 其余 U+0000–U+001F 与 DEL 一律输出 {@code \\u00XX}，
     * 中文等非 ASCII 字符按 UTF-8 原样输出。</p>
     */
    static String escape(String value) {
        if (value == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"':
                    sb.append("\\\"");
                    break;
                case '\\':
                    sb.append("\\\\");
                    break;
                case '\b':
                    sb.append("\\b");
                    break;
                case '\f':
                    sb.append("\\f");
                    break;
                case '\n':
                    sb.append("\\n");
                    break;
                case '\r':
                    sb.append("\\r");
                    break;
                case '\t':
                    sb.append("\\t");
                    break;
                default:
                    if (c < 0x20 || c == 0x7F) {
                        sb.append(String.format(Locale.ROOT, "\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
            }
        }
        return sb.toString();
    }
}
