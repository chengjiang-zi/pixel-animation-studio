# 附加功能的实现与现场核验

本页区分实现、实测和申报。核心评分材料未齐，所有附加项由教师决定。

本轮 Windows 的 [73 项测试与五轮联调](evidence/acceptance-20261221/README.md) 以 a373e41 为产品基线。后文的旧入口故障和旧构建仅作排查参考。正式 JAR 的纯角色、重登和五轮审批证据见[记录](evidence/acceptance-20261221/jar-check.txt)。[Godot 渲染记录](evidence/acceptance-20261221/godot.txt)来自五轮原生图集回读与一次 100 帧实际渲染。至少三个较直接的候选为鉴权通知、审核操作审计、真实浏览器端到端。

## Docker Compose 三服务

[Windows 实测说明](../deploy/compose/windows/验证说明.md)记录了启动方式和重启后的检查结果。依次核对三个容器健康状态、网页访问、MySQL 记录以及重启后 PNG 字节一致性。配置与验证脚本位于 deploy/compose/windows。本项申请本机三服务，不申报公网部署。

## 双窗口实时审核

创作者和审核员使用隔离浏览器会话登录。双方都看到“实时通知已连接”后，让审核员停留在审核工作台。创作者提审，审核员不点刷新直接看到待审项。审核员通过后，创作者停留在原项目，观察状态变为 APPROVED。断线时页面提示，最多重连三次，仍可手工刷新。

- [LiveController](../backend/src/main/java/cn/pixelstudio/LiveController.java) 在 Spring 认证之后办理同源 WebSocket 握手。入口 `GET /api/live`，使用现有会话，拒绝匿名和不匹配的来源。
- [ReviewService](../backend/src/main/java/cn/pixelstudio/ReviewService.java) 调用审核核心，由 ReviewAdapters 发布事务事件。[LiveHub](../backend/src/main/java/cn/pixelstudio/LiveHub.java) 只在事务提交后发送通知。LiveRepository 查询接收者，发送前核对会话、启用状态和当前权限。
- 消息只有 `{"type":"review"}` 或 `{"type":"animation"}`。[App.vue](../frontend/src/App.vue) 重新调用带权限与归属限制的 HTTP 接口。连接表只驻留当前实例，不支持跨节点广播。通知未做离线补发。
- `LiveHubTest` 验证失效会话、权限撤销、收件人隔离及回滚不通知。`tools/live-browser.py` 直接检查两个页面的变化。管理员无需连接。

## 提审与审核日志

管理员打开“提审与审核日志”，按提审、通过、驳回筛选。对同一版本只保留成功的业务决定。拒绝非法流转的测试会检查日志中没有多余的通过记录。

[AuditService](../backend/src/main/java/cn/pixelstudio/AuditService.java) 的同步监听器要求加入现有事务，操作失败一起回滚。[AuditRepository](../backend/src/main/java/cn/pixelstudio/AuditRepository.java) 保存发生时间、操作人、动作、动画编号，不记录密码、PNG 或意见正文。管理接口 `GET /api/admin/audit?action=APPROVE&page=0&size=12` 按最新优先返回。业务接口不提供日志修改或删除功能。仅记录上述三个动作，不宣称全站或防篡改审计。

## 帧节奏和可选 AI

1. 创作者上传四帧样图，时长为 80、160、100、60 毫秒。点击“分析帧节奏”，看到总计 400 ms、平均 10 FPS、最长第 2 帧 160 ms。计算依据为已保存数据。这一步不使用模型。
2. `GET /api/projects/{p}/animations/{a}/timing` 使用 PROJECT_READ；`POST /api/projects/{p}/animations/{a}/timing/advice` 使用 PROJECT_WRITE 和 CSRF。两条路径由 [TimingService](../backend/src/main/java/cn/pixelstudio/TimingService.java) 经 AssetService 校验素材归属。模型输入仅为按顺序的时长数组，服务端拼接固定指令。没有项目名称、用户名、审核意见、图片或自由输入。模型输出仅作纯文本建议，改动须用户另行决定。请求返回后会重新比较逐帧时长。
3. [LocalTimingClient](../backend/src/main/java/cn/pixelstudio/LocalTimingClient.java) 支持本机兼容 chat completions 的 HTTP 服务。仅回环地址，固定路径 `/v1/chat/completions`，禁止重定向和代理，不带密钥。`pixel.timing.model` 为空时不发起请求，`pixel.timing.port` 默认为 11434；默认界面明确显示模型未配置。一次仅允许一个调用，设连接、读取超时及响应大小上限。未配置返回 503，服务故障或无效回复 502，并发繁忙 429，时长已变 409。
4. [TimingTest](../backend/src/test/java/cn/pixelstudio/TimingTest.java) 使用进程内 HTTP 测试替身验证请求、返回、格式错误、所有者校验及结果过期。**未调用真实大模型，暂不申报 AI 加分。** 没有安装软件、下载模型、创建 API 凭据或启用推理。允许真实推理前需用户确认已有离线服务及模型、许可证和数据处理边界。若需新增服务，先另行批准。
5. 后续真机验收应记录实际模型名、版本、输入时长和真实输出。比较 80/160/100/60 与 80/120/140/60，检查是否正确定位最长帧、建议能否保持总长、是否出现臆测画面。不要把本地统计或模拟文本当作模型表现。

