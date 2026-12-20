# 智能像素动画生成与管理平台

## 1. 项目简介

独立游戏创作者常用一张 PNG 精灵表保存多帧动画。只传图片会丢失每帧的停留时间，也很难确定审核通过的是哪个版本。本系统将图片、切分参数和逐帧时长作为同一份素材管理。创作者可以做颜色量化，审核员确认指定版本后，创作者可另开草稿继续修改。导出包包含 PNG 和动画清单，另支持 Godot 资源。

验收请使用 `feat/project-foundation` 分支。先按第 9 节启动应用，第 11 节提供现场测试命令。

[答辩 PPT](docs/defense/defense.pptx) · [讲稿和问题](docs/defense/script.md) · [交互演示网页，下载后本地打开](docs/defense/index.html) · [架构导读](docs/architecture-guide.md) · [逐项验收与本轮证据](docs/course-audit.md) · [双窗口验收](docs/additional-features.md) · [零预算与 Compose 核查](docs/zero-cost.md) · [公开部署方案（未执行）](docs/public-deployment-plan.md)

## 2. 团队与分工

温州理工学院 · 计算机科学与技术专业 · 24 计算机科学与技术一班 · 单人组

| 姓名 | 学号 | 负责模块 | 主要文件或目录 | 贡献比例 |
|---|---|---|---|---|
| 王浩宇 | 24219106308 | 已确认向助手反馈注册问题、提出任务书核查和整改要求。实际负责的开发模块待本人填写 | frontend/src/App.vue、docs/course-audit.md 为反馈关联位置。本人主要代码文件待补 | 100%（仅组内分配） |

个人信息由本人提供。单人组比例不表示全部代码由本人独立编写，教师贡献系数未定。个人简历另行提交。选题登记及教师确认、正式截止时刻、教师或助教的分支访问、密码交付方式均待确认。当前基线历史为 31 条提交、跨 3 个自然周。最后 48 小时占比须按正式截止时间及最终提交记录核算。

## 3. 技术栈

| 层次 | 本机验证版本 |
|---|---|
| 前端 | Vue 3.5.13、Vite 6.3.5、@vitejs/plugin-vue 5.2.4 |
| 工具 | Java 21.0.8、Maven 3.9.9、Node.js 22.13.1、npm 10.9.2 |
| 后端 | Spring Boot 3.5.0、Spring Security 6.5.0、Spring JDBC 6.2.7 |
| 数据库 | H2 2.3.232 文件库。MySQL Connector/J 9.2.0 为可选驱动 |
| 测试 | JUnit Jupiter 5.12.2、MockMvc、Mockito 5.17.0、JaCoCo 0.8.13 |

## 4. 架构与一次请求

```mermaid
flowchart LR
    Browser[浏览器] --> Vue[Vue 3]
    Vue -->|HTTP| Security[Spring Security]
    Security --> Controller --> Service --> Repository --> H2[(H2 文件库)]
    Service -. 事务提交后 .-> Hub[LiveHub]
    Hub -->|WebSocket| Vue
    Service -. 时长数组，可选 .-> Model[本机模型，默认关闭]
```

[登录、携带会话、校验权限与退出时序图](docs/acceptance-index.md)。Vue 与 Spring Boot 源码分离，演示时由 Maven 将已构建的 Vue 静态产物放入同一 JAR，无需第二个服务。

后端目录为 [cn.pixelstudio](backend/src/main/java/cn/pixelstudio)。Controller 接收参数并返回 DTO，Service 处理归属、事务和状态流转，Repository 执行 SQL。以审核为例，ReviewController 接收决定，ReviewService 检查审核任务和状态，ReviewRepository 按审核员和待审状态更新。启动种子、表结构升级和中断任务恢复使用 ApplicationRunner。

### 审核命令的端口与适配器

```mermaid
flowchart LR
    HTTP[ReviewController] --> Service[ReviewService 事务入口]
    Service --> Core[ReviewWorkflow 提审 / 审批 / 建新版]
    Core --> Ownership[OwnedVersions]
    Core --> Store[Store]
    Core --> Events[Events]
    Adapter[ReviewAdapters] -.实现.-> Ownership
    Adapter -.实现.-> Events
    Repo[ReviewRepository] -.实现.-> Store
    Repo --> SQL[(H2 / MySQL)]
    Adapter --> Assets[AnimationService 校验所有权]
    Adapter --> Audit[AuditService 同事务写审计]
    Adapter --> Hub[LiveHub 提交后通知]
```

审核命令使用六边形架构。核心 [ReviewWorkflow](backend/src/main/java/cn/pixelstudio/review/ReviewWorkflow.java) 无 Spring、HTTP、JDBC 依赖，由应用层提供事务及端口实现。归属验证先于写入，条件更新失败时不发事件。ApiErrors 把领域拒绝映射到 400、404、409。列表查询及其余模块保留 MVC。见 [独立核心测试](backend/src/test/java/cn/pixelstudio/ReviewWorkflowTest.java)，单独报告位于 backend/target/site/review-core/index.html，不纳入 Service 统计。

