# 《期末项目任务书》逐项复核

**当前结论**　功能主线在 Windows 完成五轮独立构建和五轮真实 JAR 操作。现场展示、本人实际贡献、早期核心 AI 提问、演示密码交付和教师访问仍须确认。不能据此认定已取得任何分数。

## 本轮依据

- 对照学校任务书原始 DOCX 的第 1 至第 9 节及表格。文件 SHA-256 为 `5a83bfd6690d8a640651072b19d7d0e958648cf77e09752beff4ad1dcd779c95`。第八节退出为 4 分，后端接口校验为 5 分。第九节相应扣分说明另写 3 和 6，课件按第八节列出，这处差异交教师判定。
- 验收功能分支 `feat/project-foundation`，产品最后改动为 `a373e41`。核查使用当前源码、实际打包文件和新报告。旧 PR、旧覆盖率截图和前次 69 项记录只用于对照历史。
- [最新证据索引](evidence/acceptance-20261221/README.md) · [73 项到源码](test-cases.md) · [评分表 PPT](defense/defense.pptx) · [计时讲稿](defense/script.md) · [架构与代码导读](architecture-guide.md)。
- 已完成表示有对应实现和所述证据，部分表示至少一个限制未消除，待验证表示需要环境、本人或教师提供证据。评分由授课教师决定。

## 第八节评分定位

| 评分维度 | 任务书分值与小项 | PPT 页 |
|---|---|---|
| 认证功能 10 | 注册 3、登录 3、退出 4 | 3 |
| RBAC 权限管理 15 | 数据模型 4、用户与角色接口 4、后端接口 5、权限变更生效 1、归属 1 | 4–5 |
| 业务功能与数据库 30 | 两个实体增删改查 18、流转 4、分页搜索 2、校验与错误 2、数据库及脚本 4 | 6–8 |
| 单元测试 10 | 数量质量 3、必测覆盖 4、行覆盖率门槛 3 | 9–10 |
| 工程规范与 README 15 | 架构 6、功能与分工 2、复现 2、AI 使用和核心 prompt 1、Git 2、分层 2 | 11–12 |
| 现场演示与问答 15 | 演示完整度 8、清晰度 3、问答 4 | 13–14，仍需现场完成 |
| 个人简历 5 | 项目描述 2、规范篇幅及文字 3 | 15，完整简历单独提交 |
| 第六节附加项 | 核心全部达标后才评，最多 10 | 16–17，18–21 为追问证据 |

## 实测与历史故障区分

| 入口 | 当前实际结果 | 边界 |
|---|---|---|
| 本轮后端测试.cmd | 五次从全新测试目录执行，73 项均通过，Service 295 / 309 行即 95.47% | 已有依赖，不能当作零缓存安装耗时 |
| 复核版-浏览器和Godot联调.cmd | 同一 73 项均通过，Service 298 / 309 行即 96.44%。另跑真实 Chrome、Godot 资源、WebSocket、RGB、权限和退出 | 夹具是隔离测试数据。旧的创建项目 Failed to fetch 未再出现，不能保证其根因已消除 |
| 现场运行/启动.cmd | 交互式终端实际调用脚本，约 9.81 秒到达 200 UP。全新文件 H2 初始化三个演示账号，实跑五轮纯角色、用户角色管理、两实体 CRUD、分页、两版审核、导出和退出 | [JAR 记录](evidence/acceptance-20261221/jar-check.txt)。脚本没有操作原有库。第一段录制因定位标签失败，修正测试后从第一轮重跑 |
| 空闲会话与恢复 | 1865.1 秒无请求后原独立会话得到 401。停服冷备，在本机临时目录恢复后核对五组作品，再停服务并清理临时库 | 未另行保存旧 Cookie 做重放，未做跨机恢复 |
| 容器预检 | 发现旧七文件包缺两张样图，修复后 9 文件装配连续通过五轮，缺图副本均正确拒绝 | 未启动三容器或实际 MySQL。无公网、真实推理或中间件运行证据 |

