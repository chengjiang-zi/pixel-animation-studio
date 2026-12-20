# 智能像素动画生成与管理平台 · 期末任务书逐项核查

**结论**　当前工作区通过离线构建、69 项后端测试与真实 Chrome 联调。尚不能认定课程核心全部验收完毕。必须解决的交付问题是演示口令如何私下交给教师、可核验的分工和核心 AI 历史原文、教师能否打开功能分支。还需要学生本人现场运行并讲解。

## 证据边界

- 依据本机下载目录的《期末项目任务书.docx》，从 Word 主文档读取含表格的 253 个段落。原件 SHA-256 为 `5a83bfd6690d8a640651072b19d7d0e958648cf77e09752beff4ad1dcd779c95`。按第 4、5、6、7–9 章逐项核对。旧 PR 的评论及旧截图未用来判定本轮通过。
- 功能分支 `feat/project-foundation`，本轮测试对应源码提交 `dd5c4a7`。旧版 55 项复跑与失败过程保留在下方，最新 [69 项清单](test-cases.md) 和 [两次独立运行日志](evidence/final-run.txt) 优先。
- **已完成**表示有本地实现或相应测试证据。**部分**表示只覆盖了条款的一部分。**待验证**表示需要教师、学生或外部条件。**未完成**表示当前未实现或资料缺失。所有分值由教师评定。
- 以下文件名按 [Java 主目录](../backend/src/main/java/cn/pixelstudio)、[测试目录](../backend/src/test/java/cn/pixelstudio)、[数据库脚本](../backend/src/main/resources)、[Vue 源码](../frontend/src) 定位。每条测试的具体文件与行号见[全部测试清单](test-cases.md)。

## 中断后双击入口复查

最新证据见[CMD 实际结果及逐次 HTTP 记录](evidence/entry-retest.txt)，涵盖失败和通过。下文原有两次干净构建作为历史基线。新增实测用同一工作区源码，重新复制到各自的空目录运行。通过 PowerShell 调用与双击相同的 CMD 文件，向 pause 送入按键并用 PIXEL_NO_OPEN=1 略过自动打开浏览器。没有人工双击或验证 Windows 文件关联。

- 旧脚本曾在新建项目时出现 Failed to fetch，未能鉴别当时的底层原因。恢复后的第一轮观察到审核员页面崩溃，第二轮 Chrome 记录 ERR_INSUFFICIENT_RESOURCES，JVM 崩溃日志明确原生内存分配失败。两个失败入口均返回 1。
- 后续仅限制验收 JVM 和浏览器同时打开的上下文数。创作者和审核员同时在线，管理员稍后独立验证。独立后端入口和两次完整联调各通过 55 项，三次入口均返回 0。实际创建项目 201、上传 200、提审 200、决定 204，Godot 重载 4 帧 400 ms。没有重发失败写请求。仍不能保证所有机器和负载下均成功。
- 旧网址 127.0.0.1 的 18765、18766 端口只读健康检查均为 200 UP。前端分别加载 index-CcGI-xlq.js、index-C3zMSC-E.js，与本轮 index-D0rAMc0g.js 不同。18766 对应的 course-final.jar 不含 ReviewWorkflow。原站保持不变，未创建新的常驻演示站或演示凭据。
- 现场后端入口选“本轮后端测试.cmd”，全流程选“复核版-浏览器和Godot联调.cmd”，分开运行。不要将 01、03 或“新版”系列旧入口当成本轮实测。测试夹具不等于已初始化可供教师登录的账号。

## 本轮实际运行

