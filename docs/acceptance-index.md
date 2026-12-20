# 验收索引

## 代码从哪里读

```mermaid
flowchart LR
    UI["Vue 浏览器"] --> SEC["Spring Security：Session / 权限"]
    SEC --> C["Controller：接收与校验请求"]
    C --> S["Service：业务规则与事务"]
    S --> R["ProjectRepository / AnimationRepository"]
    R --> D["持久化数据库 H2"]
    S -. "审核、素材、任务等模块仍有直接 JDBC" .-> D
```

项目和动画两套 CRUD 的入口分别是 `ProjectController` / `AnimationController`，业务在同名 Service，SQL 在同名 Repository。搜索的数量和项目列表用同一过滤条件；获取、更新、删除项目时都检查所有者。动画编辑与删除仍只允许草稿，事务和加锁没有移出服务边界。其余模块不能据此称为全部分层。

```mermaid
sequenceDiagram
    participant B as Vue 浏览器
    participant S as Spring Security
    participant D as 用户与角色表
    B->>S: GET /api/csrf
    S-->>B: token 与请求头名称
    B->>S: POST /api/login + CSRF
    S->>D: 查账号、密码哈希与权限
    S-->>B: 204 与 Session Cookie
    B->>S: GET /api/me（带 Cookie）
    S-->>B: 登录人及其权限
    B->>S: POST /api/logout + CSRF
    S-->>B: 204，失效旧 Session
    B->>S: GET /api/me
    S-->>B: 401
```

用户名唯一，密码保存 BCrypt 哈希，错误登录不给账号是否存在的提示，Session 超时 30 分钟。角色重登后使用新权限；停用账号会在后续经检查的请求中失效。写操作需带 CSRF。浏览器隐藏菜单只是展示，不替代后端判断。

## 权限与数据

| 默认权限 | 创作者 | 审核员 | 管理员 |
| --- | --- | --- | --- |
| PROJECT_READ：自己的项目、动画、素材与导出 | 是 | 否 | 否 |
| PROJECT_WRITE：改自己的草稿、创建处理任务、提交给审核员 | 是 | 否 | 否 |
| ANIMATION_REVIEW：查看和判定分配给自己的审核项 | 否 | 是 | 否 |
| RBAC_ADMIN：管理用户、角色、权限 | 否 | 否 | 是 |

角色由 [data.sql](../backend/src/main/resources/data.sql) 初始化；账号可有多个角色，表中只列默认单角色。路由拦截看 `SecurityConfig`；记录级限制看 `ProjectRepository` 和 `ReviewService`。

```mermaid
erDiagram
    users ||--o{ user_roles : member
    roles ||--o{ user_roles : assigned
    roles ||--o{ role_permissions : grants
    permissions ||--o{ role_permissions : defines
    users ||--o{ projects : owns
    projects ||--o{ animations : contains
    users o|--o{ animations : reviews
    animations ||--o| animation_assets : has
    animations ||--o{ generation_jobs : queues
    generation_jobs ||--o| generation_job_assets : snapshots
    animations ||--o| animation_revision_links : next_version
    animations ||--o| animation_revision_links : previous_version
    app_seed {
      varchar version PK
    }
```

12 表核对：`users`、`roles`、`permissions` 是身份与定义；`user_roles` 和 `role_permissions` 关联授权；`projects`、`animations` 管理项目和动画；`animation_assets` 保存 PNG、切分和逐帧时长；`animation_revision_links` 记录版本关系；`generation_jobs` 管作业状态，`generation_job_assets` 留输入输出与快照；`app_seed` 记录初始化版本。表结构见 [schema.sql](../backend/src/main/resources/schema.sql)，数据库升级看 `BusinessTimestampMigration`。

## API 路由速查

以下所有路径都以 `/api` 起始。令 P 为 `/projects/{projectId}`，A 为 `P/animations/{id}`，J 为 `A/jobs/{job}`。

| 用途 | 方法与路径 |
| --- | --- |
| 健康、CSRF、当前用户 | GET `/health`、`/csrf`、`/me` |
| 账号入口 | POST `/register`（JSON）、`/login`（表单）、`/logout` |
| 项目 | GET/POST `/projects`；GET `/projects/page`（q/page/size）；GET/PUT/DELETE P |
| 动画 | GET/POST `P/animations`；GET/PUT/DELETE A |
| 精灵表 | GET/POST `A/asset`；GET `A/asset.png` |
| 项目提审 | GET `/projects/reviewers`；POST `A/submit`、`A/revision` |
| 审核 | GET `/reviews`、`/reviews/{id}/asset`、`/reviews/{id}/asset.png`；POST `/reviews/{id}/decision` |
| 导出 | GET `A/export`、`A/export/godot` |
| 颜色处理任务 | GET/POST `A/jobs`；POST `J/run`、`J/cancel`、`J/retry`、`J/apply`；GET `J/source.png`、`J/result.png` |
| 用户管理 | GET/POST `/admin/users`；PUT 子路径 `/{id}/roles`、`/{id}/enabled`、`/{id}/password`；DELETE `/admin/users/{id}` |
| 角色管理 | GET/POST `/admin/roles`；PUT/DELETE `/admin/roles/{id}`；PUT `/admin/roles/{id}/permissions`；GET `/admin/permissions` |

现状：[错误 JSON](api-errors.md) 已统一；成功的普通 JSON 仍是现有记录或列表，尚未整体迁移。PNG/ZIP 保持二进制，204 保持空响应。若以后改成功结构，需同步 Vue、MockMvc、Python 验收，再走完整浏览器流程，不能只改服务端。

## 评分证据在哪里

| 检查 | 代表性证据 |
| --- | --- |
| 注册与认证 | `FoundationTest`：duplicateUsernameRejected、wrongPasswordRejected、passwordStoredAsHash、logoutInvalidatesSession |
| RBAC 与归属 | 同文件：ordinaryUserCannotManageRoles、adminPermissionsReflectAfterRelogin、adminUserLifecycle、ownerCrudAndIsolation |
| 项目与动画 | 同文件：projectSearchAndPaginationAreOwnerScoped、animationCrudAndOwnerIsolation、reviewAssignmentAndImmutableRevision |
| 素材与导出 | 同文件：spriteExportKeepsExactPixelsAndTiming、changedOrderedDurationsInvalidateJobEvenWhenImageAndTotalMatch、godotExportPreservesAtlasAndNonUniformTiming |
| 初始化与持久化 | `DatabaseSeedTest`、`tools/grading-demo-smoke.py`、`tools/timestamp-upgrade-smoke.py`；见 [实际环境和结果](runtime-verification.md) |
| 浏览器加分候选 | `tools/browser-smoke.py` 对打包版用独立会话走登录、上传、审核、导出、退出；额外展示不挤占核心五分钟。只申请已做实的项；当前不声明 WebSocket、生成式 AI、Docker Compose 或公网部署加分。 |

验收前确认有效提交数与实际截止前 48 小时比重、本人说明、仓库访问、真实覆盖率截图和单独个人简历；任务书的每项还需对照现场或最终材料。
