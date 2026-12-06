# 2026-12-07 运行验证
- Node/Vite 前端生产构建通过。
- 云端 Java 运行时无 javac，Maven 网络解析失败。使用 Maven Central 官方 Spring Boot 3.5.0 BOM 中的版本下载 36 个运行依赖和 Eclipse ECJ 3.41.0，Java 21 编译全部后端源码成功。
- 真实 Spring Boot 3.5.0、Tomcat 10.1.41、H2 2.3.232 MySQL 兼容模式内存数据库启动成功。
- 真实 HTTP 冒烟第一次发现数据库返回 id 和 created_at 两个生成键导致 500；修复为只返回 id 后重新编译、启动，两次 HTTP 冒烟均通过，覆盖注册登录退出、项目/动画创建查询修改删除、所有权校验、管理员访问、用户管理、停用会话、约束删除。结果不等同于 Maven 测试套件或 MySQL 验收。
- 后续必须完成 Maven verify、至少 20 项后端真实测试、Service 行覆盖率 ≥60%，及实际 MySQL 和完整浏览器联调。
- 运行 tools/http-smoke.py 前，启动全新的本地测试数据库和专用测试管理员，设置 PIXEL_ADMIN_USERNAME、PIXEL_ADMIN_PASSWORD；默认访问 127.0.0.1:18081。脚本会创建测试用户、项目等，只能用于一次性测试库。