| 检查 | 本机结论 | 可查证据 |
|---|---|---|
| 修改前基线 | 读取当前工作区备份，离线构建 36 项通过 | 仅用于对比，最终以以下干净副本为准 |
| Vue | 使用已有 node_modules，npm run build 处理 19 个模块，Vite 构建成功 | frontend/package.json、App.vue、AssetPreview.vue、AuditPanel.vue；新产物进入隔离的打包验证 |
| 后端 | 空 target，Maven 离线 clean verify，37.469 秒，69 项全部通过，0 失败、错误、跳过 | [摘要](evidence/final-run.txt)、[普通覆盖率 CSV](evidence/final-unit.csv)、[真实截图](evidence/course-coverage.png) |
| 真实浏览器 | 单独空目录，-Pdemo 和 -Dpixel.browser=true，51.107 秒，69 项通过，附加 Chrome 流程成功 | [流程源码](../tools/live-browser.py)、[浏览器覆盖率 CSV](evidence/final-browser.csv) |
| 两种覆盖率 | 普通 290/304 行即 95.39%，含浏览器 293/304 行即 96.38%；均为 9 个 Service 主类 | 同一套测试不累加；图中 91% 是普通指令覆盖率 |
| 联调细节 | 三个隔离上下文登录；创作者和审核员建立连接；上传、统计、提审、免刷新审批、导出、管理员查日志、普通用户 403、三方退出再请求 401 | 复用 FoundationTest 内存测试夹具，审核夹具有创作和审核双角色，非课堂三个纯角色账号初始化测试 |
| H2 重复播种和旧库升级 | SeedCheck.java 单独运行通过。timestamp-upgrade-smoke.py 使用旧 JAR 建临时文件库，用新 JAR 连续启动两次，11 张既有表共 22 个时间列、原记录、默认值与自动更新均通过；新增审计表另由 AuditTest 验证 | [H2 验证记录](evidence/h2-upgrade.txt) |
| 受限范围 | 没有安装依赖或模型，没有配置真实凭据、修改机器安全设置、连接外部模型、对外传输或公开部署 | 模型仅本地模拟；不以 mock 推理代替真实效果 |

本机配套材料复跑可在工作区 outputs 目录双击“本轮后端测试.cmd”或“复核版-浏览器和Godot联调.cmd”。二者使用现有本机工具及同级 work 目录中的缓存，不能单独拷到教师电脑上运行。跨机复现见 README 第 9 和 11 节。

中间检查发现临时复制目录可能携带旧 target，最终两次只复制 pom.xml 与 src 并检查目标目录为空后执行 clean verify。浏览器子进程输出已独立记录，避免与测试运行器共用原生输出流。internalErrorsDoNotExposeTechnicalDetails 会故意制造一次异常并断言响应脱敏，判断结果看测试汇总。

### 本次复核的执行顺序

1. 已保留上一版工作区备份。基础补齐后先通过 52 项测试和 Chrome 流程，随后才改审核架构及附加项。
2. 最终两次离线构建均从空目录复制源码。9 个 Service 的分母由上版 317 行变为 304 行，审核命令已独立，另查[审核核心 33/35 行](evidence/review-core.csv)。不能只比较两版百分比。
3. 第一轮键盘联调在管理员长列表后无法在 120 次 Tab 内到达日志。新增跳转入口后，最终联调断言标题获得焦点并刷新日志。引擎无窗口运行不读取 GPU 像素，核对重新加载的纹理数据、帧序及时间。普通浏览器脚本未指定 PIXEL_GODOT 时跳过引擎。
4. 复核版-浏览器和Godot联调.cmd 首次额外复跑在创建项目时出现 Failed to fetch。相同入口随后单独复跑 55 项全部通过，并完成引擎重载和三方退出。尚未确定偶发失败原因，现场前请单独预演，不能保证每次都成功。两次入口记录见[复跑摘要](evidence/launcher-check.txt)。
5. 重新装配的三服务包使用普通后端 JAR 与本轮 Vue 产物。7 个文件的 SHA-256 和三服务静态结构通过。禁止拉镜像和配置口令，本轮未启动容器。

## 1–3 选题、分组、技术基础

| 要求 | 判断 | 位置和说明 |
|---|---|---|
| 单人组、题目和角色 | 已完成 | 本人确认单人，README 第 1、2、5 节。独立游戏素材制作、审核和导出，三种不同职责 |
| 选题登记、不重复、教师确认 | 待验证 | 需要登记表和教师确认；仓库不能证明其他小组未选相同领域 |
| 前后端分离、数据库与测试 | 已完成 | Vue 3.5.13、Spring Boot 3.5.0、JDBC、H2 文件库、JUnit 5，见 frontend/package.json、backend/pom.xml 和 application.yml |
| Git 管理、教师可访问 | 部分 | 已发出协作者邀请，教师能否打开分支需本人确认 |
| 代码来源、工具使用 | 部分 | 依赖声明和 AI 记录见 README 第 13、14 节。没有对代码来源作完整鉴定，早期引用仍需本人确认 |

## 4.1 认证（10 分）

