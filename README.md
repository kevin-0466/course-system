# 高校选课系统 course-system

《WEB 应用开发》实验一 · 接口契约 v1.1 的个人实现。

原生 HTML/CSS/JavaScript 前端 + Jakarta Servlet 后端 + 自写 JDBC DAO + 独立运行的关系型数据库，
按 **View / Controller / Service / DAO** 四层组织，前后端打包为同一个 WAR 部署到 Tomcat。

- 应用上下文：`/course-system`
- 访问入口：`http://localhost:8080/course-system/index.html`
- 功能：学生登录、查询有余量的课程列表

---

## 1. 环境版本

以下为本项目**实际构建与运行验证过**的版本。指南只限定主版本，厂商与补丁号不限。

| 项目 | 指南要求 | 本项目实际使用 | 验证方式 |
|---|---|---|---|
| JDK | Java 17，编译目标 17 | **Eclipse Temurin 17.0.21.1+2** | `java -version` |
| 构建工具 | Maven 3.9.x | **Apache Maven 3.9.16** | `mvn -v` |
| Web 容器 | Apache Tomcat **10.1.62** | **Apache Tomcat 10.1.62** | `catalina.bat version` |
| Web 规范 | Jakarta Servlet 6.0（`jakarta.servlet.*`） | `jakarta.servlet-api:6.0.0`，`scope=provided` | `pom.xml` |
| 数据库 | 独立运行的真实数据库服务 | **MariaDB 11.4.14**（MySQL 协议兼容） | `SELECT VERSION()` |
| JDBC 驱动 | 所选数据库的官方驱动 | `org.mariadb.jdbc:mariadb-java-client:3.5.11` | `mvn dependency:tree` |
| 前端 | 原生 HTML/CSS/JS + Fetch API | 原生实现，无框架、无 CDN | 源码 |
| 编码 | 全程 UTF-8 | 源码/HTML/请求/响应 UTF-8 | 见 1.3 |

### 1.1 三个版本必须先确认

`mvn -v` 输出里的 **Java version 必须是 17**——Maven 跑在别的 JDK 上，是最常见的构建失败原因：

```
Apache Maven 3.9.16
Maven home: C:\Users\32724\tools\apache-maven-3.9.16
Java version: 17.0.21.1, vendor: Eclipse Adoptium
runtime: C:\Users\32724\.jdks\jdk-17
```

`catalina.bat version` 应显示容器与 JVM 都正确：

```
Server version: Apache Tomcat/10.1.62
JVM Version:    17.0.21.1+2
```

### 1.2 环境变量

| 变量 | 值（示例） | 用途 |
|---|---|---|
| `JAVA_HOME` | `C:\Users\32724\.jdks\jdk-17` | Maven / Tomcat 定位 JDK |
| `MAVEN_HOME` | `C:\Users\32724\tools\apache-maven-3.9.16` | 可选，便于加入 PATH |
| `CATALINA_HOME` | `C:\Users\32724\tools\apache-tomcat-10.1.62` | Tomcat 安装根目录 |
| `COURSE_DB_URL` | `jdbc:mariadb://127.0.0.1:3306/course_system` | DAO 读取，见第 5 节 |
| `COURSE_DB_USER` | `course_app` | 同上 |
| `COURSE_DB_PASSWORD` | `<你的密码>` | 同上，**不提交真实值** |

> Windows 下改完用户级环境变量后，**已打开的终端和 IDE 不会自动更新**，必须重开终端、重启 IDEA，
> 否则 Maven 仍会读到旧值。

### 1.3 一个容易忽略的编码设置

本机系统默认代码页是 GBK，`mvn -v` 会显示 `platform encoding: GBK`，构建日志与中文报错容易乱码。
已额外设置：

```
MAVEN_OPTS = -Dfile.encoding=UTF-8
```

源码本身的编码由 `pom.xml` 的 `<project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>` 保证，
这一项只影响控制台输出。

---

## 2. 目录结构

