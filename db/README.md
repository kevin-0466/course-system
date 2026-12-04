# 数据库配置说明（db/）

本目录提供实验一所需的**建库、建表、导入统一实验数据**的脚本，以及数据库环境的安装与连接说明。

> 依据实验指南 6.3 节，本实验必须使用**独立运行的真实数据库服务**（非 SQLite 文件、非嵌入式 H2）。

---

## 1. 数据库产品与版本

| 项目 | 值 |
|---|---|
| 产品 | MariaDB（MySQL 协议兼容分支） |
| 版本 | 11.4.14 |
| 监听地址 | `127.0.0.1:3306`（仅本机回环，局域网不可访问） |
| 字符集 | `utf8mb4` / `utf8mb4_unicode_ci` |
| 数据库名 | `course_system` |

> 为什么用 MariaDB：它与 MySQL 共用通信协议与 SQL 方言，`mysql` 命令行、`jdbc` 语义、utf8mb4 完全一致，
> 且被实验指南 6.3 节明确列为可选产品。若改用 MySQL 8.x，本脚本无需修改。

## 2. 本机安装位置

```
C:\Users\32724\tools\mariadb-11.4.14\      程序目录（basedir）
C:\Users\32724\tools\mariadb-data\         数据目录（datadir）+ my.ini
C:\Users\32724\tools\start-db.bat          启动数据库（保留窗口 = 服务在运行）
C:\Users\32724\tools\stop-db.bat           停止数据库
```

数据目录与程序目录分离，删除/升级程序不会丢数据。

## 3. 启动与停止

| 操作 | 方式 |
|---|---|
| 启动 | 双击 `C:\Users\32724\tools\start-db.bat`，**窗口保持打开** |
| 停止 | 关闭该窗口，或按 `Ctrl+C`，或双击 `stop-db.bat` |

`start-db.bat` 用 `--console` 前台运行，窗口本身就是数据库服务进程。
这一点在演示验收项 **T15**（停止数据库 → 接口应返回 500）时很有用：直接关窗口即可。

## 4. 初始化数据库

```bash
mysql -u root -h 127.0.0.1 -P 3306 --default-character-set=utf8mb4 < db/init.sql
```

- 脚本幂等：使用了 `CREATE ... IF NOT EXISTS` 与 `ON DUPLICATE KEY UPDATE`，**可重复执行**。
- 重复执行会把实验数据**恢复为初始状态**（例如把 CS003 的 `remaining` 改回 `0`，
  在演示完 T14 之后用它还原很方便）。
- 脚本只操作 `course_system` 库，不会破坏实例上的其他数据。
- `--default-character-set=utf8mb4` 不可省略，否则中文课程名可能被写成乱码。

执行成功会打印自检结果：

```
项        数量
学生数     2
课程数     4
```

## 5. 表结构要点

| 表 | 主键 | 说明 |
|---|---|---|
| `student_account` | `student_id` | 明文密码（教学简化，非生产做法） |
| `course` | `course_id` | 含 `CHECK (remaining >= 0 AND remaining <= capacity)` |

`student_id`、`password`、`course_id` 使用 `utf8mb4_nopad_bin` 排序规则：
**区分大小写**且**不忽略尾部空格**，与实验契约“学号精确匹配、密码区分大小写”一致。
（若用默认的 `utf8mb4_unicode_ci`，`'JVRQ217'` 会错误地匹配 `'demo123'`。）

## 6. JDBC 驱动依赖

在 `pom.xml` 的 `<dependencies>` 中加入（版本固定，勿用 `LATEST`）：

```xml
<dependency>
    <groupId>org.mariadb.jdbc</groupId>
    <artifactId>mariadb-java-client</artifactId>
    <version>3.5.11</version>
</dependency>
```

保持默认 `compile` 作用域，确保驱动 JAR 被打进 `WEB-INF/lib`。

> 若改用 MySQL，则替换为 `com.mysql:mysql-connector-j`，连接地址相应改为 `jdbc:mysql://`。

## 7. 环境变量（Tomcat 进程读取）

DAO 通过环境变量获取连接信息，**不在代码或仓库中硬编码**。

| 变量 | 本机示例 |
|---|---|
| `COURSE_DB_URL` | `jdbc:mariadb://127.0.0.1:3306/course_system` |
| `COURSE_DB_USER` | `course_app` |
| `COURSE_DB_PASSWORD` | 占位：`<你的密码>`（本机当前为空，见下方安全说明） |

设置方式：

- **IDEA**：Run/Debug Configurations → 选中 Tomcat 配置 → `Environment variables` 填入三项，然后重启 Tomcat。
- **命令行启动 Tomcat**：在 `%CATALINA_HOME%\bin\setenv.bat` 中 `set` 这三个变量后再 `startup.bat`。

> 修改环境变量后必须**重启 Tomcat 进程**才会生效。

### 账号与安全说明

- 应用使用专用账号 `course_app`，**只授予 `course_system.*` 的 `SELECT` 权限**
  （本应用只读，不需要增删改），不用 root 运行应用。
- 当前该账号为**无密码**状态，仅因为服务只监听 `127.0.0.1`，属于本机开发便利。
  如需加密码（教师要求或用共享机器时务必加）：
  ```sql
  ALTER USER 'course_app'@'localhost' IDENTIFIED BY '<你的密码>';
  ALTER USER 'course_app'@'127.0.0.1' IDENTIFIED BY '<你的密码>';
  ```
  然后同步更新 `COURSE_DB_PASSWORD` 环境变量。
- **真实密码不要写进 `db/init.sql`、`README.md` 或任何提交到 Git 的文件。**

## 8. 连接测试

```bash
# 用专用账号验证（应输出 4）
mysql -u course_app -h 127.0.0.1 -P 3306 -N -e "SELECT COUNT(*) FROM course_system.course;"
```

预期看到 4 门课程，其中包含 `remaining = 0` 的 **CS003**——
DAO 必须把它查出来，由 Service 层过滤掉。

## 9. 常见问题

| 现象 | 原因与处理 |
|---|---|
| `Can't connect to MySQL server ... (10061)` | 数据库没启动，运行 `start-db.bat` |
| 中文显示成 `???` 或乱码 | 执行脚本时漏了 `--default-character-set=utf8mb4`，或建库时未用 utf8mb4 |
| `Access denied for user 'course_app'` | 未执行 `init.sql`，或连接地址用了 `localhost` 而账号只建在 `127.0.0.1` |
| 端口 3306 被占用 | 本机已有其他 MySQL/MariaDB 实例，改 `my.ini` 的 `port` 并同步改 `COURSE_DB_URL` |
| Tomcat 报 `NullPointerException` 取不到 URL | Tomcat 进程没读到环境变量，检查是否在正确位置设置并重启 |
