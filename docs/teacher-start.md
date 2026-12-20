# 教师验收入口与注册排查

请打开 [feat/project-foundation 功能分支](https://github.com/chengjiang-zi/pixel-animation-studio/tree/feat/project-foundation)。默认分支 main 与本次交付不同。请使用新目录并先检查 `git status`，保留已有改动。

## 推荐使用三角色演示模式

具备 JDK 21、Maven 3.9、Node 22 和 PowerShell 7.1 以上版本时，在仓库根目录运行以下命令。首建需要已有依赖或可用的依赖源。构建成功后，脚本在全新临时目录运行内含 Vue 的 JAR，用本机输入的三份不同口令初始化 H2 文件库。

```powershell
pwsh -NoProfile -File ./tools/grade.ps1 -Build -Port 18767
```

已有本次构建时可去掉 `-Build`。只做预检可用 `pwsh -NoProfile -File ./tools/grade.ps1 -CheckOnly -Port 18767`。端口占用时另选空闲端口，不必停止别的程序。按提示依次为 demo_admin、demo_creator、demo_reviewer 输入不同的 12–60 位含字母和数字的口令。终端输入有掩码。无需把口令写到文件，在课堂也不要投屏展示。等待 [健康检查](http://127.0.0.1:18767/api/health) 的 data.status 为 UP，再开[本机页面](http://127.0.0.1:18767/)。停止服务按 Ctrl+C。每次重启演示脚本会换库，上次账号不会自动出现在新库。

## 注册失败时依次检查

1. 先确认打开的是有后端的本机页面，地址以脚本输出为准。GitHub 仓库页、离线答辩页和单独打开的 dist/index.html 均不能注册。看到 Failed to fetch 时先检查服务还在运行、端口和健康接口，再检查是否混用了新旧前端。
2. 填写 3–50 位字母、数字或下划线用户名。密码用 6–60 个可打印的半角非空格字符，必须含英文字母和数字。点 **注册**。表单中直接按回车默认是登录。
3. 成功响应 201，前端接着自动登录。若 409，换一个未用过的用户名，或使用已有账号登录。密码错误和用户名不存在都显示同类登录错误。
4. 注册只得到创作者角色。演示审核或管理请用上面初始化的账号，三个角色应分开浏览器会话。查看“我的权限”确认当前身份。
5. 没有复现当时的错误时，不猜之前输入了什么。定位问题只记录错误提示和状态码，避免外发 Cookie、口令和请求正文。

[五轮证据](evidence/acceptance-20261221/README.md) · [课堂时间表](defense/script.md) · [运行校验](../README.md#11-测试与覆盖率)

## 旧的单管理员手工引导

下面保留另一套手工启动方式，适用于单独了解管理员初始化。完成上面的三角色启动后**不必再运行以下命令**。

## 构建
在仓库根目录执行（PowerShell、bash 均可逐行运行）：

```sh
cd frontend
npm ci
npm run build
cd ..
mvn -f backend/pom.xml -Pdemo clean verify
```

`-Pdemo` 将上一步的生产前端打进 JAR。若前端没有页面，先确认 `frontend/dist/index.html` 已生成再打包。不需要从仓库提交 dist、node_modules、数据库或打包产物。只检查后端可用 `mvn -f backend/pom.xml clean verify`。

## 首次启动（PowerShell 7.1+）
在仓库根目录执行，密码使用自己选的 12–60 位英文字母和数字组合，不写进仓库或命令历史：

```powershell
$env:PIXEL_ADMIN_USERNAME = 'demo_admin'
$env:PIXEL_ADMIN_PASSWORD = Read-Host '设置演示管理员密码' -MaskInput
java -jar backend/target/pixel-studio-0.1.0-SNAPSHOT.jar --server.address=127.0.0.1
```

macOS/Linux 可用 `export PIXEL_ADMIN_USERNAME=demo_admin`、`read -rsp '设置管理员密码: ' PIXEL_ADMIN_PASSWORD; export PIXEL_ADMIN_PASSWORD` 后执行同一条 Java 命令。浏览器打开 http://127.0.0.1:8080/。默认在启动目录的 `storage` 下保存 H2 数据；管理员已存在时，重启不重置密码。用 Ctrl+C 停止，不要删除工作数据库。

## 验收账户和演示
[Windows 从零交接](windows-handoff.md) 提供独立演示库和四帧练习素材。想一次准备三角色，可用 [临时 H2 的 grading-demo 配置](grading-demo.md)；它是运行选项，不是 Maven 的 -Pdemo。以下为手工设账号的路径。

1. 管理员：用刚设置的账号登录，打开权限管理，建独立审核账户。保存角色时去掉创作者，只勾选审核员。
2. 创作者：用独立会话自行注册，建立项目和动画；上传 PNG，运行并应用处理结果，再提交审核。
3. 审核员：用独立浏览器会话登录，打开审核工作台，核对图与时长并通过。回创作者打开已审核版本，下载 ZIP 或创建下一版。

三个角色用不同浏览器会话，例如 Chrome 普通窗口、一个 Chrome 无痕窗口和 Edge 普通窗口；多个 Chrome 无痕窗口仍会共享会话。重启必须从同一目录运行，避免打开另一套相对路径的数据库。

[完整五分钟流程](browser-acceptance.md) | [实测记录](runtime-verification.md)。这条启动路径使用 H2，不等同于 MySQL 验收。正式验收前需确认老师能访问私有仓库和功能分支，个人信息仅按课程要求在授权的私有材料中补齐。

云端冷启动复测：从干净源码目录和空 Maven/npm 缓存开始，工具已装且网络可达时，构建并通过完整浏览器验收共 59 秒。它不包括安装工具或获取私有仓库权限。
