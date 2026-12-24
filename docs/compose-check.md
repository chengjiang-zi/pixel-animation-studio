# 三服务装配包离线预检

[预检工具](../tools/verify-compose.py) 只读核对 [装配脚本](../tools/prepare-compose.py) 的原始输出。通过表示文件、清单和本项目的静态配置相符。**没有启动容器，无法据此认定三服务联调成功。**

## 本轮结果

早期 7 文件包遗漏 CSS 使用的飞行猫和可下载样图。修正后在五轮构建中分别装配并复验 9 个文件。测试副本删去任一张图，预检均拒绝。见[各轮实际输出](evidence/acceptance-20261221/maven.txt)。未执行 Docker 命令，未配置数据库凭据。

## 在仓库根目录重跑

使用已有 Python 3 和 PyYAML。缺少 PyYAML 时请切换到已有该库的解释器。预检不安装依赖，不要求提供任何口令、环境变量或外部凭据文件。

准备同一版本的两份独立原件。后端须是未启用 `-Pdemo` 的 Spring Boot 可执行 JAR。排除 [README 第 9 节](../README.md#9-本地运行) 生成的内嵌 Vue 演示包和 Maven 的 `.jar.original`。前端使用完整的 Vite 构建目录，内含 `index.html` 和 `assets/`。下列路径是示例，先确认它们确实对应这两份原件。仅凭 JAR 文件名无法判断是否内嵌前端。

在 PowerShell 中为每次装配选一个尚不存在的目录。保留原件和装配目录供再次比对。

```powershell
$jar = 'backend/target/pixel-studio-0.1.0-SNAPSHOT.jar'
$dist = 'frontend/dist'
$out = Join-Path ([System.IO.Path]::GetTempPath()) ("pixel-compose-" + [guid]::NewGuid().ToString('N'))
python -X utf8 -B tools/prepare-compose.py --jar $jar --dist $dist --out $out
if ($LASTEXITCODE -ne 0) { throw '装配失败，请核对独立后端包和前端构建目录。' }
Write-Output "装配目录为 $out"
python -X utf8 -B tools/verify-compose.py --jar $jar --dist $dist --out $out
if ($LASTEXITCODE -ne 0) { throw '离线预检未通过。' }
```

已有装配目录时，将 `$out` 设为包含 `compose.yaml` 和 `SHA256SUMS` 的目录，沿用装配时的 `$jar` 和 `$dist`，只重跑最后两行。工具拒绝用包内文件自身充当原件。若交付目录另放了说明文档，请保留交付目录，使用原件重新装配到新目录核对。不要删除旧文件或手工改写清单。

退出码 0 表示全部通过，1 表示检查失败或缺少 PyYAML，2 表示参数错误。以最后的“离线预检通过”为准。中途某一项通过不能代替整体结果。

## 核对内容

| 对象 | 通过条件 |
|---|---|
| 文件和清单 | 仅允许 [仓库三份配置](../deploy/compose/)、`runtime/pixel.jar`、`runtime/www/index.html` 、入口引用的资源及两张 PNG 样图，另有 `SHA256SUMS`。当前一份 JS、一份 CSS 和两张 PNG 样图共核对 9 个文件。清单无重复、漏项、越界路径或多余条目。每份文件的 SHA-256 同时匹配清单和独立原件。检查固定目录和文件，拒绝空文件、链接和额外目录。 |
| 服务和网络 | 仅有 frontend、backend、db，镜像分别为 `nginx:alpine`、`eclipse-temurin:21-jdk`、`mysql:8.4`，均禁止拉取。仅前端发布 `127.0.0.1:18769:80`。前端仅接入 api，数据库仅接入内部 data 网络，后端连接两者。 |
| 卷和凭据 | MySQL 使用 `mysql_data:/var/lib/mysql`。JAR、Ready.java、站点目录和 Nginx 配置只读绑定，禁止自动创建宿主路径。用户名和两个凭据文件只接受规定的外部必填引用。后端通过配置树接收应用密码，不能挂载数据库管理密码。禁止额外环境项、`env_file` 和包内 `.env` 等附带文件。 |
| 启动和健康检查 | 数据库使用本机 TCP 探针。后端等待数据库健康，执行 Ready.java 检查 8080 上的 `/api/health`、HTTP 200、`OK` 和 `UP` 标记。前端等待后端健康，经 Nginx 探测同一路径。检查定时参数、静态目录、页面回退、接口转发及 WebSocket 升级指令。 |
| 后端 | 检查 JAR 条目与校验、Spring Boot 启动入口、项目关键类和 Connector/J 驱动入口。排除内嵌静态站点和额外应用资源。包内 `application.yml`、`schema.sql`、`data.sql` 与[当前资源](../backend/src/main/resources/)逐字节一致，并核对数据源占位符。 |
| 前端 | 入口有唯一的 `#app`、本地模块脚本和样式表。逐项核对引用文件和 Vue 运行时标记。装配时还复制 assets/flying-cat.png 和 assets/four.png，核对样图原件及 CSS 中受支持的资源路径。不接受额外 @import 和未声明的外部资源。 |

## 证据边界

- 比对基准是当前工作树和指定原件。若二者都已变动，须先确认版本来源。哈希一致无法证明提交来源、干净构建或所有字节码与源码一致。
- 只核对允许的凭据引用、配置字段和文件范围。不会展开变量、访问外部文件或输出配置值。无法证明两个外部路径实际不同、权限正确，也无法排除任意二进制或脚本内部隐藏的敏感内容。
- 不调用容器工具，不编译 Java，不启动站点、不发请求。镜像可用性、端口占用、实际网络隔离、卷持久化、MySQL 建表与认证、探针响应、WebSocket 和页面交互均待独立运行验证。另见[三服务准备说明](zero-cost.md)。
## 本机启动入口

单 JAR 演示网站占用 18768 时，Compose 使用独立的 18769。两套服务的数据与账号相互独立。MySQL 容器不会自动读取课堂账号 Word。

在仓库根目录用 `./tools/start-compose.ps1 -PackagePath $out` 核对装配清单。也可将脚本复制到装配目录的上一级，并让装配目录命名为 package。脚本默认只核对文件，完整预检仍需前文的 Python 命令。

仅在获准启动本地容器、已确认同名项目及卷归属、Docker Desktop 的 Linux 引擎可用、本地已有全部镜像、外部凭据已按 zero-cost.md 准备后，运行 `./tools/start-compose.ps1 -PackagePath $out -Start`。该入口禁止自动拉取和构建。若原有项目已启动，先核对状态，避免重复运行。

启动后确认三个服务健康，通过 18769 注册临时用户，保存四帧动画并查看预览。在装配目录运行 `docker compose stop` 后重新启动，再登录核对项目与帧内容。保留 MySQL 卷。三角色审批和实时推送另需独立授权的演示身份。容器运行、MySQL 持久化和实际代理转发仍待验证。