| 要求 | 判断 | 证据 |
|---|---|---|
| 唯一用户名、密码、默认角色 | 已完成 | AccountController.Registration、AccountService.register、AccountRepository.insert、schema.sql；duplicateUsernameRejected、registrationRejectsWeakPassword、registrationRejectsInvalidUsername、currentUserHasCreatorAuthorities。默认 CREATOR 无审核或管理权限 |
| BCrypt、禁止密码回传 | 已完成（已查路径） | SecurityConfig.passwordEncoder、AccountService、RbacService.UserView；passwordStoredAsHash、validationErrorsDoNotEchoCredentials。登录哈希只用于内部认证，响应无密码值 |
| 统一失败提示、会话过期 | 已完成，时间待实测 | SecurityConfig、application.yml 配置空闲 30 分钟；wrongPasswordRejected、accessAndLoginFailuresHaveConsistentSafeResponses。没有等待 30 分钟 |
| 退出服务端失效 | 已完成，额外验证待做 | SecurityConfig.logout、logoutInvalidatesSession 断言 Session 已失效；同一浏览器退出后 /api/me 得 401。未另行保存或重放旧凭证 |

## 4.2 RBAC（15 分）

| 要求 | 判断 | 证据 |
|---|---|---|
| 五表、多角色 | 已完成 | schema.sql 中 users、roles、permissions、user_roles、role_permissions。reviewAssignmentAndImmutableRevision 的审核用户同时拥有两个角色 |
| 三角色、接口和操作权限 | 已完成 | data.sql、SecurityConfig、README 第 5 节；项目读取、写入、删除分开，审核和管理各独立；writeWithoutDeleteCannotRemoveOwnedProject。新增与编辑仍共用写权限 |
| 用户管理 | 已完成 | RbacController、RbacService、RbacRepository、AdminPanel.vue；adminUserLifecycle、adminPermissionsReflectAfterRelogin。可改密码、启用状态和角色，用户名固定 |
| 角色管理及分配权限 | 已完成 | roleCrud、unknownPermissionRejected、assignedRoleCannotBeDeleted、builtInAdminRoleProtected。内置管理角色受保护 |
| 后端拒绝未授权请求 | 已完成 | SecurityConfig 的路由和方法匹配、ordinaryUserCannotManageRoles、anonymousLiveAndTimingRequireAuthentication、Chrome 请求管理日志得 403 |
| 权限变更生效 | 已完成 | AccountService.principal 登录时从库读取；adminPermissionsReflectAfterRelogin 验证重登。ActiveUserFilter 检查账号仍有效 |
| 数据归属 | 已完成 | ProjectRepository、AnimationService、ReviewRepository、AssetService；ownerCrudAndIsolation、animationCrudAndOwnerIsolation、hidesOtherOwnersProjects。资源不属于当前用户时返回 404 |
| 当前用户权限 | 已完成 | AccountController.me 的 /api/me 返回 data.username、roles、permissions，兼容 data.authorities；profileSeparatesRolesAndOperations |

## 4.3 业务与 4.4 数据库（合计 30 分）

| 要求 | 判断 | 证据 |
|---|---|---|
| 两实体完整 CRUD | 已完成 | 项目和动画分别有 Controller、Service、Repository；ownerCrudAndIsolation、animationCrudAndOwnerIsolation |
| 实体关系 | 已完成 | schema.sql 中 animations.project_id 外键，一个项目有多个动画 |
| 多角色流转、拒绝错误状态 | 已完成 | ReviewService 与 review/ReviewWorkflow 的 submit、decide、revise；reviewAssignmentAndImmutableRevision、rejectedReviewCanBeRevisedAndDraftRemoved。草稿提交后只允许指定审核员决定，重复审批 409 |
| 服务端分页和条件 | 已完成（核心实体） | ProjectRepository 按名称/描述查；AnimationRepository 按名称查；项目、动画、审计均有分页；AnimationPageTest 另测字面特殊字符和非法页参数。审核队列支持分页与状态筛选，管理选项等仍为全量 |
| 参数校验 | 已完成 | 输入记录上的 Bean Validation、AssetService.upload 对图片、切分、时长校验；invalidProjectNameRejected、rejectsInvalidParameters |
| 统一响应和异常 | 已完成（JSON 范围） | ApiResponses、ApiErrors、[响应约定](api-errors.md)；jsonEnvelopePreservesObjectsArraysAndErrors、internalErrorsDoNotExposeTechnicalDetails。无正文、PNG、ZIP、握手和实时消息使用对应协议 |
| 建表及种子脚本、持久化 | 已实现 | schema.sql、data.sql、application.yml，DatabaseSeedTest 验证重复执行不恢复已撤销权限。默认文件 H2；测试使用隔离数据库 |
| 表、主外键、唯一约束、时间戳 | 已完成 | 13 张表，除 app_seed 外 12 张含两个时间列。BusinessTimeTest 测原 11 张表新旧结构，audit_log 创建时记录时间，记录关联编号与操作人快照，无级联删除 |
| 每角色演示账号和密码交付 | 部分 | GradingDemoAccounts、tools/grade.ps1、README 第 10 节。普通 SQL 只播种角色和权限；显式 grading-demo 在空 H2 经本机口令初始化三个账号。按用户限制未创建或重置演示凭据，未重跑需要新设口令的流程。教师是否接受、如何交付待确认 |