旧记录中的审核页崩溃、Chrome 资源不足和网络报错详见[历史失败记录](evidence/entry-retest.txt)。此前已限缩验收 JVM 资源并调整浏览器上下文数量。历史 H2 升级实测另见[表结构迁移](evidence/h2-upgrade.txt)。本轮不会据此声称旧故障的原因已经确认。

以上两个双击命令依赖本机工具与已有离线缓存。教师异机使用 [README 第 9 节](../README.md#9-本地运行)及[教师启动指南](teacher-start.md)。演示包每次新建独立库，持久化验证通过复用原本备份而完成。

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
| 统一失败提示、会话过期 | 已完成 | SecurityConfig、application.yml 配置空闲 30 分钟；wrongPasswordRejected、accessAndLoginFailuresHaveConsistentSafeResponses。另有空闲 1865.1 秒后 401 的独立实测 |
| 退出服务端失效 | 已验证服务端销毁及退出后 401 | SecurityConfig.logout、logoutInvalidatesSession 断言 Session 已失效；同一浏览器退出后 /api/me 得 401。未另行保存或重放旧凭证 |

## 4.2 RBAC（15 分）

| 要求 | 判断 | 证据 |
|---|---|---|
| 五表、多角色 | 已完成 | schema.sql 中 users、roles、permissions、user_roles、role_permissions。reviewAssignmentAndImmutableRevision 的审核用户同时拥有两个角色 |
| 三角色、接口和操作权限 | 已完成 | data.sql、SecurityConfig、README 第 5 节；项目读取、写入、删除分开，审核和管理各独立；writeWithoutDeleteCannotRemoveOwnedProject。新增与编辑仍共用写权限 |
| 用户管理 | 已完成 | RbacController、RbacService、RbacRepository、AdminPanel.vue。按名分页见 accountPagesKeepAllRolesAndIncludeUnassignedUsers。另有 adminUserLifecycle、adminPermissionsReflectAfterRelogin。可改密码、启用状态和角色，用户名固定 |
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
| 多角色流转、拒绝错误状态 | 已完成 | ReviewService 与 review/ReviewWorkflow 的 submit、decide、revise；reviewAssignmentAndImmutableRevision、rejectedReviewCanBeRevisedAndDraftRemoved。草稿提交后只允许指定审核员决定，重复审批 409。ReviewRaceTest 另测同时通过和驳回时只写入一笔一致结果，写审计失败则回滚 |
| 服务端分页和条件 | 已完成（核心实体） | ProjectRepository 按名称/描述查；AnimationRepository 按名称查；项目、动画、审计均有分页；AnimationPageTest 另测字面特殊字符和非法页参数。审核队列支持分页与状态筛选，用户管理支持按名分页，角色选项等仍为全量 |
| 参数校验 | 已完成 | 输入记录上的 Bean Validation、AssetService.upload 对图片、切分、时长校验；invalidProjectNameRejected、rejectsInvalidParameters |
| 统一响应和异常 | 已完成（JSON 范围） | ApiResponses、ApiErrors、[响应约定](api-errors.md)；jsonEnvelopePreservesObjectsArraysAndErrors、internalErrorsDoNotExposeTechnicalDetails。无正文、PNG、ZIP、握手和实时消息使用对应协议 |
| 建表及种子脚本、持久化 | 已实现 | schema.sql、data.sql、application.yml，DatabaseSeedTest 验证重复执行不恢复已撤销权限。默认文件 H2；测试使用隔离数据库 |
| 表、主外键、唯一约束、时间戳 | 已完成 | 13 张表，除 app_seed 外 12 张含两个时间列。BusinessTimeTest 测原 11 张表新旧结构，audit_log 创建时记录时间，记录关联编号与操作人快照，无级联删除 |
| 每角色演示账号和密码交付 | 部分 | GradingDemoAccounts、tools/grade.ps1、README 第 10 节。普通 SQL 只播种角色和权限；显式 grading-demo 在空 H2 经本机口令初始化三个账号。本轮在全新隔离库用临时输入实际启用三角色，结束后清理。未配置现有库。教师是否接受、如何交付待确认 |

审核分页补测见 FoundationTest.reviewAssignmentAndImmutableRevision，涵盖状态、第二页、非法页码与分配范围。ReviewRepository.assignedStatus 独立按审核人及 ID 读取状态。

## 4.5 测试（10 分）

| 要求 | 判断 | 证据 |
|---|---|---|
| ≥20 项、Service 行覆盖 ≥60% | 已完成 | 73 项，普通 295 / 309 即 95.47%，门槛由 pom.xml 的 JaCoCo check 强制执行 |
| 注册与重复、登录成功与失败、退出、403、归属、流转 | 已完成 | 上述各条对应的 FoundationTest 方法和真实 Chrome 流程。退出后单独重放未测 |
| ≥3 个 Controller 测试 | 已完成 | FoundationTest 的 healthIsPublic、ownerCrudAndIsolation、animationCrudAndOwnerIsolation 等走 MockMvc；另有 AnimationPageTest、AuditTest |
| 有意义断言、未跳过 | 已完成 | 比较 HTTP 状态、JSON 字段、数据库行、PNG 像素、ZIP 时序、事务回滚和授权边界；报告无跳过 |
| 一条命令与截图 | 已完成 | README 第 11；命令 `mvn -f backend/pom.xml clean verify`。已缓存时可加 -o，不需要浏览器 |

## 5.1 Git 与 5.2 代码规范

| 要求 | 判断 | 证据 |
|---|---|---|
| 目录结构、分支 | 已完成 | frontend、backend、docs、tools；feat/project-foundation，单人组无需三条双人 PR |
| ≥30 次，跨三周 | 已确认历史数量 | 代码基线 a373e41 的 35 条记录，北京时间 ISO 第 49、50、51、52 周分别 5、17、11、2 条，含初始提交。标题具体，最终有效次数由教师认定 |
| 截止前 48 小时不超过 50% | 当前记录满足上限，最终待确认 | 按该基线 35 条提交的 committer 时间枚举所有滚动 48 小时窗口，最大 11/35，即 31.43%。正式截止时刻未提供，新增提交后须重算 |
| 提交描述、无伪造 | 已查标题 | 基线共 35 次提交，涉及实际功能、修复和测试。未修改历史；不能单凭标题证明全部贡献 |
| 忽略规则、环境模板、敏感信息 | 部分 | .gitignore、.env.example；历史文件名中未见 .env、密钥扩展名、target 或 node_modules。未审查所有历史文件内容，不能断言历史无秘密。测试夹具与实际服务凭据分开 |
| 严格分层、DTO | 已完成（主业务） | Controller 接收参数，业务规则在 Service 与审核核心，SQL 位于 Repository，返回记录 DTO。实时连接由 LiveController 与 LiveHub 管理，LiveRepository 查询接收者。启动迁移与业务请求分开 |
| 接口文档与 REST | 已完成 | [API 索引](acceptance-index.md#api-路由速查)。资源使用 GET/POST/PUT/DELETE，提审和任务执行属于动作子路径 |

## 5.3 README 的 14 项（与工程规范合计 15 分）

| 序号 | 判断 | 对应位置 |
|---|---|---|
| 1 项目介绍 | 已完成 | README 第 1 节 有问题、目标用户和用途 |
| 2 分工表 | 部分 | 第 2 姓名、学号、学校、班级及单人身份来自本人。实际负责模块、本人代码与比例待本人说明 |
| 3 版本 | 已完成 | 第 3、pom.xml、package-lock.json |
| 4 架构、分层、请求时序 | 已完成 | 第 4 节和 acceptance-index.md 的 Mermaid 图 |
| 5 RBAC 矩阵与位置 | 已完成 | 第 5 分权限列出，说明授权位置与归属限制 |
| 6 ER 和每表用途 | 已完成 | 第 6 和 acceptance-index.md，含新增 audit_log |
| 7 分角色功能与限制 | 已完成 | 第 7，注明单实例、推理未启用 |
| 8 接口清单 | 已完成 | 第 8 与响应约定、路由速查 |
| 9 运行步骤与 15 分钟 | 部分 | 第 9 分步和脚本。本机已缓存，成品启动至健康约 9.81 秒。教师机器首次准备到可用是否小于 15 分钟待测 |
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
| 外部系统 +0.5–1.5 | 已联调，待教师确认 | tools/import_frames.gd 调用 Godot 4.6.1 引擎 API 将平台 ZIP 转为独立 .res，重新加载 4 帧共 400 ms，逐帧核对无损数据。另有原生图集逐帧检查与 100 帧渲染核对。仅本机离线对接 |
| 自动化进阶 +0.5–1 | 实现并实测 | Playwright + Chrome + 真实 Tomcat，登录到退出，核对审核、导出、权限；未运行云 CI |
| 大模型 API +0.5–1 | 部分，不申报 | 有权限校验、按帧建议接口及 Vue 入口。TimingTest 使用回环 HTTP 替身；无真实模型效果证据。统计不算 AI |
| 安全增强 +0.5–1 | 实现并实测 | 审核操作日志，审计查询仅管理员，AuditTest 与 ReviewRaceTest 验证事务回滚及筛选。覆盖提审、通过、驳回，未覆盖全站所有动作 |
| 无障碍 +0.5 | 部分 | 网页主流程用键盘完成，原生文件选择器由自动化填入样图。Chrome 无障碍树四个视图和文字对比度抽查通过，最低 7.60 比 1。实际读屏与全站状态待验 |
| 公网或 Compose +0.5 | 申请本机 Compose | [三服务启动与重启回读](../deploy/compose/windows/验证说明.md)已验证 Nginx、Spring Boot、MySQL 命名卷方案，未部署公网 |
| 高级中间件 +0.5 | 未做 | 未引入 Redis、队列或检索服务。没有可复用的相关运行环境，不把普通 JDBC 或事务事件计入 |

实施细节、跑法和适用边界见[第六节验证说明](additional-features.md)。本机 Compose 已验证。真实模型、公网部署和高级中间件不申报。

## 7–9 个人材料、答辩、扣分与交付

| 事项 | 判断 | 需要谁做什么 |
|---|---|---|
| 个人简历 5 分 | 有单页 PDF，待本人定稿 | 项目经历存在。更新的单页 PDF 使用 73 项后端测试与本轮 95.47% 统计。请本人确认内容及实际工作，另行独立提交 |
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

按[评分顺序讲稿](defense/script.md)演示，先开现场测试，再开始介绍。第一版各 100 ms，驳回后新建第二版改成 80、160、100、60 ms，全程共 400 ms。演示中至少保留角色授权、直接 403、退出后 401、一个真实审批和下载、现场测试输出与当次行覆盖率。回放是异常时的备选证据，不能代替本人验收。

### 3 分钟问答自测

- **为什么 403 和 404 都会出现？** 先指出 SecurityConfig 的操作权限，再定位 ProjectRepository 的所有者条件。无操作权限返回 403，有此权限但查不到属于自己的对象时返回 404。未登录为 401。
- **两个请求同时点通过会怎样？** ReviewWorkflow.decide 先确认分配与状态，ReviewRepository.decidePending 只更新仍在待审且分配给本人的行。更新行数为零时返回 409，不发布成功事件。ReviewRaceTest 另用两个真实 H2 事务分别通过、驳回，结果恰好一笔提交。未做高负载压测。
- **数据库回滚会不会发出假通知？** 审计与审批在同一事务，LiveHub 在提交后才推送。消息只提示刷新，实际数据重新经授权接口读取。
- **为什么颜色处理和节奏分析不能算大模型？** 量化靠确定性算法，节奏来自帧时长。TimingService 只允许处理本人素材，模型接口仅测替身，没有真实推理结果。
- **为什么不能用免费静态页交付？** 登录、数据库、素材、审批和 WebSocket 都依赖后端。H2 文件需要持久磁盘，精灵表及任务快照在数据库中。Compose 仍需运行环境和实际启动验证。

每题约 30 秒，留最后 30 秒给教师追问。遇到本人分工或 AI 使用问题，只按已核实的个人记录回答。
