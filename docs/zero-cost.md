# 零预算验收与三服务运行条件

**当前可用的是本机 Spring Boot + Vue + H2 文件库路径。** 建议用它做基础演示。三服务包仅供后续获准后在已有环境验证，暂不申报部署分。没有公网地址、已上线实例或容器运行成功的证据。

## 1. 核查结论

| 路径 | 存储和访问范围 | 证据与限制 |
|---|---|---|
| 现有本地演示 | 127.0.0.1 仅供运行它的电脑访问。H2 文件取决于启动目录 | 原演示目录中检测到 pixel-studio.mv.db，未读取或复制用户数据库。旧展示进程不代表当前源码 |
| 本轮自动化验证 | 本机临时 Tomcat、内存 H2、三个 Chrome 上下文 | [测试摘要](evidence/final-run.txt)显示 69 项和真实浏览器通过。另有[文件 H2 升级](evidence/h2-upgrade.txt)，不等于 MySQL 或 Compose 实测 |
| Compose 三服务 | 预定仅绑定 127.0.0.1:18768。MySQL 使用命名卷 | 原仓库没有 Compose、Dockerfile 或运行报告。现已准备配置和本机产物，尚未启动，不是公网地址 |
| 免费公网 | 必须保留真实 Spring Boot 和持久数据库 | 目前没有经验证的、可长期零支出且无需新凭据的公网地址。不要为课程附加分购买服务 |

本机 PATH 未发现 docker、docker-compose、podman、nerdctl、nginx、mysqld 或 mysql。未在常见路径或服务中找到可用的 Docker Desktop 和引擎。存在 wsl.exe，但当前用户 WSL 注册位置未列出发行版。这不能证明所有磁盘上都不存在软件。未启动 WSL，未检查未授权的远程引擎。本轮未安装或下载软件、未拉镜像、未创建或配置凭据、未运行服务或修改安全设置。

## 2. 三服务预备包

[离线装配与预检说明](compose-check.md)包括运行前后检查。旧的 7 文件包未带两张样图，不能用作本版验收。

[Compose 配置](../deploy/compose/compose.yaml) · [Nginx 配置](../deploy/compose/default.conf) · [Java 健康检查](../deploy/compose/Ready.java) · [离线装配脚本](../tools/prepare-compose.py)

| 服务 | 本地镜像要求 | 配置意图 |
|---|---|---|
| frontend | nginx:alpine | 仅对本机提供 Vue。/api/ 原路径转发给 backend，传递原始 Host 和 WebSocket 升级头。入口请求上限 9 MiB |
| backend | eclipse-temurin:21-jdk | 运行独立 Spring Boot JAR，内部端口 8080，探测 /api/health。JDK 用于直接执行 Ready.java |
| db | mysql:8.4 | MySQL 3306 只在内部网络，命名卷 mysql_data 挂载 /var/lib/mysql，不对主机发布端口 |