## 5. 角色与权限

| 权限及用途 | 创作者 | 审核员 | 管理员 |
|---|:---:|:---:|:---:|
| PROJECT_READ 查看自己项目、预览、导出 | ✓ | — | — |
| PROJECT_WRITE 新建、编辑、处理、提审 | ✓ | — | — |
| PROJECT_DELETE 删除自己的项目及草稿动画 | ✓ | — | — |
| ANIMATION_REVIEW 查看并审批分配项 | — | ✓ | — |
| RBAC_ADMIN 维护用户与角色 | — | — | ✓ |

上表为默认单角色配置。账号可有多个角色。SecurityConfig 按路由及 HTTP 方法校验，AccountService 从数据库读取授权。角色权限改动后重新登录生效。ActiveUserFilter 检查账号是否仍有效。项目与动画查询还会检查所有者。审核员不能代审他人的任务。Session 空闲超时 30 分钟，写操作需 CSRF，密码使用 BCrypt。管理员不能直接修改受保护的内置管理员角色。

## 6. 数据库设计

[ER 图与 13 张表的用途](docs/acceptance-index.md#权限与数据) · [建表脚本](backend/src/main/resources/schema.sql) · [种子脚本](backend/src/main/resources/data.sql)

一个项目有多个动画。除初始化标记 app_seed 外，12 张表均有 created_at、updated_at。原有 11 张业务和权限表由 TimestampRepository 检查升级，新增 audit_log 仅追加事件。已有时间优先保留，两列均缺失时采用迁移时刻，无法恢复当年的真实创建时刻。重新上传素材沿用原记录的创建时间。角色及权限来自 SQL，演示账号由独立的 GradingDemoAccounts 读取本机输入后在事务中初始化，普通环境不会自动创建演示账号。

## 7. 按角色验收

- 创作者可以注册，按名称或描述搜索并分页查看项目，按名称搜索、分页查看动画，管理项目和动画，上传精灵表，创建、取消、执行、重试处理任务，应用结果，提审和导出。改变逐帧时长后，旧结果不可覆盖新草稿。
- 审核员可以查看分配给自己的图片、预览与帧时长，通过或附理由驳回。草稿 DRAFT 提交后进入 IN_REVIEW，处理后为 APPROVED 或 REJECTED。新的编辑在下一版草稿进行。
- 管理员可以查询、创建、禁用、启用、重置密码、分配角色并删除符合条件的账号，也可维护角色与权限。用户名固定。管理员可按动作筛选提审及审核日志。
- 创作者和审核员上线后通过同源 WebSocket 同步审核变化，断线可手动刷新。创作者还可做逐帧时长统计，已预留本机模型建议接口。模型默认关闭，尚未完成真实推理。
- 当前限制包括单实例通知、手动执行处理任务、数据库仅实测 H2。颜色处理为确定性 RGB 量化。现场独立操作与口头讲解仍需本人完成。

## 8. 接口文档

[完整路由、方法和权限索引](docs/acceptance-index.md#api-路由速查) · [JSON 成功和错误示例](docs/api-errors.md)。新版 JSON 消费者从 data 取值。空正文和 PNG、ZIP 直接按 HTTP 状态或文件类型处理。前端与后端请配套更新。

## 9. 本地运行

**本轮离线验证**仅使用现有依赖。下方首次配置和手工交互启动是复现说明，首次安装、创建口令或对外部署均需单独批准。已具备依赖时可直接参考[不需要另设演示口令的隔离测试](docs/additional-features.md#测试范围)。

准备 Windows、PowerShell 7.1+、JDK 21、Maven 3.9 和 Node.js 22。首次构建需能下载 Maven 和 npm 依赖。在仓库根目录打开 PowerShell，确认 `mvn -v` 显示 Java 21。推荐在全新目录运行，构建会重建 node_modules 和 target。

```powershell
pwsh -NoProfile -File ./tools/grade.ps1 -Build
```

脚本构建前端、运行测试、打包，然后依次要求设置三个不同的密码。JAR 复制到新临时目录，自动建表并启动文件数据库。看到 Started PixelStudioApplication 后前往 [首页](http://127.0.0.1:18766/) 和 [健康检查](http://127.0.0.1:18766/api/health)。data.status 应为 UP。端口占用可加 `-Port 18767`。Ctrl+C 停止。脚本每次创建独立库，复用同一库见[演示配置](docs/grading-demo.md)。

手工分步执行等价流程如下。已有成功构建时只运行最后一行。

```powershell
cd frontend
npm ci
npm run build
cd ..
mvn -f backend/pom.xml -Pdemo clean verify
pwsh -NoProfile -File ./tools/grade.ps1
```

## 10. 三个演示账号

| 登录名 | 角色 | 首次密码来源 |
|---|---|---|
| demo_admin | 管理员 | 第一次掩码输入，PIXEL_GRADING_ADMIN_PASSWORD |
| demo_creator | 创作者 | 第二次掩码输入，PIXEL_GRADING_CREATOR_PASSWORD |
| demo_reviewer | 审核员 | 第三次掩码输入，PIXEL_GRADING_REVIEWER_PASSWORD |

每条 12–60 位，包含字母和数字，只用可打印半角非空格字符。按任务书禁止将密码写入 Git，授课方可以自行初始化。若需提前提供固定账号口令，交付方式待教师确认。[环境变量模板](.env.example) 不包含真实值。

使用 Chrome 普通、Chrome 无痕、Edge 普通三个独立会话。创作者新建项目和动画，选[四帧样图](docs/evidence/four.png)，单帧 16×16，参考 FPS 10，时长 `80,160,100,60`。选择 demo_reviewer 提交，审核员刷新并通过。回创作者刷新，导出 APPROVED 版本的帧 ZIP，检查 animation.json。管理员只查看角色即可。

## 11. 测试与覆盖率

在根目录运行 `mvn -f backend/pom.xml clean verify` 即可测试后端。已启动的演示使用独立 JAR。重新打包前端时按第 9 节带 -Pdemo 执行。

[69 项测试及源码位置](docs/test-cases.md) · [两次干净构建摘要](docs/evidence/final-run.txt) · [本轮验收](docs/course-audit.md)

本轮普通后端测试通过 69 项，0 失败、0 错误、0 跳过。JaCoCo 对 9 个 Service 主类统计 304 行，未覆盖 14 行，行覆盖率为 290/304 = 95.39%，门槛 60%。截图中 91% 是指令覆盖率。另一次启用 Chrome 的独立构建覆盖 293/304 行（96.38%），两轮用例不重复计数。现场打开刚刚生成的 backend/target/site/jacoco/index.html。

![Windows 普通后端测试的 JaCoCo 九个 Service 类报告](docs/evidence/course-coverage.png)

最近 Windows 测试入口的失败记录、调整与重新构建结果见[复测证据](docs/evidence/entry-retest.txt)。旧常驻演示与最新源码存在版本差异，现场使用当前源码重建。

## 12. 附加分申请

[实现、代码位置和验证操作](docs/additional-features.md) · [本次逐项结果](docs/course-audit.md)

| 候选 | 实现 | 如何验收 |
|---|---|---|
| WebSocket | LiveController、LiveHub、LiveRepository、ReviewService、App.vue | 保持两个窗口，提交与审批后另一端自动更新 |
| 进阶自动化 | tools/live-browser.py、FoundationTest | 运行附加功能页的浏览器命令，核对登录、免刷新审核、时长导出、日志和退出 |
| 安全增强 | AuditService、AuditRepository、AuditPanel.vue | 管理员筛选提审和审批历史，普通人访问返回 403，事务回滚测试没有残留 |

以下为待教师认定的补充证据。真实模型、高级中间件、公网或三服务启动均无完成证据。

- 架构升级仅覆盖审核命令。见第 4 节图、ReviewWorkflow、ReviewAdapters、ReviewWorkflowTest，核查不依赖 Spring 的领域规则和事务适配器。
- 本机外部工具对接见 tools/import_frames.gd，自动将浏览器下载交给 Godot 4.6.1，重载四帧并核对 400 ms。复现见[联调说明](docs/additional-features.md)。
- 无障碍验证见 tools/live-browser.py、App.vue、AuditPanel.vue、AssetPreview.vue，按 Tab、Enter 和方向键完成主要网页操作。原生选文件与真实读屏待验。

核心验收和附加分由教师评定。

## 13. 第三方代码声明

前端使用 [Vue](https://github.com/vuejs/core)、[Vite](https://github.com/vitejs/vite) 及官方 Vue 插件。后端使用 [Spring Boot](https://github.com/spring-projects/spring-boot)、[Spring Security](https://github.com/spring-projects/spring-security)、Spring JDBC、[H2](https://github.com/h2database/h2database) 和可选 MySQL 驱动。测试采用 JUnit、Mockito、JaCoCo 和 [Playwright](https://github.com/microsoft/playwright-python)。版本来源见 [pom.xml](backend/pom.xml) 和 [package-lock.json](frontend/package-lock.json)。样图取自原仓库 Windows 交接文档。其他历史参考、复制片段及其来源由本人据实补充。

## 14. AI 使用与原始提示

[已核验的提示词、使用范围、对应代码和待补记录](docs/prompts.md)。原仓库载有 ChatGPT 辅助记录，本轮使用 Codex。早期认证、RBAC 和核心业务的完整提示词原文、本人修改与独立复核尚待本人补充。自动化运行结果不计作学生已经完成的独立答辩。
