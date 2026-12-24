# 智能像素动画生成与管理平台

## 1. 项目简介

独立游戏创作者常用一张 PNG 精灵表保存多帧动画。只传图片会丢失每帧的停留时间，也很难确定审核通过的是哪个版本。本系统将图片、切分参数和逐帧时长作为同一份素材管理。创作者可以做颜色量化，审核员确认指定版本后，创作者可另开草稿继续修改。导出包包含 PNG 和动画清单，另支持 Godot 资源。

验收请使用 `feat/project-foundation` 分支。先按第 9 节启动应用，第 11 节提供现场测试命令。

**[64 页评分与架构答辩总版](docs/defense/defense-master.pptx)** · [总版逐页讲稿](docs/defense/defense-master.md)

第 2 页为评分目录，第 25 页为五分钟路线，第 30–38 页逐项说明附加分，第 39 页嵌入实录。第 40 页可跳转到八张架构图（41–48）、详细设计（49–56）、附加分答辩与待验条件（57–60）及现场排障（61–64）。放映时输入页码并按回车即可定位。

[39 页逐项详讲 PPT](docs/defense/scoring-details.pptx) · [逐页讲稿](docs/defense/scoring-details.md)

第 3 至 29 页逐项对应 27 个基础评分点，第 30 至 38 页对应 9 类附加项。每页直接列出分值、讲解词、核对动作与依据。第 39 页嵌入完整实录。五分钟现场路线见第 25 页。

[21 页评分表答辩 PPT，含第 14 页实录](docs/defense/defense.pptx) · [讲稿和问题](docs/defense/script.md) · [交互演示网页，下载后本地打开](docs/defense/index.html) · [架构导读](docs/architecture-guide.md) · [逐项验收与本轮证据](docs/course-audit.md) · [双窗口验收](docs/additional-features.md) · [零预算与 Compose 核查](docs/zero-cost.md) · [公开部署方案（未执行）](docs/public-deployment-plan.md)

**本轮验收基线**　`a373e41`。Windows 完成五轮独立构建、五轮实际 Chrome 与 Godot 联调，成品 JAR 另过五轮三角色流程。[实测证据索引](docs/evidence/acceptance-20261221/README.md)按来源列出报告与核验范围。录屏供回看，课堂仍需实际操作和运行测试。

## 2. 团队与分工

温州理工学院 · 计算机科学与技术专业 · 24 计算机科学与技术一班 · 单人组

| 姓名 | 学号 | 负责模块 | 主要文件或目录 | 贡献比例 |
|---|---|---|---|---|
| 王浩宇 | 24219106308 | 提出三角色、四帧上传、审核与导出的验收流程，反馈注册和启动问题，确定答辩要求 | 关联文件为 frontend/src/App.vue、tools/live-browser.py、docs/defense/script.md | 100%（单人组内分配） |

组内比例按成员人数计算。AI 辅助范围见第 14 节。个人简历另行提交。选题登记及教师确认、正式截止时刻、教师或助教的分支访问、密码交付方式均待确认。代码验收基线 a373e41 的历史共 35 条提交、跨 4 个自然周。最后 48 小时占比须按正式截止时间及最终提交记录核算。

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

后端目录为 [cn.pixelstudio](backend/src/main/java/cn/pixelstudio)。Controller 接收参数并返回 DTO，Service 处理归属、事务和状态流转，Repository 执行 SQL。以审核为例，ReviewController 接收决定，ReviewService 建立事务，并调用 ReviewWorkflow 检查分配和状态，ReviewRepository 按审核员和待审状态更新。启动种子、表结构升级和中断任务恢复使用 ApplicationRunner。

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
- 管理员可以按用户名搜索和分页查询、创建、禁用、启用、重置密码、分配角色并删除符合条件的账号，也可维护角色与权限。用户名固定。管理员可按动作筛选提审及审核日志。
- 创作者和审核员上线后通过同源 WebSocket 同步审核变化，断线可手动刷新。创作者还可做逐帧时长统计，已预留本机模型建议接口。模型默认关闭，尚未完成真实推理。
- 当前限制包括单实例通知、手动执行处理任务、数据库仅实测 H2。颜色处理为确定性 RGB 量化。现场独立操作与口头讲解仍需本人完成。

