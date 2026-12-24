> 以下为早期版本的记录或操作参考。当前工作区的证据、命令及限制见[本轮核查](course-audit.md)和[双窗口验收](additional-features.md)。

> 请使用 feat/project-foundation 分支，先按当前 README 操作。下文保留手工启动路径。

# Windows 本地交接｜从启动到答辩

这是自己练习和现场验收的入口。首次只做一条线：**创建动画 → 导入精灵表 → 审核 → 导出并核对帧时长**。先不用学完 Spring Boot。

## 1. 拉取真正的验收版

先确认工具：`git --version`、`java -version`（21）、`mvn -v`（3.9，且显示 Java 21）、`node -v`（22 或 24）、`npm -v`。以下使用 PowerShell。用有私有仓库权限的 GitHub 账号；首次构建需要能连 Maven 与 npm。

没克隆过，在准备存放代码的目录运行：

```powershell
git clone --branch feat/project-foundation https://github.com/chengjiang-zi/pixel-animation-studio.git
cd pixel-animation-studio
```

已有仓库先运行 `git status --short`。有未提交改动先保留，不运行强制重置；干净时执行：

```powershell
git fetch origin
git switch feat/project-foundation
git pull --ff-only
git log -3 --oneline
```

本地尚无功能分支时，改用 `git switch --track origin/feat/project-foundation`。默认 `main` 不是验收版。若快进失败，保留本地状态再查看差异，不强推。

## 2. 先构建，再在独立的临时库启动

在仓库根目录：

```powershell
cd frontend
npm ci
npm run build
cd ..
mvn -f backend/pom.xml -Pdemo clean verify
```

每一步无报错再往下。应看到 `BUILD SUCCESS` 并生成 `backend/target/pixel-studio-0.1.0-SNAPSHOT.jar`。首次可能比后续慢；不要为绕过问题跳过测试。

开一个新的 **PowerShell 7.1+** 窗口，定位到仓库根目录。以下将 JAR 复制到唯一临时目录，使用明确的本地 H2 地址；后续即使在源码目录跑 `clean verify`，也不会清除正在演示的 JAR。密码只在此终端输入，不发到聊天、不写入 Git。三条密码必须不同，且每条须为 12–60 位含字母和数字的可打印无空格 ASCII。

```powershell
$demo = Join-Path ([IO.Path]::GetTempPath()) ('pixel-demo-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path $demo -ErrorAction Stop | Out-Null
Copy-Item 'backend/target/pixel-studio-0.1.0-SNAPSHOT.jar' -Destination $demo -ErrorAction Stop
Set-Location $demo
$env:DB_URL = 'jdbc:h2:file:./storage/pixel-studio;MODE=MySQL;DATABASE_TO_LOWER=TRUE'
$env:DB_USER = 'sa'
$env:DB_PASSWORD = ''
$env:PIXEL_GRADING_DISPOSABLE = 'true'
$env:PIXEL_GRADING_ADMIN_PASSWORD = Read-Host '管理员演示密码' -MaskInput
$env:PIXEL_GRADING_CREATOR_PASSWORD = Read-Host '创作者演示密码' -MaskInput
$env:PIXEL_GRADING_REVIEWER_PASSWORD = Read-Host '审核员演示密码' -MaskInput
java -jar pixel-studio-0.1.0-SNAPSHOT.jar --server.address=127.0.0.1 --spring.profiles.active=grading-demo
```