三者都指定 pull_policy: never，缺镜像会失败，不应在本次约束下补拉。[Docker 对镜像策略的说明](https://docs.docker.com/reference/compose-file/container-spec/) 和 [依赖健康顺序](https://docs.docker.com/compose/how-tos/startup-order/)。数据库 ping 只表示监听可用，应用是否能连接并建表还要看后端和实际 SQL。前端健康检查经代理访问后端，仍需另验首页和 WebSocket。[Nginx 升级代理说明](https://nginx.org/en/docs/http/websocket.html)。

**已做的检查**：PyYAML 读取结构，检查三服务、健康依赖、仅回环端口、命名卷、内网、只读挂载、禁止拉取和外部必填引用。Java 21 已单独编译 Ready.java。离线装配检查了独立 JAR、Connector/J、SQL、当前业务类、HTML 引用的 JS/CSS 和 Vue、CSS 使用的两张四帧 PNG 样图，核对 9 个文件 SHA-256。源码与被测 backend/src/main 内容一致。预备包只含上述文件、说明和校验清单，无基础镜像、用户库、个人简历、私钥或口令。

**尚未做**：Docker 官方 CLI 解析、镜像与 CPU 架构匹配、Nginx 配置实际解析、容器启动和探针、MySQL 8.4 实库初始化、驱动认证、时区和排序规则、同源 WebSocket、重建保留、备份恢复。打包成功和 Python 解析都不能取代这些验证。没有运行需要初始化新数据库凭据的 mysql-smoke.py。

### 后续获准才执行

1. 使用学校已授权、可零支出使用的 Linux 容器主机，确认有 Compose v2 和三个匹配的本地镜像。缺失时停止，不自行安装或下载。未核验任何商业许可或主机配额。
2. 必须经用户另行批准并具有可用的独立数据库身份及两个外部口令文件。模板中 COURSE_DB_USER、COURSE_APP_SECRET_PATH、COURSE_ROOT_SECRET_PATH 是未赋值的必填引用。缺少即停止，不使用默认口令。根口令只供数据库，本应用只读取应用库口令。[Compose secrets](https://docs.docker.com/compose/how-tos/use-secrets/) 和 [Spring 配置树](https://docs.spring.io/spring-boot/3.5/reference/features/external-config.html)。实际读取、文件格式及访问权限待实测。
3. 本机预备包解压后进入含 compose.yaml 的目录。若只有源码，先取得普通 Maven 后端包和配套的 Vite dist，再用 `python tools/prepare-compose.py --jar backend/target/pixel-studio-0.1.0-SNAPSHOT.jar --dist frontend/dist --out 新的输出目录` 装配。脚本不安装依赖、不联网、不读取口令、不启动容器。需保证预构建产物可信且对应同一版本。
4. **仅在明确同意部署且前置条件均满足后**，先用 `docker compose config --quiet` 核验，再用 `docker compose up -d --wait --pull never` 作为单命令启动候选。它针对预构建包，不是裸源码直接运行。若已存在同名工程或卷，先确认归属，使用隔离工程名，避免接触已有数据。
5. 普通 MySQL 启动不会触发 H2 专用 grading-demo，不自带三角色账号。现有演示账号和数据不会自动迁移。管理员初始化与角色分配需单独批准，随后才能做三角色联调。Compose 中没有开启 AI 或连接宿主机模型。
6. 核验三个容器健康、首页、实际 JDBC 数据库类型、13 张表、上传四帧、提交/通过免刷新、日志、ZIP 帧序与时长。先备份，再在保留卷的情况下重建，重新登录后比对同一素材与任务结果。停止时保留卷；删除卷会丢失数据，命名卷本身不是备份。保留脱敏截图及运行输出后再决定申报。**此项不要求公开网站。**

## 3. 数据到底保存在哪里

- [application.yml](../backend/src/main/resources/application.yml) 默认连接相对路径 jdbc:h2:file:./storage/pixel-studio，使用 MySQL 兼容模式。工作目录改变可能打开另一套空库，文件可持久化的前提是运行目录本身保留。
- [AssetController](../backend/src/main/java/cn/pixelstudio/AssetController.java) 读取 MultipartFile 字节。[AssetService](../backend/src/main/java/cn/pixelstudio/AssetService.java) 校验格式、尺寸和时长，单文件上限 8 MiB，请求上限 9 MiB。[AssetRepository](../backend/src/main/java/cn/pixelstudio/AssetRepository.java) 将图片存入 animation_assets.png，同时保存切分和时长。
- [GenerationRepository](../backend/src/main/java/cn/pixelstudio/GenerationRepository.java) 存储 generation_job_assets.source_png、result_png。版本复制见 [ReviewRepository](../backend/src/main/java/cn/pixelstudio/ReviewRepository.java)。导出 ZIP 在内存组装并下载，没有长期落到独立 uploads 目录。临时上传缓冲与长期存储要分开看。
- 用户、授权、项目、帧图、任务、版本、审计都依赖数据库。**只挂载 uploads 无法保留这些数据。** 同一素材的历史版本及任务快照会增加数据库占用，不能把免费容量简单除以单次上传上限来估算项目数。迁到 MySQL 时需备份二进制列，另行做数据迁移及核对。

## 4. Render 免费公网适配

依据本轮查阅的 [Render 免费服务官方说明](https://render.com/docs/free) 和 [持久磁盘说明](https://render.com/docs/disks)。

| 方案 | 限制及项目影响 | 判定 |
|---|---|---|
| Free Web + 默认 H2 | 免费 Web 文件系统临时，重启、重新部署或休眠均可能失去本地变更。无入站流量约 15 分钟会休眠，冷启动约 1 分钟，免费服务不能挂持久盘 | 不可用于需要保留数据的课程验收。丢失 H2 文件也会丢失其中的上传图和版本 |
| Free Web + Free Postgres | 免费库 1 GB，创建后 30 天到期，即不可访问，随后 14 天为升级宽限期，不是可免费继续使用的时间；不支持平台备份 | 不作为长期零预算方案，且当前代码并不兼容 |
| 免费静态站点 | 只能提供 Vue 文件，无法提供 Java、Session、MySQL、审核、WebSocket | 排除 |
| 已获学校许可的零费用主机 | 需已有持久存储、备份、对外访问许可、域名或入口、TLS 及运维支持 | 资源未确认。能否免费持续使用、是否允许公网访问均待核实 |

PostgreSQL 适配需要增加对应 JDBC 驱动、改造 [schema.sql](../backend/src/main/resources/schema.sql) 的 AUTO_INCREMENT、MEDIUMBLOB、ON UPDATE CURRENT_TIMESTAMP 和表内索引写法，并处理 [TimestampRepository](../backend/src/main/java/cn/pixelstudio/TimestampRepository.java) 目前只接受 H2/MySQL 的限制。还要复核 LOCATE 搜索、生成主键、二进制映射、种子和迁移脚本。不能只替换 JDBC URL。即使完成改造，免费库到期限制仍然存在。

若将来评估其他公网主机，需验证平台指定端口、可信代理下的 HTTPS/WSS 来源校验、空闲休眠后会话丢失与重新连接。现有本机回环访问和 Compose 的 127.0.0.1 映射都不会产生公网网址。零预算下不启用付费升级、超额计费、付费磁盘或外部付费模型。
