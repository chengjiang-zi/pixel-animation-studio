> 本地修订：删除项目和动画需要 PROJECT_DELETE。PROJECT_WRITE 管新增、修改、提审和任务。权限矩阵以当前 README 和验收索引为准。

# 权限管理初版
管理员只能在初次启动时通过环境变量 PIXEL_ADMIN_USERNAME / PIXEL_ADMIN_PASSWORD 创建。密码至少12字符、含字母和数字；不能使用已有普通用户的用户名，禁止将密码保存到仓库。启动后去掉这两个环境变量。
管理接口 /api/admin/users、/api/admin/roles、/api/admin/permissions；PUT /api/admin/users/{id}/roles、/enabled；POST /api/admin/roles、PUT /api/admin/roles/{id}、DELETE /api/admin/roles/{id}、PUT /api/admin/roles/{id}/permissions。仅 RBAC_ADMIN 权限可调用。管理员角色和默认管理权限受保护，不能通过普通用户注册或其他角色获得。调整权限后重新登录生效。用户创建/密码修改/删除、管理员前端及停用/删除用户的会话校验见下节。
独立数据库回归：在仓库根目录执行 java -cp <H2-2.3.232-jar> tools/SeedCheck.java。已在 H2 以 MySQL 兼容模式运行并通过，未验证真实 MySQL 或 Spring Boot 应用.

## 用户管理补充
POST /api/admin/users 创建普通创作者；PUT /api/admin/users/{id}/password 重置密码（用户名固定）；DELETE /api/admin/users/{id} 删除无业务数据的用户。已登录的停用/删除账户在下次请求时拒绝并注销；会话绑定不可变账户 ID，避免同名账户重建后继承旧会话。管理员 UI 通过实际 API 调用，前端按权限显示项目及管理入口。

## 管理员现场操作

- 给单个用户加角色时，在用户列表按用户名搜索，选择“快速添加角色”。已有角色保留。展开“查看权限来源”，可逐项核对角色提供的权限。取消同一权限的一个来源时，其他角色仍可能授予它。点击“保存角色”后请目标用户重新登录。
- 需要单独给某人只读权限时，新建专用角色，在角色列表选择“只读项目”模板，确认勾选后点“保存权限”。给目标用户分配该角色，取消其他授予写入或删除权限的角色，保存后重新登录核对。
- 模板替换当前勾选项，保存前还能逐项调整或撤销。修改共享角色会影响所有使用它的账号。管理权限和内置管理员仍受保护。
