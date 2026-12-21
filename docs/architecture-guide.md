# 像素动画工作室架构入门与答辩指南

**一句话介绍**　Vue 负责页面，Spring Boot 单体提供 HTTP 接口和 WebSocket 通知，业务数据保存在关系数据库。后端通常按 Controller、Service、Repository 分层。审核写操作把规则抽进纯 Java 工作流，通过端口连接数据库和事件系统。

本文按源码讲解。例子中的编号和交互都是推演，部署图表示配置意图。没有据此推断实测并发量、上线状态或测试通过率。

## 1. 先找到一次点击经过的代码

以本项目的 `outputs/studio/` 为根目录。下文单独写出的 Java 文件名相对于 [backend/src/main/java/cn/pixelstudio/](../backend/src/main/java/cn/pixelstudio/)，测试相对于 [backend/src/test/java/cn/pixelstudio/](../backend/src/test/java/cn/pixelstudio/)。

```mermaid
flowchart LR
    V["Vue 页面"] -->|HTTP /api| F["Spring Security"]
    subgraph B["一个 Spring Boot 应用"]
        F --> C["Controller 接口"]
        C --> S["Service 用例与事务"]
        S --> R["Repository"]
        S --> W["审核写操作 ReviewWorkflow"]
        W -->|Store| R
        W -->|Events| E["事件适配器"]
        E --> A["AuditService"]
        E --> H["LiveHub"]
        A --> R
    end
    R -->|JDBC| D[("H2 或 MySQL")]
    H -->|WebSocket| V
```

图中箭头表示运行时调用或消息方向，省略了响应与部分查询。先分清三个问题。

| 问题 | 在本项目中怎样回答 |
|---|---|
| 哪些代码一起发布？ | 后端入口是 `PixelStudioApplication.java`。项目、审核、生成等业务随同一个 Java 应用发布，属于单体。浏览器和数据库仍可独立运行。 |
| 用户操作怎样变成页面变化？ | Spring MVC 将请求交给控制器。模型包含业务状态和规则，服务返回数据，Vue 负责视图。这里的 `@RestController` 主要返回数据，页面由浏览器渲染。 |
| 规则依赖哪些技术？ | 普通服务可以直接调用具体仓库。审核核心只认识自己声明的接口，Spring 在外层装配实现。这是局部采用六边形架构。 |

MVC 和三层分工观察的角度不同。不要把 Repository 直接等同于 MVC 的 Model。以审核为例，数据库能保存状态字符串，但“驳回必须说明原因”由 Java 业务规则表达。

### 带着一条请求读源码

假设项目 7 的动画 42 已上传精灵图，作者指定用户 9 审核。下面只展示业务请求，实际请求还需要登录会话和 CSRF 请求头。

```http
POST /api/projects/7/animations/42/submit
Content-Type: application/json

{"reviewerId":9}
```

1. [frontend/src/App.vue](../frontend/src/App.vue) 的 `api()` 为非 GET 请求先取 `/api/csrf`，按返回的头名设置令牌，再请求业务接口。抓包看到两次请求时先看 URL。
2. `SecurityConfig.java` 检查项目写权限。[ReviewController.java](../backend/src/main/java/cn/pixelstudio/ReviewController.java) 从 `Principal` 取得当前用户名，从路径取两个编号，校验 `reviewerId` 非空且为正数。请求体不能指定自己是谁。
3. `ReviewService.submit` 开启事务，调用 `ReviewWorkflow.submit`。后者先经 `OwnedVersions.load` 确认属于该作者和项目，再锁动画、检查素材、审核人资格和草稿状态。
4. `ReviewRepository.submitDraft` 把符合条件的一行改为 `IN_REVIEW`，设置审核人并清空旧意见。工作流随后发出变更，服务重新读取动画作为响应。
5. 提交后，指定审核人的页面收到刷新提示，再通过 `GET /api/reviews` 读取自己的队列。作者的 HTTP 响应和审核人的通知走不同连接，页面逻辑不应假设谁先到达。

**自检**　作者把请求中的 9 改成自己的用户编号，正数校验仍能通过。阻止自审要看 `ReviewRepository.reviewers` 和 `eligible`，其中候选人须启用、具有审核权限且排除作者。