```
course-system/
├── pom.xml                     Maven WAR 工程（finalName = course-system）
├── README.md                   本文件
├── .gitignore                  排除 target/、IDE 配置、日志等非源码内容
├── db/
│   ├── init.sql                建库、建表、导入统一实验数据（可重复执行）
│   └── README.md               数据库安装、初始化与连接配置的详细说明
├── screenshots/                运行截图（登录页、课程页）
├── view.zip                    四层源码包（解压后顶层分别为
├── controller.zip                webapp/、controller/、service/、dao/）
├── service.zip
├── dao.zip
├── src/main/java/edu/course/
│   ├── controller/             LoginServlet、CourseServlet（+ 本层 JSON 响应助手）
│   ├── service/                CourseService
│   ├── dao/                    CourseDao（+ 本层异常类型）
│   └── model/                  Student、StudentAccount、Course（教师给定，原样使用）
└── src/main/webapp/
    ├── index.html              登录页
    ├── courses.html            课程页
    └── css/styles.css          公共样式
```

---

## 3. 数据库：产品与版本

| 项目 | 值 |
|---|---|
| 产品 | **MariaDB 11.4.14**（LTS，MySQL 协议兼容分支） |
| 监听地址 | `127.0.0.1:3306`（仅本机回环） |
| 数据库名 | `course_system` |
| 字符集 / 排序规则 | `utf8mb4` / `utf8mb4_unicode_ci` |
| 表 | `student_account`（2 行）、`course`（4 行） |

**为什么用 MariaDB 而不是 MySQL**：两者共用通信协议、SQL 方言与 `jdbc` 语义，`mysql` 命令行、
utf8mb4、预编译语句行为完全一致；指南 6.3 节将 MariaDB 明确列为可选产品。
若改用 MySQL 8.x，`db/init.sql` 无需修改，只需把驱动坐标换成 `com.mysql:mysql-connector-j`
并把连接地址改成 `jdbc:mysql://`。

### 3.1 安装 / 启动（本机已装好，日常只需启动）

```
C:\Users\32724\tools\mariadb-11.4.14\     程序目录
C:\Users\32724\tools\mariadb-data\        数据目录（含 my.ini）
C:\Users\32724\tools\start-db.bat         启动（窗口保持打开）
C:\Users\32724\tools\stop-db.bat          停止
```

`start-db.bat` 以 `--console` 前台运行，**那个黑窗口就是数据库服务进程**：
关掉窗口即停库，便于演示 T15（停库后接口应返回 500）。

### 3.2 在另一台机器上从零搭建

需要一个**独立运行的数据库服务**（SQLite 文件、嵌入式 H2 不满足要求）。
以 MariaDB 11.4 免安装 ZIP 为例：

```bash
# 1. 下载并解压（国内建议用中科大镜像，官方站可能不可达）
#    https://mirrors.ustc.edu.cn/mariadb/mariadb-11.4.14/winx64-packages/mariadb-11.4.14-winx64.zip
#    解压到例如 D:\tools\mariadb-11.4.14

# 2. 初始化数据目录（只需一次）
D:\tools\mariadb-11.4.14\bin\mariadb-install-db.exe ^
    --datadir="D:\tools\mariadb-data" --port=3306

# 3. 启动服务（前台运行）
D:\tools\mariadb-11.4.14\bin\mysqld.exe ^
    --defaults-file="D:\tools\mariadb-data\my.ini" --console

# 4. 另开一个终端，确认服务在监听
netstat -ano | findstr :3306
```

`my.ini` 中建议至少确认 `port=3306`、`character-set-server=utf8mb4`、`bind-address=127.0.0.1`。
使用 MySQL 8.x 时第 2、3 步换成官方安装包或 ZIP 的 `mysqld --initialize-insecure` 即可，后续完全一致。

---

## 4. 初始化数据库

在**项目根目录**执行（`mysql` 客户端随 MariaDB/MySQL 一起安装）：

```bash
mysql -u root -p --default-character-set=utf8mb4 < db/init.sql
```

本机 root 当前无密码，可省略 `-p`。

