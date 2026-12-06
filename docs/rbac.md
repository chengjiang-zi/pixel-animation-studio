# 权限管理初版
管理员只能在初次启动时通过环境变量 PIXEL_ADMIN_USERNAME / PIXEL_ADMIN_PASSWORD 创建。密码至少12字符、含字母和数字；不能使用已有普通用户的用户名，禁止将密码保存到仓库。启动后去掉这两个环境变量。
管理接口 /api/admin/users、/api/admin/roles、/api/admin/permissions；PUT /api/admin/users/{id}/roles、/enabled；POST /api/admin/roles、PUT /api/admin/roles/{id}、DELETE /api/admin/roles/{id}、PUT /api/admin/roles/{id}/permissions。仅 RBAC_ADMIN 权限可调用。管理员角色和默认管理权限受保护，不能通过普通用户注册或其他角色获得。调整权限后重新登录生效。普通用户创建/修改/删除、管理员前端，以及当前已登录停用用户会话的立即失效处理还需继续开发。
独立数据库回归：在仓库根目录执行 java -cp <H2-2.3.232-jar> tools/SeedCheck.java。已在 H2 以 MySQL 兼容模式运行并通过，未验证真实 MySQL 或 Spring Boot 应用.