模型固定指令原文（本轮由 Codex 编写，属于应用运行时指令，不是早期开发提示词）：

> 你是动画节奏助手。只依据按帧序给出的毫秒数，用中文指出一处停顿并给出一个保持总长的可选调整。不要推测画面或人物。限制在120字以内，纯文本。

## 测试范围

已有前端依赖、Java 21、Maven 依赖缓存、Python Playwright 和本机 Chromium 时，在仓库根目录构建前端，再开启真实浏览器验收。检测不到依赖时请先确认，本文不执行安装。Playwright 若没有默认浏览器，可通过 PIXEL_CHROMIUM 指向现有 Chrome。脚本依赖完整 FoundationTest 套件的内存夹具，不能作为公开服务单独运行。

```powershell
cd frontend
npm run build
cd ..
mvn -o -f backend/pom.xml -Pdemo "-Dpixel.browser=true" clean verify
```

浏览器测试由 Maven 在 FoundationTest 结束时触发，使用测试进程中已有的账号，在本机随机端口访问嵌入式 Tomcat，退出后关闭浏览器。可查看 `backend/target/live-browser.log` 和 `backend/target/live-browser.ok`。普通后端命令无需浏览器。两个测试口径分开记录。

## 审核命令架构

见 README 第 4 节架构图。ReviewWorkflow 定义三组输出端口，分别负责归属检查、数据写入与业务事件。ReviewService 保留事务边界，ReviewRepository 负责条件更新。ReviewWorkflowTest 不启动 Spring 即可验证归属、并发失败不通知、链接先于复制。普通列表与其他模块仍用 MVC，属于局部升级，是否达到整项标准由教师认定。

## Godot 4 本机对接

创作者下载“导出帧 ZIP”，用本机已有的 Godot 4.6.1 执行 [import_frames.gd](../tools/import_frames.gd)。输入只用自己从本系统导出的可信帧包，选一个尚不存在的 .res 输出路径。请勿用另一个“Godot ZIP”按钮的 .tres 压缩包。以下从仓库根目录执行，PIXEL_GODOT 指向已有的引擎可执行文件。

```powershell
& $env:PIXEL_GODOT --headless --script "$PWD/tools/import_frames.gd" -- "$PWD/frames.zip" "$PWD/walk.res"
```

转换器在引擎中解码 PNG，以每秒 1000 个时间单位保留毫秒时长，使用内嵌无损纹理创建 SpriteFrames。它跳过缓存重新加载文件，绑定 AnimatedSprite2D，按序复核帧数、每帧时长和序列化纹理数据。成功须退出码为 0 且有 PASS 行。输出可复制到 Godot 4 项目，赋给 AnimatedSprite2D 的 Sprite Frames，播放 default。使用 4.6.1 的纹理序列化属性，其他版本兼容性与 GPU 画面未验。

在上面浏览器命令的同一进程环境提供 PIXEL_GODOT 路径，可让联调自动将真实下载交给本机引擎。无路径时跳过引擎步骤。引擎运行在用户端，无需服务器启动外部程序。属于本机工具链集成，教师是否按外部系统计分待确认。

## 无障碍操作

用 Tab 移动，Enter 确认，方向键选审核员。管理员可从“跳到审核日志”直接移动到标题，再 Tab 到筛选和刷新。减少动态偏好下预览默认暂停。Chrome 无障碍树检查登录、创作、审核、管理视图的交互控件和图片名称，同时采样正文及表单的计算样式，按相对亮度检查 4.5 比 1 的阈值。脚本通过键盘唤起文件选择器，再由 Playwright 传入样图。未覆盖操作系统选文件对话框内的按键、读屏软件实际播报、全部页面和交互状态，不能声称完整无障碍认证。

## 历史 Windows 入口复测与资源约束

本地脚本保留真实三种身份。创作者和审核员分别在独立上下文同时在线，核验免刷新审批、ZIP 与权限边界。退出并关闭这两个上下文后，再验证 Godot 资源及管理员审计页面。三方均执行登录、退出及退出后 401。创作者与审核员的在线时间重叠，管理员随后登录，不主张三方全程并发。网页的文件选择器由键盘唤起，实际文件交给 Playwright 传入。

联调记录方法、路径和状态，避免输出请求体、请求头与查询参数。对创建项目的 POST 等待明确响应，失败不自动重发。入口将 PowerShell 的退出码保留到 pause 之后。离线验收子进程内限制 JVM 堆 32–256 MiB，限制为 2 个可见处理器、串行 GC 和一级分层编译，未改系统环境变量和应用运行配置。这些是本机测试设置，不能据此推断云端最小内存。

详见[运行证据](evidence/entry-retest.txt)。历史失败不能根据后来的异常追认根因。若浏览器崩溃或出现资源不足，请先保存其他工作，核实系统内存与提交余量。不要并行启动多套构建。若保存时出现网络错误，先刷新列表查明是否已写入，避免重复提交。
