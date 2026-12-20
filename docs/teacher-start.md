> 请使用 feat/project-foundation 分支，先按当前 README 操作。下文保留手工启动路径。

# 验收启动：一个 JAR，浏览器一个入口

这是 H2 单机演示；不需要安装 MySQL 或启动第二个 Node 进程。首次构建需要能下载 Maven 和 npm 依赖。需要 JDK 21、Maven 3.9、Node.js 22 或 24 和项目私有仓库访问权限。请打开[功能分支 feat/project-foundation](https://github.com/chengjiang-zi/pixel-animation-studio/tree/feat/project-foundation)。默认 main 不是验收版本。已有克隆时执行 `git fetch origin` 和 `git switch feat/project-foundation`；如果本地没有该分支，执行 `git switch --track origin/feat/project-foundation`。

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
