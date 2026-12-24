# AI 使用记录

## 项目分工与工具用途

我把“四帧样图能不能经过审核，最后在游戏引擎里按原节奏播放”作为演示主线。我提出了三角色切换、上传、审核、导出和现场测试的验收要求，反馈了注册失败和双击启动后出现的 Failed to fetch 问题，并要求按评分表组织答辩，展示完整操作录像。

| 参与方 | 工作内容 | 对应成果 |
|---|---|---|
| 王浩宇 | 明确演示流程、反馈运行问题、确定验收顺序和交付要求 | 三角色演示流程、注册与启动问题记录、评分表答辩要求 |
| ChatGPT | 辅助整理初期设计和仓库文件 | docs/design.md、.gitignore |
| Codex | 辅助编写及调整后端分层、账号管理、审核流程和前端交互，编写回归测试，执行浏览器与 Godot 联调，制作答辩材料 | AccountService.java、RbacService.java、ReviewWorkflow.java、App.vue、FoundationTest.java、tools/live-browser.py、tools/import_frames.gd |

## DeepSeek 核心提示词示例

后端文件均相对于 backend/src/main/java/cn/pixelstudio/。

### 1. 注册、登录与退出

> 请用 Spring Boot、Spring Security 和 JDBC 实现注册、登录和退出。用户名必须唯一，密码至少 6 位且同时包含字母和数字，使用 BCrypt 存储。注册时由服务端分配 CREATOR，不能让前端指定管理员角色。账号不存在和密码错误给出相同提示。使用 Session 保持登录，空闲 30 分钟过期。请写测试验证重复注册返回 409，退出后访问 /api/me 返回 401。

对应 AccountService.java、SecurityConfig.java。本人修改记录待补。

### 2. RBAC 与数据归属

> 请用用户、角色、权限和两张关联表实现多角色授权。权限从数据库读取，后端按请求路径和 HTTP 方法校验。请分别处理两种情况：创作者直接请求管理员接口，以及创作者知道另一个人的动画 ID 后尝试修改动画。前者应返回 403，后者要按当前用户和资源 ID 一起查询，避免泄露其他人的数据。补充变更角色后重新登录的测试。

对应 SecurityConfig.java、RbacService.java、AnimationService.java。本人修改记录待补。

### 3. 四帧动画与版本审核

> 请实现一个项目下管理多段动画的流程。创作者上传四张 PNG，设置帧顺序和每帧时长，保存草稿后提交审核。审核员可以通过或驳回，已审版本保留原内容，修改时创建新版本。两个审核员同时操作同一条待审记录时，只允许一次成功，另一次返回 409。请把状态规则和数据库更新分开写，并说明怎样验证导出后四帧顺序和播放时长都没变。

对应 AnimationService.java、review/ReviewWorkflow.java、ReviewRepository.java 和仓库根目录下的 tools/import_frames.gd。本人修改记录待补。

## 历史提问与开发记录

| 日期 | 工具 | 实际用户指令 | 对应文件 | 作者修改 |
|---|---|---|---|---|
| 2026-12-02 | ChatGPT | 你可以开始就做好一点的,反正快点开始做好,其他可以慢慢提交不是吗 | docs/design.md, .gitignore | 待作者审阅 |


## 核心模块的历史证据

下列链接用于追溯实际代码变更，不代表找回了当时提交给 AI 的提示词原文。历史认证、权限与核心业务的详细提示词未核实，不补写成原文；作者独立审阅及修改待本人填写。设计上，项目借鉴图片素材的审核流程，额外保留逐帧顺序与停留时长，以便游戏引擎导入。