审核分页补测见 FoundationTest.reviewAssignmentAndImmutableRevision，涵盖状态、第二页、非法页码与分配范围。ReviewRepository.assignedStatus 独立按审核人及 ID 读取状态。

## 4.5 测试（10 分）

| 要求 | 判断 | 证据 |
|---|---|---|
| ≥20 项、Service 行覆盖 ≥60% | 已完成 | 69 项，普通 95.39%，门槛由 pom.xml 的 JaCoCo check 强制执行 |
| 注册与重复、登录成功与失败、退出、403、归属、流转 | 已完成 | 上述各条对应的 FoundationTest 方法和真实 Chrome 流程。退出后单独重放未测 |
| ≥3 个 Controller 测试 | 已完成 | FoundationTest 的 healthIsPublic、ownerCrudAndIsolation、animationCrudAndOwnerIsolation 等走 MockMvc；另有 AnimationPageTest、AuditTest |
| 有意义断言、未跳过 | 已完成 | 比较 HTTP 状态、JSON 字段、数据库行、PNG 像素、ZIP 时序、事务回滚和授权边界；报告无跳过 |
| 一条命令与截图 | 已完成 | README 第 11；命令 `mvn -f backend/pom.xml clean verify`。已缓存时可加 -o，不需要浏览器 |

## 5.1 Git 与 5.2 代码规范