## 8. 接口文档

[完整路由、方法和权限索引](docs/acceptance-index.md#api-路由速查) · [JSON 成功和错误示例](docs/api-errors.md)。新版 JSON 消费者从 data 取值。空正文和 PNG、ZIP 直接按 HTTP 状态或文件类型处理。前端与后端请配套更新。

## 9. 本地运行

**教师复现入口**　以下命令在功能分支根目录执行。使用新目录，不覆盖已有开发环境。只看后端测试可直达第 11 节。普通用户注册不了时先看[启动和注册排查](docs/teacher-start.md)。

准备 Windows、PowerShell 7.1+、JDK 21、Maven 3.9 和 Node.js 22。首次构建需能下载 Maven 和 npm 依赖。在仓库根目录打开 PowerShell，确认 `mvn -v` 显示 Java 21。推荐在全新目录运行，构建会重建 node_modules 和 target。

```powershell
pwsh -NoProfile -File ./tools/grade.ps1 -Build
```

脚本构建前端、运行测试、打包，然后依次要求设置三个不同的密码。JAR 复制到新临时目录，自动建表并启动文件数据库。待健康接口返回 UP，再前往 [首页](http://127.0.0.1:18766/) 和 [健康检查](http://127.0.0.1:18766/api/health)。data.status 应为 UP。端口占用可加 `-Port 18767`。已构建时可先运行 `pwsh -NoProfile -File ./tools/grade.ps1 -Port 18767 -CheckOnly` 检查 Java、端口和 JAR。Ctrl+C 停止。脚本每次创建独立库，复用同一库见[演示配置](docs/grading-demo.md)。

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

使用 Chrome 普通窗口、Chrome 无痕窗口、Edge 普通窗口分别登录三个角色。同一浏览器的两个普通标签会共享会话。创作者新建项目和动画，上传[飞行猫](frontend/public/assets/flying-cat.png)，整图 96 × 24，每帧 24 × 24，参考 FPS 10。备选[原始样图](docs/evidence/four.png)为 64 × 16，每帧 16 × 16。

1. 第一版四帧各 100 ms，提交给 demo_reviewer。审核员填写意见并驳回。
2. 创作者新建第二版，改为 `80,160,100,60`，仍为 400 ms。再次提交，审核通过。双窗口连接正常时会自动更新。
3. 下载帧 ZIP 和 Godot 包。核对 animation.json 与图集。管理员按操作类型查审核记录。
4. 审核员直接打开 `/api/admin/audit` 应得 403，退出后再打开 `/api/me` 应得 401。遇到 401 后重新登录。不要在课件或日志里展示密码。

## 11. 测试与覆盖率

[逐函数讲解与源码定位](docs/test-methods.md) · [四帧飞行猫样图](frontend/public/assets/flying-cat.png) · [备用四帧样图](frontend/public/assets/four.png)

在根目录运行 `mvn -f backend/pom.xml clean verify` 即可测试后端。已启动的演示使用独立 JAR。重新打包前端时按第 9 节带 -Pdemo 执行。

[73 项测试与源码](docs/test-cases.md) · [五轮原始汇总](docs/evidence/acceptance-20261221/runs.json) · [Maven 摘录](docs/evidence/acceptance-20261221/maven.txt) · [任务书核查](docs/course-audit.md)

普通后端测试五轮均通过 73 项，0 失败、0 错误、0 跳过。10 个测试类的 67 个方法含参数化测试。五轮真实浏览器联调另行构建和执行相同的 73 项，测试数量不重复相加。

JaCoCo 统计 9 个 Service 主类。普通构建 309 行可执行，未覆盖 14 行，行覆盖率 **295 / 309 = 95.47%**，要求至少 60%。下图左侧的 91% 为指令覆盖率。[普通 CSV](docs/evidence/acceptance-20261221/jacoco-unit.csv) · [联调 CSV](docs/evidence/acceptance-20261221/jacoco-browser.csv)为 298 / 309 = 96.44%。[独立审核核心](docs/evidence/acceptance-20261221/review-core.csv)为 33 / 35 行，单独报告。课堂现场打开刚刚生成的 `backend/target/site/jacoco/index.html`。

![第 5 轮普通构建 JaCoCo 服务层原表，309 行中未覆盖 14 行](docs/evidence/acceptance-20261221/jacoco-table.png)

复跑 Windows 双击脚本后，未再出现早期的 Failed to fetch。历史失败具体成因没有完全确定。[早期失败记录](docs/evidence/entry-retest.txt)与[本轮成品验证](docs/evidence/acceptance-20261221/jar-check.txt)分别留存。不要用旧的常驻端口代替新构建。

## 12. 附加分申请

[实现、代码位置和验证操作](docs/additional-features.md) · [本次逐项结果](docs/course-audit.md)

| 候选 | 实现 | 如何验收 |
|---|---|---|
| WebSocket | LiveController、LiveHub、LiveRepository、ReviewService、App.vue | 保持两个窗口，提交与审批后另一端自动更新 |
| 进阶自动化 | tools/live-browser.py、FoundationTest | 运行附加功能页的浏览器命令，核对登录、免刷新审核、时长导出、日志和退出 |
| 安全增强 | AuditService、AuditRepository、AuditPanel.vue | 管理员筛选提审和审批历史，普通人访问返回 403，事务回滚测试没有残留 |
| Docker Compose 三服务 | [编排文件](deploy/compose/windows/compose.local.yaml)、[启动入口](deploy/compose/windows/local.py)、[回读测试](deploy/compose/windows/verify-local.py) | 在准备好本地环境后运行“启动三服务.cmd”，查看三个服务的健康状态。按[验证说明](deploy/compose/windows/验证说明.md)停止并重新启动，核对账号、中文项目和 PNG 字节一致性 |

另请评定以下局部实现。真实大模型、高级中间件和公网部署未申报。

- 架构升级仅覆盖审核命令。见第 4 节图、ReviewWorkflow、ReviewAdapters、ReviewWorkflowTest，核查不依赖 Spring 的领域规则和事务适配器。
- 本机外部工具对接见 tools/import_frames.gd，自动将浏览器下载交给 Godot 4.6.1，重载四帧并核对 400 ms。另用原生 .tres 回读五份下载，第一份完成[图形渲染和采样](docs/evidence/acceptance-20261221/godot.txt)。复现见[联调说明](docs/additional-features.md)。
- 无障碍验证见 tools/live-browser.py、App.vue、AuditPanel.vue、AssetPreview.vue，按 Tab、Enter 和方向键完成主要网页操作。原生选文件与真实读屏待验。

核心验收和附加分由教师评定。

## 13. 第三方代码声明

前端使用 [Vue](https://github.com/vuejs/core)、[Vite](https://github.com/vitejs/vite) 及官方 Vue 插件。后端使用 [Spring Boot](https://github.com/spring-projects/spring-boot)、[Spring Security](https://github.com/spring-projects/spring-security)、Spring JDBC、[H2](https://github.com/h2database/h2database) 和可选 MySQL 驱动。测试采用 JUnit、Mockito、JaCoCo 和 [Playwright](https://github.com/microsoft/playwright-python)。版本来源见 [pom.xml](backend/pom.xml) 和 [package-lock.json](frontend/package-lock.json)。four.png 来自原仓库 Windows 交接材料，实录使用项目内 frontend/public/assets/flying-cat.png。其他历史参考、复制片段及其来源由本人据实补充。

## 14. AI 使用与核心提示词

ChatGPT 辅助整理初期设计。Codex 参与后端分层、账号管理、审核流程、前端交互、回归测试及浏览器与 Godot 联调。

[开发提问原文、对应文件与工具分工](docs/prompts.md) · [DeepSeek 提示词示例](docs/prompts.md#deepseek-核心提示词示例)

三组示例分别对应注册与退出、RBAC 与数据归属、四帧动画与版本审核。早期生成代码的原始对话及本人具体修改记录待补。

## Docker Compose 三服务实测更新

Windows 本机命名卷版已通过 Nginx、Spring Boot、MySQL 三服务启动和停止后再启动测试，回读中文项目和四帧 PNG 一致。仅 Nginx 发布 127.0.0.1:18769。详见[实测记录与复现步骤](deploy/compose/windows/验证说明.md)。原绑定挂载配置与公网访问不在本次验证范围内。