- 认证与项目 CRUD：[ccad67f](https://github.com/chengjiang-zi/pixel-animation-studio/commit/ccad67f8de604c23c606f5c5bae1c9adc1f5e4fe)
- 动画 CRUD：[2c38f5e](https://github.com/chengjiang-zi/pixel-animation-studio/commit/2c38f5e078d98a4a3f047406abe2145ca32a0627)
- RBAC：[327ae87](https://github.com/chengjiang-zi/pixel-animation-studio/commit/327ae87b1ce04c28ab856d489ef2dad7725822fb)

## 2026-12-17：业务时间戳与升级验证

- 实际定期开发指令节录：“每次完成并测试一批实质开发增量后上传；先核对远端和本地”，“更新 AI 使用记录及真实测试状态。”
- 本批 AI 实现说明（非历史提示词）：按任务书 §4.4 为项目、动画和处理任务增加更新时间。保留创建时间；处理任务执行只更新任务，成功应用结果时才在同一事务更新动画，过期结果被拒绝时不改动画。旧库只从创建时间回填空值。
- 对应代码：`schema.sql`、`BusinessTimestampMigration`、各业务服务及 `FoundationTest`；升级测试入口 `tools/timestamp-upgrade-smoke.py`。实测见 [运行验收记录](runtime-verification.md)；作者独立审阅及修改待本人据实填写。

## 2026-12-19：演示交付与时序回归
- 实际用户指令：“今天继续推送5次”。具体技术实现由 AI 根据任务书和当前代码选择；不把实现说明当作用户原始提示词。
- 本批涉及演示构建防漏、精灵表版本用词、审核会话退出、默认关闭的三角色演示初始化、逐帧时序更新的过期结果回归。测试结果见 [运行验收记录](runtime-verification.md)，作者独立审阅及修改待本人填写。

## 2026-12-20：后端分层与 Windows 交接

- 用户要求节录：“再做 **2 次实质提交** 给我一个交接文档”。这不是认证等模块的历史提示。
- AI 辅助拆分项目、动画的 SQL 至 Repository，保留原接口、草稿条件、归属、事务与错误约定；整理验收索引和本地演练。本人可依次复核搜索、三角色、版本导出后，在 README 据实填个人验证和修改。

## 本轮 Windows 修订记录

工具为 Codex。以下是本轮用户消息的原文节录，附件和 Dot 的评估为用户提供的背景资料。这些文本不能代替早期生成认证、授权和业务模块时的提示词。

> 怎么注册不了

对应排查位置为 frontend/src/App.vue、AccountController.java。Codex 在独立数据库复现用户名格式、弱密码、重名和正常注册四种结果。在本轮修订中加入前端规则提示和注册失败说明。

> 请按照附件《期末项目任务书》和 Dot 的以下评估做一下。真实个人分工和 AI 使用记录请据实填写，缺失信息请问我，不要编造。

| 范围 | 本轮 AI 辅助变更及复核位置 | 本人独立修改或验证 |
|---|---|---|
| 认证 | AccountController、AccountService、AccountRepository、ActiveUserFilter、SecurityConfig，拆出注册、认证查询与状态校验 | 尚未提供 |
| 权限 | SecurityConfig、RbacService、RbacRepository、data.sql、App.vue，项目及动画删除授权独立配置 | 尚未提供 |
| 核心业务 | Review、Asset、Generation 的 Service 与 Repository，保留归属、事务、版本锁与有序时长判断 | 尚未提供 |
| 数据与接口 | schema.sql、TimestampRepository、ApiResponses、ApiErrors 和 Vue 客户端、Python 验收脚本 | 尚未提供 |
| 验证与文档 | FoundationTest、BusinessTimeTest、DatabaseSeedTest、README、验收索引和 Windows 记录。构建、浏览器操作与报告截图由 Codex 自动完成 | 尚未提供 |

现存记录没有证明学生亲手完成了上述改动。待本人补充实际做过的代码修改、复核方式和结果。原始历史对话如已遗失，按遗失说明。

## 当前工作区逐项复核

工具为 Codex。以下为这一轮本人发送的原始请求，依据本地对话记录保存。它描述本轮核查与开发范围，不能替代最初生成登录、RBAC 或业务代码时的历史原文。

> 请对照已附的《期末项目任务书》逐项核查当前工作区的代码、文档和实际测试结果，不要把 Dot 对旧 PR 的评估当作当前完成证明。优先补齐基础必做项并运行可运行的测试；逐项列出证据、文件位置、已完成、未完成和待验证事项。个人资料、实际分工和 AI 使用记录只按可核验信息填写，缺失的留待我补充，不要编造。基础项做好后，再评估并尽可能完成可行的附加项，包括适合本项目的 AI 集成。不要擅自安装或下载软件、购买服务、创建或配置凭据、部署上线、对外分享或修改安全设置；涉及这些情况先说明并停下。请保留现有未提交的工作，最后说明实际改动、测试结果和仍需我处理的事项。另请评估公开部署的可行方式并准备方案，暂不实际部署。

| Codex 辅助内容 | 可核对文件 | 学生本人修改与复核 |
|---|---|---|
| 动画搜索分页 | AnimationController、AnimationService、AnimationRepository、AnimationPageTest、App.vue | 待本人补充 |
| 实时审核与记录 | ReviewService、LiveController、LiveHub、LiveRepository、Audit 系列、schema.sql、AuditPanel.vue | 待本人补充 |
| 时长分析与本地模型适配 | TimingController、TimingService、LocalTimingClient、AssetPreview.vue、TimingTest | 待本人补充 |
| 浏览器和测试复核 | FoundationTest、tools/live-browser.py、docs/test-cases.md、docs/course-audit.md | 待本人补充 |

本轮选择了本机 HTTP 模型接口，真实模型推理未发生。编程助手参与开发与系统运行时调用模型是两件事。原作者实际编写、理解、修改的部分不能从自动测试或单人组比例推断。

## 零预算与容器核查

本轮工具为 Codex。用户补充约束原文如下。

> 补充约束：用户不愿为项目花钱。任务书附加项允许 Docker Compose 一键启动前端、后端和数据库替代公网部署。请完成当前核查后，检查项目是否已有可用的 Compose、运行条件和实际测试结果；如考虑免费公网方案，结合项目实际数据库及上传文件存储核查适配，明确限制和未验证项。Render 官方称免费 Web 服务文件系统临时、免费 Postgres 30 天到期。不要购买、安装、部署或配置凭据；不要用纯静态替代必需的 Spring Boot 和持久数据库。区分本机演示与公网访问。

对应 deploy/compose、tools/prepare-compose.py、docs/zero-cost.md。Codex 完成文件准备和静态检查。实际容器启动、学生本人操作与核验尚未完成。

## 本地复核、审核模块与导出联调

工具为 Codex。本次用户原文如下。

> 用户再次强调先完成并核验基础要求，再尽量把附加分做到上限。当前 Compose 核查完成后，请逐条对照任务书和报告审查基础项，继续补齐能自行解决的缺口并复测，列明依赖本人或教师的未完成事项。然后逐项盘点第六节附加项的现状、评分条件和证据，在保留现有工作、不影响基础功能的前提下，尽可能实现并测试零预算、现有环境可做的项；不可承诺得分，真实大模型未接入验证时不算 AI 加分。不要伪造历史记录或个人贡献；不要购买、安装软件、拉取镜像、配置凭据、部署、分享或修改安全设置。遇到这些限制先说明。最后列出实际改动、测试证据和剩余问题。

对应本轮修改包括 AccountController、AccountService、ReviewController、ReviewService、ReviewRepository、ReviewAdapters、review/ReviewWorkflow、ApiErrors、FoundationTest、ReviewWorkflowTest、pom.xml、App.vue、AssetPreview.vue、AuditPanel.vue、tools/live-browser.py、tools/import_frames.gd 及验收材料。本人实际修改及复核待本人填写。这条为后续整改原文，不能替代早期生成认证、RBAC 和业务代码时的提问。

## 恢复核验与现场入口

用户原文如下。

> 刚才的中断是误操作。请先恢复并完成上一轮基础复查和附加项工作，尤其复测双击脚本“Failed to fetch”、核验现场入口并给出真实证据和未完成项；随后再按刚才的约束研究云部署。不得伪造结果。

本轮 Codex 调整 tools/live-browser.py 的网络诊断、登录顺序和退出检查，更新工作区本地 CMD 和 PowerShell 测试入口，核查报告与现场说明。未将这部分归入本人独立贡献。个人复核与早期提问记录仍待本人补充。

## 答辩与现场复核 · Codex

本轮用户原文节选，以下三条为独立消息。

> 然后最好尽可能优化好这个项目最大化那高分不然不准停下来,宁可做了一半也看不能不做

> 完成这个项目的一切,然后推动,之后准备好完美的ppt还有网页用于演示,然后研究能不能远程部署,尽可能做到最高分稿子还架构也给我一份,让我充分理解各种架构

> 最关键的是ppt按照要求验收制作

Codex 辅助修改登录和预览交互（frontend/src/App.vue、AssetPreview.vue）、扩充 tools/live-browser.py、补充 GradingDemoGuardTest.java、整理 docs/defense、docs/architecture-guide.md 和两次构建证据。本人具体修改、复核及早期认证、权限、业务提示词仍待本人提供。以上记录不能证明本人独立实现这些模块。

## 评分表版答辩与最后复核

以下仅摘录本次会话中可核验的需求原文，保留原用词。

> 那你不是还没完全做完吗

> ppt里面也录制完整的演示视频行不行

> 按照评分表设计ppt，严格按照

工具为 Codex。上述提问用于追加验收和演示材料，不能追溯替代最初产生认证、权限和业务代码的原始提示词。

- 本轮辅助修改了 RbacController、RbacService、RbacRepository 和 AdminPanel.vue 的账号分页与筛选，App.vue 的会话和注册反馈，AssetPreview.vue 的四帧交互，tools/grade.ps1 的离线检查。
- Codex 补充 FoundationTest、ReviewRaceTest、tools/live-browser.py、Compose 装配和校验脚本。变更可查 8666d0e 与 a373e41。实测见[证据索引](evidence/acceptance-20261221/README.md)。
- Codex 根据实际导出和测试结果生成答辩页、讲稿与证据。第 14 页是 Playwright 操作真实应用的录屏剪辑，含截图放大、原始日志节选和 Godot 采样。单独提供的语音练习版使用本机合成音，PPT 嵌入字幕版。
- 上述内容不表示本人逐行编写、审阅或亲自演示。本人实际开发范围、修改和复核、最早的核心提示词如有原始记录，应分别填写出处、原文、对应文件和本人所做修改。无法确认的部分保留未确认状态。

## 前端答辩流程优化

用户原文「然后你把所有前端做优化」。Codex 修改 frontend/src 下 App、AdminPanel、AssetPreview、AuditPanel 和 GenerationPanel 五个 Vue 组件，补充 tools/live-browser.py 的演示账号提示、四帧载入、权限预览与撤销检查。本人修改与复核情况待本人填写。

## 管理员权限下拉菜单

原文「管理员应该是不是有更详细的权限自定义修改功能多一个下拉菜单怎么样你看」。Codex 在 frontend/src/AdminPanel.vue 添加角色追加、权限来源、模板和撤销，在 tools/live-browser.py 添加交互检查。沿用原有服务端角色授权接口。
## Docker 三服务

用户原文「我们要不也做一下吧」。Codex 将 Compose 本地前端端口与课堂 JAR 分开，补充 tools/start-compose.ps1 和离线检查。未安装 Docker 或实际启动容器。

## Windows 三服务联调

用户原文「可以，允许安装 Docker、下载这三个镜像，配置本机临时数据库密码，直接帮我做完并测试好，不要花钱，也不要影响原来的答辩网站。一直到做完为止」。Codex 编写 deploy/compose/windows 中的命名卷装配、启动和复测脚本，并在独立 MySQL 库完成注册、四帧上传和重启回读。