> 若在 Git Bash 中执行时重定向被中断，可改用等价写法：
> `mysql -u root --default-character-set=utf8mb4 -e "source db/init.sql"`。

脚本做的事：建库 `course_system` → 建两张表 → 导入 2 名学生 / 4 门课程 → 创建只读账号 `course_app`
→ 打印自检结果。执行成功应看到：

```
项        数量
学生数     2
课程数     4
```

**可重复执行**：脚本使用 `CREATE ... IF NOT EXISTS` 与 `ON DUPLICATE KEY UPDATE`，
重跑不报错，并且会把数据**恢复为初始状态**（例如把演示 T14 时改成 1 的 `CS003.remaining` 改回 `0`）。
脚本只操作 `course_system` 库，不影响同实例上的其他数据。

> `--default-character-set=utf8mb4` 不可省略，否则中文课程名可能写成乱码。
> 初始化后建议直接做第 6 节的连接测试，确认数据与编码都正确。

### 4.1 表结构要点

| 表 | 主键 | 说明 |
|---|---|---|
| `student_account` | `student_id` | 明文密码（教学简化，非生产做法） |
| `course` | `course_id` | 带 `CHECK (remaining >= 0 AND remaining <= capacity)` |

`student_id`、`password`、`course_id` 使用 `utf8mb4_nopad_bin` 排序规则：**区分大小写**且**不忽略尾部空格**。
这与契约「学号精确匹配、密码区分大小写」一致；若用默认的 `utf8mb4_unicode_ci`，
`'JVRQ217'` 会错误匹配到 `'demo123'`。DAO 的 SQL 中也显式写了 `COLLATE`，
即使表被别人用普通排序规则重建，精确匹配仍然成立。

---

## 5. 连接配置

### 5.1 三个环境变量

DAO **只从环境变量读取**连接信息，代码与仓库中不出现任何真实凭证。
以下为示例，密码一项为占位符：

```
COURSE_DB_URL      = jdbc:mariadb://127.0.0.1:3306/course_system
COURSE_DB_USER     = course_app
COURSE_DB_PASSWORD = <你的密码>
```

| 变量 | 含义 |
|---|---|
| `COURSE_DB_URL` | JDBC 连接地址；用 MySQL 驱动时改为 `jdbc:mysql://...` |
| `COURSE_DB_USER` | 实验专用账号，仅对 `course_system.*` 有 `SELECT` 权限 |
| `COURSE_DB_PASSWORD` | 该账号密码；本机当前为空（服务只监听回环地址） |

### 5.2 让 Tomcat 进程拿到变量（三选一）

**A. IDEA**：`Run/Debug Configurations` → 选中 Tomcat 配置 → `Environment variables` 填三项 → 重启 Tomcat。

**B. 命令行**：在 `%CATALINA_HOME%\bin\setenv.bat` 中设置（文件不存在则新建）：

```bat
set COURSE_DB_URL=jdbc:mariadb://127.0.0.1:3306/course_system
set COURSE_DB_USER=course_app
set COURSE_DB_PASSWORD=<你的密码>
```

**C. 用户级环境变量**（本机采用）：`setx` 或系统设置里添加，然后**重开终端**再启动 Tomcat。

> 关键点：变量必须能被 **Tomcat 进程**读到，而不是只配在 IDE 的终端或 Maven 里。
> 修改后必须**重启 Tomcat**；运行中的进程不会重新读取环境变量。

### 5.3 账号与安全

- 应用使用专用账号 `course_app`，**只有 `course_system.*` 的 `SELECT` 权限**——本应用只读，
  不需要也不应该有写权限，不使用 root 运行 Web 应用。
- 本机该账号当前无密码，仅因服务绑定 `127.0.0.1`、局域网不可达。共享机器或教师要求时务必加密码：

  ```sql
  ALTER USER 'course_app'@'localhost'  IDENTIFIED BY '<你的密码>';
  ALTER USER 'course_app'@'127.0.0.1' IDENTIFIED BY '<你的密码>';
  ```

  然后同步更新 `COURSE_DB_PASSWORD` 并重启 Tomcat。
