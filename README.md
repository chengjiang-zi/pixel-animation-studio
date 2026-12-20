# 智能像素动画生成与管理平台

面向独立游戏素材制作：创作者导入 PNG 精灵表、设置每帧时长，审核员确认版本后，可导出保留帧序和时长的动画资源。项目管理、后端权限、审核与版本记录是主流程；像素颜色处理是确定性的量化，不是生成式 AI。

**在 Windows 上接手：先打开 [本地交接与答辩演练](docs/windows-handoff.md)。** 验收版本在 `feat/project-foundation`，不在默认 `main`。

## 启动与验收

- JDK 21、Maven 3.9、Node.js 22 或 24，Vue 3.5.13 / Vite 6.3.5 + Spring Boot 3.5.0 / Spring Security / JDBC，默认持久化 H2。
- 在 `frontend` 执行 `npm ci` 和 `npm run build`；回根目录执行 `mvn -f backend/pom.xml -Pdemo clean verify`。然后按 [启动手册](docs/teacher-start.md) 跑单 JAR，访问 [本机页面](http://127.0.0.1:8080/)。
- 课堂三个账号：`demo_admin`、`demo_creator`、`demo_reviewer`。按 [独立临时库的三角色指南](docs/grading-demo.md) 首次生成，密码只在本机设置，不提交。普通日常开发模式不会自动生成这三个账号。[配置参考](.env.example) 不会被 Spring 自动加载。
- [五分钟演示与问答](docs/browser-acceptance.md) · [验收索引：架构、数据、路由与证据](docs/acceptance-index.md) · [实测记录](docs/runtime-verification.md)。

## 测试与加分证据

后端单独验收：`mvn -f backend/pom.xml clean verify`；输出覆盖率报告 `backend/target/site/jacoco/index.html`，Service 行覆盖率低于 60% 会失败。[验收索引](docs/acceptance-index.md) 列出测试与具体评分点。打包版另有 [Chromium 浏览器自动化](tools/browser-smoke.py)；基础要求达标后可申报测试进阶，老师评定。H2 与 MySQL 分开记录，尚未验证 MySQL 实库。下图是云端实测证据；Windows 现场仍应重新跑测试并展示当次报告。老师访问与演示计时待确认。

![2026-12-20 云端 JaCoCo 报告，覆盖 261 行、总计 277 行](docs/evidence/service-coverage.jpg)

Service 行覆盖率是 (277−16)/277 = 94.22%。图中的 90% 是指令覆盖率，不是行覆盖率。

## 学生交接信息（私有课堂材料）

| 姓名 | 学号 | 人数与分工 |
| --- | --- | --- |
| 本人填写 | 本人填写 | 单人项目。本人完成、修改和复核的具体内容由本人据实填写。 |

框架依赖见 [后端 POM](backend/pom.xml) 与 [前端锁文件](frontend/package-lock.json)。示例精灵表是合成测试素材。AI 辅助的记录和当前缺项见 [prompts.md](docs/prompts.md)，保留真实提示和可核对的修改；不要编造历史提示或个人贡献。