看到启动完成，浏览器打开 [本机首页](http://127.0.0.1:8080/)；[健康检查](http://127.0.0.1:8080/api/health) 正常返回 `{"code":"OK","message":"","data":{"status":"UP"}}`。8080 已占用时将命令加上 `--server.port=8081`，浏览器也换 8081。日常数据库不要用这个演示配置。停止用 Ctrl+C，随后关闭演示终端。需要重启并保留演示数据时须回到同一临时目录，见 [账户说明](grading-demo.md)。`-Pdemo` 是 Maven 打包选项；`grading-demo` 是程序运行时配置，作用不同。

## 3. 不用自己的素材也能做一遍

在**另一个** PowerShell 窗口复制以下命令，生成独立的小样图；终端会打印完整文件路径：

```powershell
$sample = Join-Path ([IO.Path]::GetTempPath()) ('pixel-rehearsal-' + [Guid]::NewGuid().ToString('N') + '.png')
[IO.File]::WriteAllBytes($sample, [Convert]::FromBase64String('iVBORw0KGgoAAAANSUhEUgAAAEAAAAAQAQMAAACcKetqAAAABlBMVEUAAACXOdWlBrxbAAAAAnRSTlMA/1uRIrUAAACbSURBVHgBAZAAb/8AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAeAAPAAHgADwAeAAPAAHgADwAeAAPAAHgADwAeAAPAAHgADwAeAAPAAHgADwAeAAPAAHgADwAeAAPAAHgADwAeAAPAAHgADwAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAACufQ0hRQyZ6gAAAABJRU5ErkJggg=='))
$sample
```

1. 用 Chrome 普通窗口登录 `demo_creator`。新建一个项目，再建一个动画，参考 FPS 填 10。在动画的精灵表处选择样图：**单帧宽度 16、单帧高度 16（系统会算出 4 列）、帧时长 `80,160,100,60`（毫秒）**，点**保存精灵表**。预览应是四帧。给动画选择 `demo_reviewer`，再提交审核。
2. 用 Chrome 无痕窗口登录 `demo_reviewer`，到审核工作台确认图和时长，点通过。另开 Edge 普通窗口登录 `demo_admin`，只确认权限管理可见即可。不要用同一个浏览器的多个无痕窗口充当不同角色，它们仍可能共享会话。
3. 回创作者刷新项目，找到**已通过的那一版**，下载逐帧 ZIP。用 Windows 解压，打开 `animation.json`，核对顺序及 `duration_ms` 依次为 80、160、100、60。草稿也可由创作者导出；通过审核的意义是**固定住那一版**，不是打开下载按钮。
4. 做完以上，再试一个新的草稿：对同图、同布局、时长 `80,160,100,60` 创建处理任务。重新选同一张图，改成 `80,120,140,60` 并保存。运行旧任务后试应用，应被拒绝；图没变，总长仍是 400 ms，但第 3 帧已经从 240 ms 提前到 200 ms。新建并运行的任务可以应用，不能覆盖新时长。这个精确案例有后端测试，不是已经完成的 Windows 手工验收。

## 4. 答辩先懂三个问题

- **后端干了什么？** 浏览器发请求；Controller 接收，Service 判断归属、状态和是否允许，Repository 执行 SQL。以项目搜索为例：检查页码和关键词，然后用同一条件查总数和本页的数据。项目和动画两套 CRUD 已拆分；其他业务模块也通过各自的 Repository 访问数据库。
- **权限和归属有什么不同？** 登录审核员请求管理员接口是 403；退出后请求自己的账户是 401；另一个已登录创作者去读不属于自己的项目，项目查询因为同时匹配项目 ID 和所有者而返回 404。角色更改后重新登录；账号停用后，已有会话在下一次受检查的请求上失效。
- **为什么旧任务不能直接应用？** 任务保存了排队时的图片、切分和各帧时长。应用前检查草稿是否还是当时的输入，就算总长一样也不能把旧结果覆盖上去。当前颜色处理是确定性的量化，不是生成式 AI。

熟悉操作后再跑 [五分钟演示与三分钟问答](browser-acceptance.md)。验收时在源码窗口现场运行 `mvn -f backend/pom.xml -Pdemo clean verify`（提前构建 Vue、缓存依赖），打开这次生成的 `backend/target/site/jacoco/index.html`，不要用 README 的云端截图代替现场结果。浏览器自动化可单独准备加分展示，具体由老师评定。

## 5. 交给自己的最终检查

- [ ] 自己在 Windows 从新克隆构建，完成三角色和导出，记录耗时、提交号以及失败步骤。
- [ ] 核对老师已确认选题、正式截止时间、实际可读的私有分支和密码交付方式；不要把真实密码写进仓库，也不将私库改公开。
- [ ] 用学校要求的方式补实名、学号、单人分工与本人实际完成的工作，另交如实描述本项目的个人简历。补交真实的 AI 核心提示、本人复核记录和现场实际覆盖率记录；缺失的历史记录不补编。
- [ ] 本版仍需核对最后 48 小时的 Git 提交占比；MySQL 未做实库验收，不能把 H2 的结果当 MySQL。
- [ ] 现有环境与结果见 [实测记录](runtime-verification.md)。改代码前运行后端测试；在自己分支小步修改、复测再提交，不提交 `target`、`node_modules`、`storage`、个人配置或密码。