## 2. 用审核理解六边形架构

六边形是一种画法，边数没有业务含义。**端口**是核心要求外界提供的能力，**适配器**把这个要求翻译成具体技术调用。读 [review/ReviewWorkflow.java](../backend/src/main/java/cn/pixelstudio/review/ReviewWorkflow.java) 时先看构造函数，再看三个公开方法。

```mermaid
flowchart TB
    HTTP["ReviewController"] --> S["ReviewService 提供事务"]
    S --> W["ReviewWorkflow.submit / decide / revise"]
    W --> P["Store"]
    W --> O["OwnedVersions"]
    W --> E["Events"]
    R["ReviewRepository"] -.实现.-> P
    L["ReviewAdapters 中的动画查询函数"] -.实现.-> O
    M["ReviewAdapters 中的事件发布函数"] -.实现.-> E
```

实线表示使用，虚线从实现指向接口。运行时工作流能执行数据库操作，编译时核心无需导入 Spring、JDBC 或 HTTP 类型。这种安排叫依赖反转。

| 端口 | 核心需要什么 | 外层怎样满足 |
|---|---|---|
| `Store` | 锁定、计数、带条件更新、复制素材 | [ReviewRepository.java](../backend/src/main/java/cn/pixelstudio/ReviewRepository.java) 实现接口，用 JdbcTemplate 执行 SQL |
| `OwnedVersions` | 在作者和项目范围内读取版本 | [ReviewAdapters.java](../backend/src/main/java/cn/pixelstudio/ReviewAdapters.java) 调用 `AnimationService.get`，只把名称、状态、版本号、帧数和帧率交给核心 |
| `Events` | 表达谁对哪条动画执行了什么动作 | 同一配置类把动作转换为 `AuditEvent` 和 `LiveHub.Changed` |

**边界在哪里？** `ReviewService.queue` 校验分页和筛选参数后直接调用仓库。队列按审核人查询，页码从 0 开始，每页 1 到 100 条。这里读写路径有区别，仍共用数据表。没有独立读库或事件回放机制。端口里也保留了锁和影响行数等持久化语义，替换数据库仍要验证这些行为。

### 状态机比按钮列表更能说明规则

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> IN_REVIEW: 有素材并指定合格审核人
    IN_REVIEW --> APPROVED: 指定审核人通过
    IN_REVIEW --> REJECTED: 指定审核人驳回并填写意见
    APPROVED --> [*]
    REJECTED --> [*]
```

图只描述**一行动画**。已通过或已驳回的版本可以调用 `POST /api/projects/{projectId}/animations/{id}/revision` 创建另一行草稿，返回 201。工作流锁旧行、检查已有后继、插入版本号加一的新行、建立版本链接、复制精灵图和切帧参数。旧行保留原决定。当前 `revise` 没有调用 `events.changed`，不要把它算作一次送审通知。

审核决定走 `POST /api/reviews/{id}/decision`，这里的 id 就是动画编号。请求示例为 `{"approved":false,"note":"第 3 帧脚底偏移"}`，成功响应为 204。控制器要求布尔值和意见字段都存在，意见最长 500 字符。工作流再判断驳回意见是否全为空白。通过时可以传空字符串。

## 3. 事务解决什么，并发还需要什么

**本轮的实际证据**　[ReviewRaceTest](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java) 用两个线程和两个 Spring 事务连接同一个隔离 H2。两边都读到 IN_REVIEW 后才允许继续，一个通过，一个驳回。断言恰好一次成功，另一方得到领域冲突，状态、意见和唯一审计记录都与胜方一致。另一用例让写审计失败，检查状态仍待审、意见为空、审计行数为 0。这检验 H2 上的竞争结果，不能推断 MySQL 的锁实现或系统吞吐量。


事务把一组数据库修改作为一个整体提交或回滚。看 [ReviewService.java](../backend/src/main/java/cn/pixelstudio/ReviewService.java) 的三个 `@Transactional` 方法。工作流本身没有开启事务，直接在单元测试里构造它也不会得到真实的行锁。

```mermaid
sequenceDiagram
    participant C as 审核人
    participant S as ReviewService
    participant W as ReviewWorkflow
    participant D as 数据库
    participant A as AuditService
    participant H as LiveHub
    participant U as 作者页面
    C->>S: 提交决定
    S->>W: decide
    W->>D: 查分配关系并按待审状态更新
    alt 更新一行
        W->>A: 经适配器同步发布 AuditEvent
        A->>D: 同事务插入 audit_log
        W->>H: 经适配器登记事务事件
        S->>D: 事务提交
        H-->>U: 向符合条件的在线作者发送 animation 提示
    else 状态已变
        W-->>S: Refused CONFLICT
        S->>D: 回滚
        S-->>C: HTTP 409
    end
