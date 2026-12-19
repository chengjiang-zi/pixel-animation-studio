# 可选：一次性三角色验收账号

默认启动不创建三角色账号。只有启用 Spring 运行配置 `grading-demo`，并声明 `PIXEL_GRADING_DISPOSABLE=true`，才会在空 H2 数据库首次启动时创建三账号。Maven 的 `-Pdemo` 只打包前端，不启用账号初始化。不要给日常数据库或 MySQL 启用 grading-demo。

| 登录名 | 唯一角色 | 首次启动的密码变量 |
|---|---|---|
| demo_admin | ADMIN | PIXEL_GRADING_ADMIN_PASSWORD |
| demo_creator | CREATOR | PIXEL_GRADING_CREATOR_PASSWORD |
| demo_reviewer | REVIEWER | PIXEL_GRADING_REVIEWER_PASSWORD |

在本地运行环境设置三条**不同**的随机密码，均为 12–60 个可打印非空格 ASCII 字符，含字母和数字。不要把值发到聊天、写进 README、提交或录屏。账号名可公开，密码自选。

1. 按 [验收启动](teacher-start.md) 构建 JAR。复制到新的临时目录，在该目录启动（默认相对路径会生成独立 H2）；确认当前没有继承指向日常库的 `DB_URL`。
2. 临时设置上述四个环境变量，再执行 `java -jar pixel-studio-0.1.0-SNAPSHOT.jar --server.address=127.0.0.1 --spring.profiles.active=grading-demo`。本配置不走普通管理员初始化。
3. 在三个隔离的浏览器会话分别登录。第二次启动不会覆盖已有角色或密码，也不要求重新提供首次密码；仍须明确设置临时库标记。不需要继续用时直接关停演示并移除临时目录。
4. 自动化验收：`python tools/grading-demo-smoke.py --jar backend/target/pixel-studio-0.1.0-SNAPSHOT.jar`。脚本在临时 H2 中验证默认配置、显式初始化及重启保留。

也可以不启用此配置，继续按 [手工三角色路径](teacher-start.md) 演示。
