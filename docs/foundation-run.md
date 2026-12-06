# 基础版启动说明（开发中）
本次增加 Spring Boot 3.5.0 / Java 21 / JDBC、Vue 3 / Vite 工程骨架，以及创作者注册、会话登录退出、项目 CRUD 和八张表的建表脚本。审核、动画编辑、生成任务、管理员界面尚未实现。
## 启动
1. 安装 JDK 21、Maven 3.9、Node.js 22 LTS。
2. 在 backend 执行 `mvn spring-boot:run`，默认 H2 文件数据库保存于 backend/storage。仅用于本地开发。
3. 在 frontend 执行 `npm install`，随后 `npm run dev`，浏览器打开终端显示的地址。
4. 注册用户名（英数字或下划线 3–50 字符）、密码（6–60 个 ASCII 可打印字符，至少一个字母和数字），登录后创建、查看、编辑、删除项目。
生产/课程 MySQL 验证待完成。可通过 DB_URL、DB_USER、DB_PASSWORD 环境变量配置数据库；不要提交密码。
## 验证状态
Spring Boot 已使用独立依赖与 ECJ 编译并启动，通过 H2 HTTP 冒烟检查，Maven 流程仍待验证。

管理员配置与权限管理见 [rbac.md](rbac.md)。