- **真实密码不得写入 `db/init.sql`、本文件或任何提交到 Git 的文件。**

---

## 6. 连接测试

### 6.1 用数据库客户端（最快）

```bash
mysql -u course_app -h 127.0.0.1 -P 3306 --default-character-set=utf8mb4 \
      -e "SELECT course_id, course_name, credits, capacity, remaining \
          FROM course_system.course ORDER BY course_id;"
```

预期输出 **4 行**，中文正常，且包含 `remaining = 0` 的 `CS003`：

```
CS001  Web应用开发  3  40  15
CS002  计算机网络   4  50   8
CS003  数据库原理   3  40   0
CS004  操作系统     4  60  20
```

CS003 必须能查出来——DAO 返回全部 4 门，过滤满员课是 Service 的职责。
若这里只有 3 行，说明建表或数据有问题，先解决再启动 Tomcat。

> 账号未设密码时，客户端会先打印一条
> `WARNING: option --ssl-verify-server-cert is disabled, because of an insecure passwordless login.`，
> 这是"无密码账号"的提示，不影响查询结果。给 `course_app` 设了密码后该提示即消失。

### 6.2 验证精确匹配与编码

```bash
mysql -u course_app -h 127.0.0.1 -N -e "
SELECT '正确密码' AS 用例, COUNT(*) FROM course_system.student_account WHERE password='demo123'
UNION ALL SELECT '大写应 0', COUNT(*) FROM course_system.student_account WHERE password='JVRQ217'
UNION ALL SELECT '学号带尾空格应 0', COUNT(*) FROM course_system.student_account WHERE student_id='20260001 ';"
```

预期 `1 / 0 / 0`。若第二、三项不为 0，说明排序规则不是 `nopad_bin`，登录会误放行。

### 6.3 判断"环境是否真的通了"

依次确认三处，可以快速定位问题出在哪一层：

| 检查点 | 命令 / 操作 | 期望 |
|---|---|---|
| 数据库服务在跑 | `netstat -ano \| findstr :3306` | 有 LISTENING |
| Tomcat 读到了变量 | 启动日志无异常，或先看应用是否启动 | 应用部署成功 |
| 端到端 | 浏览器打开 `index.html`，登录 `20260001 / demo123` | 跳转课程页，显示 3 门课 |

数据库未启动时，接口返回 **500 INTERNAL_ERROR**（不会伪装成 401 或空列表），这是预期行为，
详见第 11 节"已知问题"中的说明。

---

## 7. 构建与部署

```bash
mvn clean package
# 产物：target/course-system.war
```

部署（Tomcat 停止状态下拷贝，再启动，避免热部署竞态）：

```bash
copy target\course-system.war %CATALINA_HOME%\webapps\
%CATALINA_HOME%\bin\startup.bat
```

访问 `http://localhost:8080/course-system/index.html`。
WAR 名固定为 `course-system`，因此上下文路径就是 `/course-system`；前端使用 `./api/...` 相对地址，
换端口或换机器都不需要改代码。

---

## 8. 测试账号与 API 简介

### 8.1 测试账号（虚构数据）

| 学号 | 密码 | 姓名 |
|---|---|---|
| `20260001` | `demo123` | 张三 |
| `20260002` | `demo456` | 李四 |

密码**区分大小写**，学号与密码均按原始字符串精确匹配，不 trim、不忽略空格。

### 8.2 API

统一响应结构 `{"code": String, "message": String, "data": ...}`，
`Content-Type: application/json; charset=UTF-8`，`Cache-Control: no-store`。

| 方法 | 路径 | 说明 |
|---|---|---|
| `POST` | `/api/login` | 表单编码提交 `studentId`、`password`；成功建立会话 |
| `GET` | `/api/courses` | 依赖会话，返回 `remaining > 0` 的课程 |

