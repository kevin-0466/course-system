-- =============================================================
-- 《WEB应用开发》实验一  高校选课系统  数据库初始化脚本
-- 数据库：MariaDB 11.4.x（MySQL 8.x 同样适用）
-- 编码：utf8mb4（中文课程名/姓名依赖此项，勿改）
-- -------------------------------------------------------------
-- 执行方式（在项目根目录）：
--   mysql -u root -p --default-character-set=utf8mb4 < db/init.sql
-- -------------------------------------------------------------
-- 重复执行说明：
--   本脚本使用 IF NOT EXISTS + REPLACE/ON DUPLICATE KEY，
--   可重复执行，不会报错，且会把实验数据恢复为初始状态
--   （例如把 CS003 的 remaining 改回 0，演示 T14 后可用它还原）。
--   仅操作 course_system 库，不影响同实例上的其他数据库。
-- =============================================================

CREATE DATABASE IF NOT EXISTS course_system
    DEFAULT CHARACTER SET utf8mb4
    DEFAULT COLLATE utf8mb4_unicode_ci;

USE course_system;

-- -------------------------------------------------------------
-- 表结构
-- 注意：学号、课程号、密码使用 utf8mb4_nopad_bin 排序规则，
--       保证「区分大小写」且「不忽略尾部空格」，与实验契约
--       “精确匹配”的要求一致（普通 _ci 规则不区分大小写）。
-- -------------------------------------------------------------

CREATE TABLE IF NOT EXISTS student_account (
    student_id   VARCHAR(20)  NOT NULL COLLATE utf8mb4_nopad_bin,
    student_name VARCHAR(50)  NOT NULL,
    password     VARCHAR(100) NOT NULL COLLATE utf8mb4_nopad_bin,
    PRIMARY KEY (student_id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE IF NOT EXISTS course (
    course_id    VARCHAR(20)  NOT NULL COLLATE utf8mb4_nopad_bin,
    course_name  VARCHAR(100) NOT NULL,
    teacher_name VARCHAR(50)  NOT NULL,
    credits      INT          NOT NULL,
    capacity     INT          NOT NULL,
    remaining    INT          NOT NULL,
    PRIMARY KEY (course_id),
    -- 剩余名额不得为负，也不得超过容量
    CONSTRAINT chk_course_remaining CHECK (remaining >= 0 AND remaining <= capacity)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

-- -------------------------------------------------------------
-- 统一实验数据（指南 6.2 节，所有学生完全一致）
-- -------------------------------------------------------------

-- 学生账号
INSERT INTO student_account (student_id, student_name, password) VALUES
    ('20260001', '张三', 'demo123'),
    ('20260002', '李四', 'demo456')
ON DUPLICATE KEY UPDATE
    student_name = VALUES(student_name),
    password     = VALUES(password);

-- 课程数据（CS003 remaining = 0，DAO 必须返回它，由 Service 过滤）
INSERT INTO course (course_id, course_name, teacher_name, credits, capacity, remaining) VALUES
    ('CS001', 'Web应用开发', '王老师', 3, 40, 15),
    ('CS002', '计算机网络',   '李老师', 4, 50,  8),
    ('CS003', '数据库原理',   '张老师', 3, 40,  0),
    ('CS004', '操作系统',     '刘老师', 4, 60, 20)
ON DUPLICATE KEY UPDATE
    course_name  = VALUES(course_name),
    teacher_name = VALUES(teacher_name),
    credits      = VALUES(credits),
    capacity     = VALUES(capacity),
    remaining    = VALUES(remaining);

-- -------------------------------------------------------------
-- 应用专用账号（仅授予 SELECT，最小权限）
-- 本应用只读数据库，不需要 INSERT/UPDATE/DELETE。
--
-- 安全提示：下面创建的是「无密码」账号，仅适用于本机回环访问。
--   生产/共享环境或教师要求时，请自行设置密码（不要在仓库里写明文）：
--     ALTER USER 'course_app'@'localhost' IDENTIFIED BY '<你的密码>';
--   然后同步设置环境变量 COURSE_DB_PASSWORD。
-- -------------------------------------------------------------

CREATE USER IF NOT EXISTS 'course_app'@'localhost';
CREATE USER IF NOT EXISTS 'course_app'@'127.0.0.1';

GRANT SELECT ON course_system.* TO 'course_app'@'localhost';
GRANT SELECT ON course_system.* TO 'course_app'@'127.0.0.1';

FLUSH PRIVILEGES;

-- -------------------------------------------------------------
-- 自检：应输出 2 名学生、4 门课程
-- -------------------------------------------------------------
SELECT '学生数' AS 项, COUNT(*) AS 数量 FROM student_account
UNION ALL
SELECT '课程数', COUNT(*) FROM course;