```

图为正常提交与状态冲突的简化路径。实际提交由 Spring 的事务拦截器完成。

- **为什么审计要同步？** `AuditService.recordEvent` 使用 `@EventListener` 和 `Propagation.MANDATORY`，要求已有事务。若插入审计时数据库运行时异常向外传播，本次决定也会回滚，避免留下缺少对应审计的成功决定。
- **为什么推送要晚一步？** `LiveHub.committed` 使用默认提交后执行的 `@TransactionalEventListener`。回滚时不发送成功提示。提交后掉线也不能撤销已经保存的决定。
- **为什么还要锁？** 送审和修订要在多步检查间协调修改，`lockAnimation` 使用 `SELECT ... FOR UPDATE`。锁作用于选中的动画行，其他写路径也需要遵守一致的锁定约定。
- **两人同时点了按钮怎么办？** 更准确的例子是同一审核人的两个标签页。两边可能都先读到待审，最终更新还要匹配动画编号、审核人和 `status='IN_REVIEW'`。先更新成功的一方改变状态，另一方若影响 0 行就得到冲突，无法再发布第二个成功事件。不同审核人则先受分配关系限制。

查看 `ApiErrors.java` 可把核心拒绝原因映射回页面。下表假定请求已通过认证、权限和格式校验。

| 现象 | 工作流原因 | 用户能怎样处理 |
|---|---|---|
| 400 | `INVALID`，例如驳回意见全为空白 | 修正内容后提交 |
| 404 | `UNASSIGNED`，当前审核人查不到该任务 | 回到自己的审核队列核对 |
| 409 | `CONFLICT`，例如未上传素材、重复决定或已有后继 | 刷新状态，补齐素材或打开已有版本 |

## 4. 从表结构理解业务约束

[backend/src/main/resources/schema.sql](../backend/src/main/resources/schema.sql) 定义 13 张表。先找主键，再看哪一列是外键，最后找唯一约束。下图只画主要外键关系。

```mermaid
erDiagram
    users ||--o{ user_roles : user_id
    roles ||--o{ user_roles : role_id
    roles ||--o{ role_permissions : role_id
    permissions ||--o{ role_permissions : permission_id
    users ||--o{ projects : owner_id
    users o|--o{ animations : reviewer_id
    projects ||--o{ animations : project_id
    animations ||--o| animation_assets : animation_id
    animations ||--o| animation_revision_links : animation_id
    animations ||--o| animation_revision_links : previous_id
    animations ||--o{ generation_jobs : animation_id
    generation_jobs ||--o| generation_job_assets : job_id
```

| 表组 | 读表要点 |
|---|---|
| `users`、`roles`、`permissions` | 用户名、角色代码和权限代码各自唯一。用户保存密码散列和启用标志。 |
| `user_roles`、`role_permissions` | 两次多对多连接。联合主键防止重复授予同一对关系。 |
| `projects`、`animations` | 作者沿 `animations.project_id → projects.owner_id` 找到。审核人直接看可空的 `reviewer_id`。状态、意见和版本号都在动画行上。 |
| `animation_assets` | `animation_id` 同时是主键和外键，每个版本最多一份精灵图。PNG 配合格宽、格高、列数和逐帧时长描述播放方式。 |
| `animation_revision_links` | 新版编号为主键，旧版编号有唯一约束。一个旧版最多一个直接后继。仅靠这两个约束无法证明整条链无环，业务通过插入新行再链接来构建版本链。 |
| `generation_jobs`、`generation_job_assets` | 前者保存状态、参数、错误摘要等，后者按任务编号保存源图、可空结果图及切帧快照。表中预留的引用字段不能证明使用了对象存储。 |
| `audit_log` | 记录操作者、动作、动画编号和时间。`animation_id` 没有声明外键，不能假定查询时对应动画一定存在。 |
| `app_seed` | 以版本字符串标记已执行的初始化步骤。结合 [data.sql](../backend/src/main/resources/data.sql) 看默认授权如何避免每次启动都重加。 |

**读表练习**　下面的只读查询用于理解关联，可在已有的练习库中把 7 换成示例项目编号。没有素材的草稿也应列出，所以使用左连接。查询本身不包含登录人的权限检查，业务接口还须验证归属。

```sql
SELECT a.id, a.revision, a.status, p.owner_id, a.reviewer_id,
       l.previous_id, s.columns_count
FROM animations a
JOIN projects p ON p.id = a.project_id
LEFT JOIN animation_revision_links l ON l.animation_id = a.id
LEFT JOIN animation_assets s ON s.animation_id = a.id
WHERE p.id = 7
ORDER BY a.id;
```

如果把最后一个左连接改成内连接，尚未上传精灵图的动画会消失。若直接再连接所有生成任务，同一动画可能出现多行，分页统计时要注意行数的含义。

## 5. RBAC 要分三步讲

RBAC 即基于角色的访问控制。角色把多项权限组织起来，用户经角色获得权限。登录、接口授权、数据归属分别回答“你是谁”“你能做哪类事”“你能操作哪条记录”。

1. **登录与会话**　`SecurityConfig.java` 使用表单登录 `/api/login`、BCrypt 密码编码器和服务端会话。配置中的超时为 30 分钟。退出通过 `/api/logout` 使会话失效。`ActiveUserFilter.java` 在授权前检查已认证账户是否仍有效，失效时清理会话并返回 401。
2. **接口权限**　[SecurityConfig.java](../backend/src/main/java/cn/pixelstudio/SecurityConfig.java) 用 `hasAuthority` 匹配权限代码。初始角色有 `CREATOR`、`REVIEWER`、`ADMIN`。管理员的管理权限本身不会赋予全部项目的访问权。
3. **数据范围**　`AnimationService` 经 `ProjectService.get` 检查项目归属，审核队列和决定按分配人筛选。前端隐藏按钮方便操作，最终限制由后端执行。

| 请求范围 | 匹配权限 |
|---|---|
| GET `/api/projects/**`，包括候选审核人 | `PROJECT_READ` |
| DELETE `/api/projects/**` | `PROJECT_DELETE` |
| 其余 `/api/projects/**`，包括送审和运行生成 | `PROJECT_WRITE` |
| `/api/reviews` 及其子路径 | `ANIMATION_REVIEW` |
| `/api/admin/**` | `RBAC_ADMIN` |

**答辩追问：撤销权限后旧会话会立刻更新吗？** HTTP 过滤器检查账号有效性，接口授权读取认证对象中的权限。仅凭这段过滤器不能承诺每次请求都重载授权。实时通知还会重新查询当前权限。验证角色变化时要区分原会话、重新登录后的会话和已建立的长连接。

**遇到 403 先查什么？** 对写操作同时核对 CSRF 头与权限。允许匿名访问登录接口也不等于跳过 CSRF 校验。401 优先核对登录是否有效，授权通过后仍可能因资源范围得到 404。

## 6. WebSocket 为何只传一个类型

从 [LiveController.java](../backend/src/main/java/cn/pixelstudio/LiveController.java) → [LiveHub.java](../backend/src/main/java/cn/pixelstudio/LiveHub.java) → `LiveRepository.java` → `App.vue` 的 `connectLive` 阅读。

- 浏览器按页面协议选择 ws 或 wss，连接同一主机的 `/api/live`。握手校验登录和 Origin，检查协议、主机及端口。连接注册在当前 Java 进程的并发映射中。
- 送审后按动画找审核人，发送 `{"type":"review"}`。决定后找项目作者，发送 `{"type":"animation"}`。发送前核对目标账号、会话、启用状态、登录时权限与数据库当前权限。
- 页面分别执行 `loadReviews()` 或 `refreshAnimations()`。通知只提示数据变化，列表仍经过 HTTP 查询和权限控制。代价是增加一次读取，连续变更可能触发重复刷新。
- 断开后连续连接失败时依次等待 3、6、9 秒重试，成功打开会将计数归零。用户变化或组件卸载会清理旧连接。重新连上不保证补收离线消息，必要时手动刷新。

**追问：两台后端各接一半用户会怎样？** 当前 Spring 事件和连接表都在本进程。若写请求与接收者落在不同实例，通知可能缺失。扩展时可评估共享会话、跨实例事件分发和重连后主动刷新。若要求可靠送达，还需持久化待发送记录、重试与去重。以上是演进建议。

## 7. “生成”具体做了什么

这里的实现是本地 PNG 色彩量化。看 [GenerationController.java](../backend/src/main/java/cn/pixelstudio/GenerationController.java) 与 [GenerationService.java](../backend/src/main/java/cn/pixelstudio/GenerationService.java)。基础路径为 `/api/projects/{project}/animations/{animation}/jobs`。

```mermaid
stateDiagram-v2
    [*] --> QUEUED: 创建并保存源快照
    QUEUED --> CANCELLED: cancel
    QUEUED --> RUNNING: run 成功认领
    RUNNING --> SUCCEEDED: 保存结果
    RUNNING --> FAILED: 处理异常或重启恢复
    FAILED --> QUEUED: retry
```

1. **创建**　POST 基础路径，示例参数 `{"step":32}`，允许 2 至 64。事务内检查归属、锁定动画并确认有素材的草稿，保存任务及输入快照。创建返回 201，此时还没有计算结果。
2. **执行**　POST `/{job}/run`。仓库用带状态条件的更新认领排队任务。图像运算在当前请求中执行，避开长数据库事务，但仍占用处理请求的线程。排队状态本身不会唤醒后台工作者。
3. **计算**　`quantize` 用 ImageIO 读图，逐像素保留透明度，完全透明像素直接复制。其余像素的 RGB 通道按步长取整并限制到 255。例如步长 32 时，通道值 70 变成 64，250 变成 255。结果 PNG 超过 8 MiB 会触发失败。
4. **保存与查看**　`TransactionTemplate` 把成功状态更新与结果保存放在同一事务。异常路径尝试将运行中任务标为失败。GET `/{job}/source.png` 和 `/{job}/result.png` 可取快照和成功结果。运行请求返回后还需看任务状态，HTTP 成功不代表图片一定处理成功。
5. **应用**　POST `/{job}/apply` 单独执行，成功返回 204。要求结果成功、动画仍是草稿，且当前源图字节、格宽、格高、列数、时长都与快照一致。即使只是调整时长，也可能收到 409。应用更新素材和动画时间，不会把任务再转成一个新状态。
6. **异常恢复**　`GenerationRepository.java` 只允许取消排队任务，失败任务在草稿条件下可重试回队列。重试沿用原任务快照，换图后要按新素材重新创建任务。`GenerationRecovery.java` 启动时调用 `RecoveryRepository.failInterruptedJobs`，将所有运行中记录标为失败。多实例共享库前需解决误判其他实例运行中任务的问题。

**为何复制图片？** 快照让运行输入可追溯，也能防止旧结果覆盖后来编辑的素材。代价是数据库、备份和内存开销。若改用对象存储，需要额外处理文件与数据库记录之间的一致性及孤立文件清理。

## 8. 前端怎样把数据变成画面

| 文件 | 建议跟读的行为 |
|---|---|
| [frontend/src/main.js](../frontend/src/main.js) | 找到 Vue 应用的创建与挂载，再跳进根组件。 |
| [frontend/src/App.vue](../frontend/src/App.vue) | 从登录用户、当前项目、动画和审核队列等 `ref` 开始。沿按钮事件找到请求函数，再看返回值写回了哪个状态。 |
| [frontend/src/AssetPreview.vue](../frontend/src/AssetPreview.vue) | 找 `tick`，按当前帧时长设置定时器，用取余回到第一帧。练习区分精灵图的空间切分和帧时长的时间控制。 |
| [frontend/src/GenerationPanel.vue](../frontend/src/GenerationPanel.vue) | 对照任务列表、执行和应用操作，分清预览结果与修改草稿的时点。 |
| [frontend/src/AdminPanel.vue](../frontend/src/AdminPanel.vue)、[frontend/src/AuditPanel.vue](../frontend/src/AuditPanel.vue) | 分别追踪授权管理和审计查询，结合后端权限匹配理解入口显示条件。 |

**接口联调技巧**　`App.vue` 的 `api()` 给路径补上 `/api`，成功时从 JSON 的 `data` 取业务值，204 或空响应返回 null，失败时读取错误代码和字段。对照 `ApiResponses.java` 与 `ApiErrors.java`。PNG 是二进制响应，不能按 JSON 数据包装解析。若页面列表没有变化，按“请求是否发出 → HTTP 状态 → 响应数据 → 是否写入当前视图状态”逐项查。

## 9. 部署图怎么读

**本地默认配置**　[application.yml](../backend/src/main/resources/application.yml) 默认使用文件型 H2，路径 `./storage/pixel-studio` 相对 Java 进程工作目录，启用 MySQL 兼容模式。启动位置变化可能读到另一份库。兼容模式不能替代在 MySQL 上检验排序、锁和 SQL 行为。[frontend/vite.config.js](../frontend/vite.config.js) 把开发环境的 `/api` 指向 `PIXEL_BACKEND_URL` 或默认的 `http://localhost:8080`，该配置没有显式开启 WebSocket 代理。

**Compose 准备方案**　以下来自 [deploy/compose/compose.yaml](../deploy/compose/compose.yaml) 和 [default.conf](../deploy/compose/default.conf)，仅描述文件配置。

```mermaid
flowchart LR
    B["本机浏览器"] -->|"127.0.0.1:18769"| N["Nginx :80"]
    N -->|静态文件| F["runtime/www"]
    N -->|"代理 /api/ 与升级请求"| J["backend:8080 Java 21"]
    J -->|"JDBC"| M[("db:3306 MySQL 8.4")]
    M --> V["mysql_data 卷"]
```

- 配置要求本地已有镜像，拉取策略为 `never`。Java 容器只读挂载 `deploy/compose/runtime/pixel.jar`，Nginx 只读挂载 `deploy/compose/runtime/www`。这些是期望的输入路径，不代表文件已准备好。
- 数据库用户名来自外部变量，应用和数据库管理口令分用外部文件。后端通过配置树读取数据库密码。仅前端端口映射到本机回环地址，数据库在内部数据网络上。
- 按数据库、后端、前端顺序等待健康检查。后端检查见 [deploy/compose/Ready.java](../deploy/compose/Ready.java)，前端检查经代理访问 `/api/health`。健康检查无法证明完整的双用户审核链路可用。
- 若页面能打开但接口报 502，先核对代理目标和后端就绪状态。若普通接口正常而通知离线，检查握手是否返回 101、Host 和 Origin 是否一致、代理是否转发 Upgrade 与 Connection。若上传被拒，区分 Nginx 的 9m 请求上限、Spring 的 9MB 请求上限和 8MB 单文件上限。

## 10. 如何比较其他架构

| 比较方案 | 能解决什么 | 本项目采用它要付出什么 |
|---|---|---|
| 传统服务端模板 MVC | 服务端一次生成页面，简单表单的前端状态较少 | 动画预览、逐帧交互和实时刷新仍需浏览器脚本，当前 Vue 方案要额外维护接口契约 |
| 全部使用普通分层 | 简单增删改查路径短 | 审核规则若和 JDBC、事件发布混写，单独验证状态流转更困难 |
| 全面六边形 | 多种存储或输入方式可以替换适配器 | 简单查询也需要维护端口、映射与装配。当前先在规则密集的审核写路径承担这些成本 |
| 模块化单体 | 保持同进程事务，进一步明确模块公开接口 | 需约束跨包依赖并验证边界。当前大部分类仍在同一包内 |
| 微服务 | 图像计算可独立扩容、部署和隔离故障 | 需要处理网络失败、跨服务身份和跨库一致性。拆开审核和审计后不能直接沿用同一数据库事务 |
| 消息队列加后台工作者 | 长任务可脱离 HTTP 请求并控制并发 | 要定义重复投递、认领超时、失败重试和恢复策略。当前显式运行更容易跟踪，耗时增长时会占用请求线程 |
| 事件溯源 | 从完整事件序列重建历史状态 | 需要完整事件模型、回放和版本兼容。现有审计仅记录部分动作，当前状态直接从业务表读取 |

**选择依据**　若问题是审核规则难测，先隔离规则。若问题是运行任务拖慢普通请求，先测量任务耗时、等待时间和内存，再评估独立工作者。若问题是多实例漏通知，优先处理事件分发和会话共享。三类问题不要求同时改造所有模块。

## 11. 答辩现场的连续追问

**问：有三个容器，怎么还叫单体？**

答：容器图描述运行环境。业务发布边界看 Java 应用，项目、审核、生成在同一应用内调用，共享事务基础设施。数据库和反向代理是基础设施。

**追问：哪段最能证明采用了六边形？**

答：打开 `review/ReviewWorkflow.java`，指出构造函数接收的三个端口，再打开 `ReviewAdapters.java` 解释谁接上 Spring。最后指出 `ReviewService.queue` 仍直连仓库，说明适用范围。

**追问：把数据库换掉，能保证完全不改业务吗？**

答：核心不写 SQL，但要求锁、更新行数和版本链接语义。新适配器必须满足这些契约，并用目标数据库验证并发行为。

**问：审核员能看到所有待审动画吗？**

答：接口权限只允许进入审核功能。队列 SQL 按当前用户匹配审核人，决定时再次限制审核人和待审状态。候选人资格和具体分配是两个条件。

**追问：审核已成功，作者却看不到通知，能再审核一次吗？**

答：应先重新读取状态。提交和消息送达是两件事，重复决定会与当前状态冲突。还要确认作者在线、具有读取权限且连接属于接收事件的进程。

**问：项目用了 AI 绘图吗？**

答：这里能展示的是 `quantize` 对已有 PNG 做确定性的颜色量化。可以现场解释一个通道的取整过程。任务表、生成按钮和结果图都不能单独证明接入了模型。

**追问：如何证明旧任务不会覆盖新作品？**

答：展示 `apply` 中的草稿锁和快照比较。这里比较的是素材字节及切帧字段，不是整个项目的通用版本号。只改项目名称并不在这组比较条件中。

**问：你能证明系统支持多少并发吗？**

答：代码能说明如何防止重复决定，不能给出吞吐量。回答容量问题需要提供具体环境、数据量、并发模型、错误率和响应时间分布。

## 12. 不改代码的练习与参考答案

以下均可静态完成。先写自己的判断，再读右栏核对。

| 练习 | 定位 | 参考答案 |
|---|---|---|
| 画出一次送审最早拒绝无素材草稿的位置 | `ReviewWorkflow.submit` | 加锁后检查 `countAssets`，为零时冲突，不会写送审状态或发成功事件 |
| 两个标签页先后提交相反决定，标出第二个可能失败的两处 | `ReviewWorkflow.decide`、`ReviewRepository.decidePending` | 读时已非待审，或读时仍待审但条件更新为零行 |
| 旧版本 42 已有后继 51，能否从 42 再建 52？ | `countRevisions`、`schema.sql` | 工作流拒绝，数据库对 `previous_id` 还有唯一约束 |
| 将帧时长从 100 改为 150，PNG 不变，旧任务能否应用？ | `GenerationService.apply` | 时长字段不同，返回冲突。应按新素材创建任务 |
| 把审核通知中的动画编号找出来 | `LiveHub.Change` | 内部事件含编号用于查接收者，发给页面的 JSON 只含类型 |
| 区分真实并发和模拟更新返回值 | `ReviewWorkflowTest.java`、`LiveHubTest.java`、`FoundationTest.java` | 再看 ReviewRaceTest 用真实 H2 和两个并发事务检验一次成功。单看模拟更新返回 0 的用例只能验证冲突处理 |

最后可打开 [ReviewWorkflowTest.java](../backend/src/test/java/cn/pixelstudio/ReviewWorkflowTest.java)，尝试逐行解释 `concurrentDecisionDoesNotNotify`、`rejectedRevisionCopiesOnlyAfterLink` 和 `submissionChecksOwnershipBeforeWritingAndPublishing`。每个用例都回答三个问题：输入条件是什么、哪些操作允许发生、哪些副作用必须缺席。这样就能把架构图上的箭头讲成可核对的业务行为。