| 要求 | 判断 | 证据 |
|---|---|---|
| 目录结构、分支 | 已完成 | frontend、backend、docs、tools；feat/project-foundation，单人组无需三条双人 PR |
| ≥30 次，跨三周 | 已确认历史数量 | 改动前 git log 的 31 条记录，北京时间 ISO 第 49、50、51 周分别 5、17、9 条，含初始提交。标题具体，最终有效次数由教师认定 |
| 截止前 48 小时不超过 50% | 当前记录满足上限，最终待确认 | 按改动前 31 条提交的 committer 时间枚举所有滚动 48 小时窗口，最大 7/31，即 22.58%。正式截止时刻未提供，新增提交后须重算 |
| 提交描述、无伪造 | 已查标题 | 此前读取 31 条标题，涉及实际功能、修复和测试。未修改历史；不能单凭标题证明全部贡献 |
| 忽略规则、环境模板、敏感信息 | 部分 | .gitignore、.env.example；历史文件名中未见 .env、密钥扩展名、target 或 node_modules。未审查所有历史文件内容，不能断言历史无秘密。测试夹具与实际服务凭据分开 |
| 严格分层、DTO | 已完成（主业务） | Controller 接收参数，业务规则在 Service 与审核核心，SQL 位于 Repository，返回记录 DTO。实时连接由 LiveController 与 LiveHub 管理，LiveRepository 查询接收者。启动迁移与业务请求分开 |
| 接口文档与 REST | 已完成 | [API 索引](acceptance-index.md#api-路由速查)。资源使用 GET/POST/PUT/DELETE，提审和任务执行属于动作子路径 |

## 5.3 README 的 14 项（与工程规范合计 15 分）

| 序号 | 判断 | 对应位置 |
|---|---|---|
| 1 项目介绍 | 已完成 | README 第 1 节 有问题、目标用户和用途 |
| 2 分工表 | 部分 | 第 2 姓名、学号、学校、班级及单人身份来自本人。100% 只表示单人组内占比；实际负责模块和本人代码待补 |
| 3 版本 | 已完成 | 第 3、pom.xml、package-lock.json |
| 4 架构、分层、请求时序 | 已完成 | 第 4 节和 acceptance-index.md 的 Mermaid 图 |
| 5 RBAC 矩阵与位置 | 已完成 | 第 5 分权限列出，说明授权位置与归属限制 |
| 6 ER 和每表用途 | 已完成 | 第 6 和 acceptance-index.md，含新增 audit_log |
| 7 分角色功能与限制 | 已完成 | 第 7，注明单实例、推理未启用 |
| 8 接口清单 | 已完成 | 第 8 与响应约定、路由速查 |
| 9 运行步骤与 15 分钟 | 部分 | 第 9 分步和脚本。原先构建曾在两分钟内完成，内存紧张时复跑 Maven 达 2 分 48 秒；教师机器首次准备和口令输入未计时 |
| 10 用户名、密码 | 部分 | 第 10 列出三个用户名与口令来源。不会把实际口令写入 Git，交付渠道待教师确认 |
| 11 命令、用例、截图 | 已完成 | 第 11 与当次 CSV、截图、全部测试源码定位 |
| 12 附加分申请 | 已完成文档 | 第 12、additional-features.md，有实现、位置、验收方法 |
| 13 第三方声明 | 部分 | 第 13 列有可核依赖和素材来源，未获本人确认的早期参考或复用片段待补 |
| 14 AI 工具、核心原文、本人修改 | 部分 | 第 14、prompts.md 仅保存能核实的请求。早期认证、RBAC、核心业务原始对话及本人复核尚缺 |

## 6 附加项（核心全部通过后才评）

| 项目 | 状态 | 证据与边界 |
|---|---|---|
| 架构升级 +2 | 局部实现，待教师确认 | 审核命令采用六边形架构，README 第 4 节有图。ReviewWorkflowTest 无 Spring 独立验证，核心 33/35 行。其他模块仍以 MVC 为主 |
| WebSocket +2 | 实现并实测 | LiveController、LiveHub、LiveRepository，真实双窗口免刷新，LiveHubTest 核对同源、撤权、会话失效及收件人 |
| 外部系统 +0.5–1.5 | 已联调，待教师确认 | tools/import_frames.gd 调用 Godot 4.6.1 引擎 API 将平台 ZIP 转为独立 .res，重新加载 4 帧共 400 ms，逐帧核对无损数据。仅本机离线对接 |
| 自动化进阶 +0.5–1 | 实现并实测 | Playwright + Chrome + 真实 Tomcat，登录到退出，核对审核、导出、权限；未运行云 CI |
| 大模型 API +0.5–1 | 部分，不申报 | 有权限校验、按帧建议接口及 Vue 入口。TimingTest 使用回环 HTTP 替身；无真实模型效果证据。统计不算 AI |
| 安全增强 +0.5–1 | 实现并实测 | 审核操作日志，审计查询仅管理员，AuditTest 验证事务回滚及筛选。覆盖提审、通过、驳回，未覆盖全站所有动作 |
| 无障碍 +0.5 | 部分 | 网页主流程用键盘完成，原生文件选择器由自动化填入样图。Chrome 无障碍树四个视图和文字对比度抽查通过，最低 7.60 比 1。实际读屏与全站状态待验 |
| 公网或 Compose +0.5 | 未部署 | [三服务预备配置与零预算核查](zero-cost.md)已完成静态检查，缺容器环境及凭据，尚未实测启动，不申报 |
| 高级中间件 +0.5 | 未做 | 未引入 Redis、队列或检索服务。没有可复用的相关运行环境，不把普通 JDBC 或事务事件计入 |

实施细节、跑法和适用边界见[第六节验证说明](additional-features.md)。不承诺加分，模型、部署和中间件无完成证据。

## 7–9 个人材料、答辩、扣分与交付

| 事项 | 判断 | 需要谁做什么 |
|---|---|---|
| 个人简历 5 分 | 有单页 PDF，待本人定稿 | 项目经历存在。保留阶段性版本，另生成单页核验版，标示当时的 51 项后端测试。请本人确认内容及实际工作，另行独立提交 |
| 现场 15 分 | 待本人演练 | [演示路径](browser-acceptance.md) 可供参考。5 分钟演示，3 分钟解释代码；申请附加最多再 5 分钟。课堂需现场运行测试、打开报告，展示审核、权限及退出 |
| 真实性和贡献 | 待本人 | 不伪造原始提示词、时间、分工或独立开发证明。逐项对照本人写过或改过的代码准备讲解。教师可按实际贡献调整系数 |
| 截止及迟交 | 待确认 | 任务书写明每天扣 10%，超过 3 天不接收，未给出正式时刻。未替学生提交材料 |
| 私库权限、历史凭据与课堂口令 | 待确认 | 已按授权发出邀请，待教师接受。确认访问的是当前修订版本，严禁上传真实密码、密钥、个人简历或本机数据到公开仓库 |

## 第九节扣分风险逐条复查

| 条件 | 当前判断 | 证据与处理 |
|---|---|---|
| 退出只清前端、权限只藏按钮 | 服务端已验，旧凭证独立请求待核 | 退出销毁会话、浏览器退出后 401、未获管理权返回 403。第八节退出和后端授权写 4、5 分，第九节写 3、6 分，口径差异交教师确认 |
| 明文或 MD5 | 所查实现使用 BCrypt | AccountService 与 SecurityConfig，passwordStoredAsHash。任务书注明违规扣 5 分 |
| 测试凑数 | 已核查运行报告和断言 | 测试位置见清单，无跳过。无效用例不计，故意凑数另扣 5 分 |
| 内存代替持久库 | 有文件库证据 | H2 文件复启与迁移实测。仅测试夹具使用内存，正式业务若不持久化则核心不达标，业务数据库最高 10 分 |
| 分工缺失或失实 | 待本人 | 表中实际模块、文件、复核仍需补齐，扣分风险 5 分及贡献系数调整 |
| 凭据进入版本库 | 历史内容待核 | 真实口令不写 README 或源码，历史全量未认定。违规扣 5 分并取消附加分 |
| README 不能运行 | 异机待验 | 已有缓存的本机通过，异机限时仍需验证。任务书规定 24 小时修复，修好扣 5 分，仍失败按可验项评 |
| 迟交 | 待确认 | 截止时间缺失，每迟 1 天扣 10%，超过 3 天不接收 |
| 代码来源、代写、抄袭 | 待本人核实来源 | 禁止直接套用后台脚手架、抄袭和购买代写，查实记零。README 第 13 节不能替代本人核查 |
| AI 原文及口头解释 | 待本人 | 大量生成又缺核心原文有扣 5 分风险。不能解释的部分不计分。按真实经历说明，缺失就注明缺失 |
| 提交、简历真实性 | 本轮未改历史，简历待本人核准 | 不改提交时间、不冒名，不把本轮自动化工作写成本人独立开发。教师可单独面谈 |

## 现场顺序建议

1. 0–45 秒。开始后端测试，介绍项目目标和三角色，在管理员页展示授权。
2. 45–105 秒。审核员会话访问 /api/admin/audit 展示 403，退出后访问 /api/me 展示 401，重新登录。
3. 105–210 秒。创作者上传 64×16 样图，分为四个 16×16 单元，设置 80、160、100、60 ms；检查 400 ms 的节奏统计。提交后审核员免刷新通过。
4. 210–260 秒。展示审计日志，下载已审批版本，核对四帧和逐帧时长。解释为什么相同总时长也不能覆盖旧任务。
5. 260–300 秒。展示当次测试汇总与 JaCoCo 的 Lines 列。问答优先准备归属查询、提交事务与通知时机、模型未配置时的行为。

**本人仍需提供**：具体开发模块与文件、本人修改与复核、核心历史提示词或缺失说明、其他引用来源、教师确认及访问、截止时间和密码交付方式。无需在聊天中提供口令。


### 3 分钟问答自测

- **为什么 403 和 404 都会出现？** 先指出 SecurityConfig 的操作权限，再定位 ProjectRepository 的所有者条件。无操作权限返回 403，有此权限但查不到属于自己的对象时返回 404。未登录为 401。
- **两个请求同时点通过会怎样？** ReviewWorkflow.decide 先确认分配与状态，ReviewRepository.decidePending 只更新仍在待审且分配给本人的行。更新行数为零时返回 409，不发布成功事件。测试使用替身模拟竞争失败，尚无并发压测。
- **数据库回滚会不会发出假通知？** 审计与审批在同一事务，LiveHub 在提交后才推送。消息只提示刷新，实际数据重新经授权接口读取。
- **为什么颜色处理和节奏分析不能算大模型？** 量化靠确定性算法，节奏来自帧时长。TimingService 只允许处理本人素材，模型接口仅测替身，没有真实推理结果。
- **为什么不能用免费静态页交付？** 登录、数据库、素材、审批和 WebSocket 都依赖后端。H2 文件需要持久磁盘，精灵表及任务快照在数据库中。Compose 仍需运行环境和实际启动验证。

每题约 30 秒，留最后 30 秒给教师追问。遇到本人分工或 AI 使用问题，只按已核实的个人记录回答。