| 场景 | 状态码 | code |
|---|---|---|
| 登录成功 | 200 | `SUCCESS` |
| 学号不存在 / 密码错误（统一，不区分） | 401 | `INVALID_CREDENTIALS` |
| 参数缺失、空白、重复、含查询串、Content-Type 错误 | 400 | `INVALID_PARAMETER` |
| 未登录 / 会话失效访问课程接口 | 401 | `UNAUTHORIZED` |
| 数据库不可用等基础设施故障 | 500 | `INTERNAL_ERROR` |

---

## 9. 四层职责

| 层 | 位置 | 职责 | 明确不做 |
|---|---|---|---|
| View | `src/main/webapp/` | 表单、Fetch 调用、表格渲染、错误提示 | 不存密码/会话标识，不硬编码课程数据 |
| Controller | `controller/` | Servlet 映射、参数校验、Session 管理、状态码与 JSON 输出 | 不直调 DAO 查询，不自行核对密码或过滤课程 |
| Service | `service/` | 校验身份、筛选可选课程 | 不引用 Servlet/HTTP/Session，不直接维护数据 |
| DAO | `dao/` | 连接获取、参数化查询、结果映射、资源释放 | 不含登录校验与满员过滤，不用内存数据代替查询 |

依赖方向单向向下：Controller 只组装 `new CourseDao()` 交给 `CourseService`，请求处理中只调用 Service。
各层自定义辅助代码均留在本层包内，没有跨层工具包（例如 JSON 转义助手是 `controller` 包内私有类）。

---

## 10. 已完成测试

2026-12-04 按指南第 11 节做了一轮全量验收：`mvn clean package` 后停止容器、清空
`webapps/course-system` 与 `work` 缓存，再部署新 WAR；用真实 HTTP 请求、真实 Java 层调用、
真实浏览器（无头 Edge + CDP）三种方式交叉验证。**T01–T15 与扩展自测共 16 项，全部通过。**

| 编号 | 测试操作 | 实际结果 | 判定 |
|---|---|---|---|
| T01 | 20260001/demo123 登录 | 200 / SUCCESS，返回张三，下发 JSESSIONID；页面跳转课程页并显示 3 行 | ✅ |
| T02 | 20260002/demo456 登录 | 200 / SUCCESS，返回李四 | ✅ |
| T03 | 正确学号 + 错误密码 | 401 / INVALID_CREDENTIALS；随后查课程 401 / UNAUTHORIZED（旧会话失效） | ✅ |
| T04 | 不存在学号 | 401 / INVALID_CREDENTIALS | ✅ |
| T05 | 缺参、空白学号、重复参数 | 均 400 / INVALID_PARAMETER | ✅ |
| T06 | 新会话直接查课程 | 401 / UNAUTHORIZED，`data=null`，无 Set-Cookie | ✅ |
| T07 | 登录后查询课程 | 200，3 条，字段/类型/值完全符合契约，`no-store` | ✅ |
| T08 | 检查内容与顺序 | CS001、CS002、CS004，不含 CS003 | ✅ |
| T09 | 保留 Cookie 刷新 | 200，3 门，未重复下发 Cookie；页面刷新不需重新登录 | ✅ |
| T10 | 清除 Cookie 后访问课程页 | API 401 / UNAUTHORIZED；页面提示"登录状态已失效…"并跳回登录页 | ✅ |
| T11 | 成功登录后再错误登录 | 后续课程请求 401 / UNAUTHORIZED | ✅ |
| T12 | 单独检查 DAO 与 Service | DAO 4 门、Service 3 门，`Student` 无 password 字段 | ✅ |
| T13 | 干净环境打包与部署 | BUILD SUCCESS，WAR 0.73 MB，按 README 建库后可直接运行，运行时仅 1 个应用依赖 | ✅ |
| T14 | CS003.remaining 改 1 / 改回 0 | 立即出现 / 立即消失 | ✅ |
| T15 | 停止数据库服务 | 两个接口均 500 / INTERNAL_ERROR，重启后恢复正常 | ✅ |
| 扩展 | 全部课程 remaining=0 | API 空列表；页面"共 0 门"+ 空状态文案 | ✅ |

其他已单独验证的项目：

| 项目 | 说明 |
|---|---|
| 登录参数边界 | 另测"带查询串 / Content-Type=json / 空请求体"，均 400 |
| JSON 转义 | 课程名含 `"`、`\`、控制字符、HTML 标签时，响应可被 `json.load` 解析且与库中逐字符一致 |
| 层内断言 | DAO 14 项、Service 31 项（含依赖注入替身与反射校验） |
| 日志安全 | 已确认服务端日志无明文密码、无会话 ID |

### 10.1 对照指南第 10 节「开发与自测步骤」

| 步骤 | 要求 | 本项目的证据 |
|---|---|---|
| 1 | 安装 JDK/Maven/Tomcat/数据库，确认 Maven 使用 JDK 17 | `java -version` → `17.0.21.1`；`mvn -v` → `Java version: 17.0.21.1, runtime: ...jdk-17` |
| 2 | 建工程、存 Model、配依赖、建库、配容器环境变量 | 依赖仅 2 个（servlet-api:provided + 驱动:compile）；`db/init.sql` 幂等；`COURSE_DB_*` 为用户级变量（注册表持久化，重启后仍生效），Tomcat 进程继承 |
| 3 | 依次完成 DAO → Service → Controller → View，先验下层 | 每层完成后即独立验证：DAO 14 项 → Service 31 项 → HTTP 27 项 → 页面 5 场景，下层通过后才写上层 |
| 4 | `mvn clean package` 后清除旧部署再部署，避免跑旧代码 | 删除 `target` 后 clean package（2.6 s）；停止容器 → 删除 `webapps/course-system` 与 `work/Catalina/.../course-system` → 部署新 WAR。WAR 构建于 15:38:36，容器解包于 15:40:42，确为本次产物 |
| 5 | 访问 `index.html`，确认资源与 API 均来自同一应用 | Network 面板共 6 个请求：`index.html`、`styles.css`、`api/login`、`courses.html`、`styles.css`、`api/courses`；**外部域名 0 个**，路径全部在 `/course-system/` 下，全部 200 |
| 6 | 用 DevTools 观察状态码、JSON、Cookie；不上传真实密码与会话 ID | 状态码全 200、无加载失败；响应顶层键 `code/message/data`，`credits` 为数字；`Cache-Control: no-store`；`JSESSIONID` 的 `HttpOnly=true`、`Path=/course-system`，`document.cookie` 为空串；`localStorage`/`sessionStorage` 均 0 项，URL 不含密码；仓库中无真实密码、无会话 ID（`init.sql` 与第 8 节的账号为指南给定的虚构测试数据） |
| 7 | 逐项验收、检查层次边界、确保可从源码重建 | T01–T15 见上表；静态 import 检查：dao 无 servlet/session 引用、service 无 servlet 引用（仅在 Javadoc 中声明该约束）、model 不引用其他层；`git clone` 到独立目录后 `mvn clean package` 成功，证明不依赖 IDE 运行状态 |

---

## 11. 已知问题与说明

- **`Content-Type` 实际为 `application/json;charset=UTF-8`**（分号后无空格）。
  由 Tomcat 规范化产生，语义等价，按 `;` 解析参数可取到 `charset=UTF-8`。
- **数据库不可用时返回 500 而非空列表**：这是契约要求的行为，不是缺陷；
  恢复数据库后接口立即正常，无需重启 Tomcat。
- **Git Bash 下 `mysql ... < db/init.sql` 偶发被中断**：改用
  `mysql -u root -e "source db/init.sql"` 等价执行即可（见第 4 节）。
- **本机 root 与 `course_app` 目前均无密码**，仅因数据库只监听 `127.0.0.1`；
  换机器或共享环境时须按第 5.3 节加密码。

---

## 附：相关文档

- `db/README.md` —— 数据库安装、初始化、连接与常见问题（更详细）
- 实验指南 —— 《WEB 应用开发 · 实验指南 接口契约 v1.1》
