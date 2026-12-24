> 以下为早期版本的记录或操作参考。当前工作区的证据、命令及限制见[本轮核查](course-audit.md)和[双窗口验收](additional-features.md)。

# 2026-12-07 运行验证
- Node/Vite 前端生产构建通过。
- 云端 Java 运行时无 javac，Maven 网络解析失败。使用 Maven Central 官方 Spring Boot 3.5.0 BOM 中的版本下载 36 个运行依赖和 Eclipse ECJ 3.41.0，Java 21 编译全部后端源码成功。
- 真实 Spring Boot 3.5.0、Tomcat 10.1.41、H2 2.3.232 MySQL 兼容模式内存数据库启动成功。
- 真实 HTTP 冒烟第一次发现数据库返回 id 和 created_at 两个生成键导致 500；修复为只返回 id 后重新编译、启动，两次 HTTP 冒烟均通过，覆盖注册登录退出、项目/动画创建查询修改删除、所有权校验、管理员访问、用户管理、停用会话、约束删除。结果不等同于 Maven 测试套件或 MySQL 验收。
- 后续必须完成 Maven verify、至少 20 项后端真实测试、Service 行覆盖率 ≥60%，及实际 MySQL 和完整浏览器联调。
- 运行 tools/http-smoke.py 前，启动全新的本地测试数据库和专用测试管理员，设置 PIXEL_ADMIN_USERNAME、PIXEL_ADMIN_PASSWORD；默认访问 127.0.0.1:18081。脚本会创建测试用户、项目等，只能用于一次性测试库。

## 12:00 测试里程碑
- 新增 11 个独立断言测试，合计 20 个 Spring Boot MockMvc/JUnit 测试；实际运行 20/20 通过。
- JaCoCo 0.8.13 实测 Service LINE：ProjectService 14/14，AnimationService 17/21，RbacService 54/59，总计 85/94（90.43%）。
- 使用 JUnit Platform Console 1.12.2 与 ECJ 3.41.0，而非 Maven；Maven verify 的 JaCoCo 60% 门槛已配置，但 Maven 生命周期尚未验证。MySQL 实库、审核和生成任务仍待完成。
- 测试依赖为 Spring Test 6.2.7、Spring Boot Test 与 Test Autoconfigure 3.5.0、Spring Security Test 6.5.0、Hamcrest 3.0、JsonPath 2.9.0、json-smart/accessors-smart 2.5.2、ASM 9.7.1、Mockito 5.17.0、Byte Buddy/Agent 1.17.5、Objenesis 3.3、JUnit Platform Console Standalone 1.12.2、JaCoCo agent/CLI 0.8.13，均来自 Maven Central。备用命令 `bash tools/direct-test.sh` 使用本地已缓存的依赖；正常环境首选 `cd backend && mvn verify`。

## 17:00 审核版本里程碑
实际执行备用脚本，22/22 MockMvc 测试通过；Service LINE 113/121（93.39%）。Vue build 成功。新增审核员列表、分配、审核队列、通过/驳回、版本链及旧版本保护验证。仍为 H2，真实 MySQL、Maven 生命周期及浏览器联调未验证。

## 12月9日素材里程碑
22/22 MockMvc 测试全部通过（扩展原审核测试，真实 PNG 上传与透明/半透明/不透明计数，原始字节一致，审核员读取与隔离，版本复制与独立修改，禁止改已审核素材）。Service LINE 152/164 = 92.68%，Vue 构建通过。H2 与合成测试 PNG；尚未验证实际浏览器、MySQL、Maven 生命周期。生成任务及导出待完成。
- 后续独立导出里程碑：23/23 测试通过，Service LINE 167/179 = 93.30%，Vue 构建通过。逐帧 ZIP 导出验证原始 PNG 字节、半透明像素与非均匀帧时长；引擎实际导入尚待验证。

## 12月10日生成任务后端
24/24 MockMvc 通过，Service LINE 217/230（94.35%）。真实 PNG RGB 量化、alpha 保留、旧输入快照与新草稿冲突、任务状态和显式应用均有断言。实际 H2；服务重启测试、MySQL、Maven、浏览器仍待验收。
- 前端任务面板构建通过；增加历史输入读取与跨用户隔离断言，24/24 测试通过，Service LINE 219/232 = 94.40%。
- 实际执行 `python tools/job-restart-smoke.py`：启动 Spring Boot + Tomcat + H2 文件库，创建真实素材与任务、完成一个任务，关闭进程；离线将另一任务模拟设置为 RUNNING，重新启动新进程，验证 QUEUED 保留、RUNNING 转 FAILED、已完成结果字节保持、草稿未改变、排队任务可执行。此为真实双进程重启，RUNNING 行是人为构造而非实际强杀处理中任务。MySQL/Maven/浏览器仍待验证。

## 12月11日数据库初始化
- 将默认数据初始化改成显式 LEFT JOIN 去重，避开 MySQL INSERT SELECT 对目标表子查询的兼容风险。H2 实际验证 25/25 测试通过；新增独立数据库测试执行两次 schema/data，验证角色自定义名称、撤销权限保留以及默认数据不重复。
- 下载并执行官方 MySQL Community Server 8.4.7 初始化，InnoDB 初始化成功；实际启动在 UNIX Socket 被环境拒绝（Operation not permitted）处退出，尝试授权执行仍被拒绝。未完成 MySQL SQL、HTTP 或重启验收。
- 新增 `tools/mysql-smoke.py`：仅启动临时 MySQL 实例、随机端口和新测试库，计划验证冷启动、12张表、中文名称、素材/任务字节、权限修改及第二次应用启动。运行需 Java 21、官方 Connector/J 9.2.0 与 MySQL 8.4 二进制包，`MYSQL_HOME=/path/to/mysql python tools/mysql-smoke.py`；若需要附加共享库，以 MYSQL_LIB_PATH 指定路径。先通过 `bash tools/direct-test.sh` 编译。脚本目前只实际走到数据库初始化，后续断言未执行。
- 错误响应里程碑：27/27 测试通过（含无效密码不回显、错误登录与不存在账号响应一致、401/403/409 结构化响应），Service LINE 219/232 = 94.40%，Vue 生产构建通过。H2 环境测试，MySQL 与浏览器尚未通过。
- 项目分页里程碑：28/28 测试通过，Service LINE 228/241 = 94.61%，Vue 生产构建通过。搜索名称/描述、字面百分号、中文、分页顺序、跨账户隔离与非法页参数均有集成断言。真实浏览器尚未验收。

## 12月12日 Godot 原生导出
- 29/29 JUnit + MockMvc 通过，Service LINE 252/265（95.09%）。Godot 4.7.2 无界面实际导入 API 生成的 SpriteFrames ZIP，四帧图集区域正确，时长 80/160/100/60 ms，总计 400 ms，原图字节不变。非真实用户美术，未验证其他版本。
- 浏览器验收：实际 Chromium Headless + Vue/Vite + Spring Boot/Tomcat/H2，三个隔离会话完成角色分配、上传两份 576×144 合成精灵表、拒绝旧结果、应用新结果、审核与新增版本、验证旧版本 PNG，从界面下载 ZIP 检查四帧顺序和 80/160/100/60 ms。命令及答辩路径见 docs/browser-acceptance.md。MySQL、Maven 标准生命周期仍待验收。

## 12月13日任务状态
- 30/30 JUnit/MockMvc 通过（备用脚本），Service LINE 263/278（94.60%），Vue build 通过。取消待执行、禁止再次运行、模拟已失败状态后重试、历史输入保留、旧草稿防覆盖和跨用户授权有断言。真实 Chromium 再跑核心流程并点过取消；失败状态通过测试数据库模拟，不是实际处理中强杀。
- Maven 标准验收：JDK 21.0.13.1 + Maven 3.9.11，`mvn -f backend/pom.xml clean verify` 与 `-Pdemo clean verify` 均通过，30 项测试、0 失败，Service LINE 266/281 = 94.66%，JaCoCo 60% 检查通过。初次失败的 Mockito 动态连接已改为 Surefire 显式静态 agent。
- 演示包：Node.js 24.24.0 生产前端打入 JAR；使用 `python tools/browser-smoke.py --jar backend/target/pixel-studio-0.1.0-SNAPSHOT.jar` 以真实 Chromium 验证单进程启动、三角色、任务取消、素材与审核、版本及 ZIP 下载。该路径使用 H2，不是 MySQL 验收；未在老师的机器上运行。
- 冷启动复测：复制干净源码，不带 target、dist、node_modules、备用依赖；新建空 npm/Maven 缓存。工具已提前安装、官方仓库网络可达时，从 npm ci 到打包、运行并通过整条浏览器验收实测 59 秒。此为本云端样本，不包含首次安装 JDK/Node/Maven 或获取私有仓库授权。

## 2026-12-15：单 JAR 文件数据库重启
`mvn -o -f backend/pom.xml -Pdemo clean verify`（预热本机依赖）重新通过，30 项测试、Service LINE 266/281。使用 `python tools/browser-smoke.py --jar backend/target/pixel-studio-0.1.0-SNAPSHOT.jar --restart`，实际启动两个先后运行的 Java 21 进程和 Chromium。第一个完成三角色审批、改版和导出；第二个未提供管理员初始化凭据，使用同一临时 H2 文件重新登录，验证审核员进入工作台但访问权限管理接口返回 403、已通过的 PNG 字节不变、ZIP 帧顺序与 80/160/100/60 ms 保留。不是 Windows 手工验收或 MySQL 实库测试。

## 2026-12-17：业务更新时间与旧库升级
- 项目、动画、处理任务新增 `updated_at`。原数据缺少更新时间时，以原 `created_at` 回填，这不等于恢复历史修改日期。审批、素材上传和成功应用结果计入动画更新；任务执行和过期结果拒绝不改动画的更新时间。
- JDK 21 + Maven `-Pdemo clean verify`（离线预热依赖）：30 项测试、0 失败；Service LINE 267/282 = 94.68%，JaCoCo 门槛通过。
- 升级演练：用旧 JAR 新建独立 H2 文件数据库；关停后写入测试数据，再用新版单 JAR 启动两次。验证三张表回填、重启不覆盖已更改的时间、关联记录保留、新项目可用默认时间写入。复现：`python tools/timestamp-upgrade-smoke.py --legacy OLD.jar --current NEW.jar --h2 h2-2.3.232.jar`。不要拿正在使用的数据库做升级演练。
- Chromium 重跑三角色、陈旧结果拒绝、审核与多帧导出；第二 JVM 保留审核权限和批准版本的 PNG/ZIP 帧时长。未验证 MySQL 实库升级、Windows 或打包浏览器的退出登录流程。

## 2026-12-19：演示交付与时序回归
- 后端单独 `clean verify` 不依赖前端；演示构建缺少静态入口会失败并提示先 npm 构建。用预热的 npm 缓存重新安装与构建 Vue 后，JAR 内确认 `BOOT-INF/classes/static/index.html`，真实 Chromium 打开登录页并通过三角色主链路和二次启动。
- 审核员同一浏览器会话：账户 200，管理 403，点击退出 204，同一会话访问账户 401，再登录验证已批准版本与 ZIP。ZIP 和下载返回所选版本精灵表，不保证是初次上传；任务原始输入另存。
- 一次性 H2 的打包 JAR 通过 `tools/grading-demo-smoke.py`：默认关闭；显式初始化每账号恰好一个角色；原有账号碰撞不接管；二次启动保留修改过的角色/密码。
- JDK 21 + Maven 演示 `clean verify`：31 项测试全过，Service LINE 267/282 = 94.68%。同 PNG、同布局、同总时间的逐帧时序改动使旧结果返回 409；新结果能应用且保留新时序。非 MySQL 实库、Windows 或课上五分钟计时验收。

## 2026-12-20：项目、动画 CRUD 数据层与本机交接

- 源码通过 JDK 21.0.13.1、Maven 3.9.11 的 `-Pdemo clean verify`，Vue 生产构建通过；31 项测试，0 失败，Service 行覆盖率 261/277 = 94.22%，超过 60% 门槛。SQL 移到 Repository 后本指标分母变化；它不是所有类的覆盖率。
- [Windows 交接](windows-handoff.md) 中的四帧样图通过 Java ImageIO 解码检查：64×16、有 alpha，每个 16×16 单元都有可见像素。Windows 本机首跑和正式计时仍未实测；MySQL 实库未验证。
- 同一打包 JAR 通过真实 Chromium 三角色流程、过期应用拒绝、审核/版本/导出、退出后 401 与重启持久化。独立 grading-demo 脚本通过默认关闭、三个单角色、重启不覆写配置及同名已有用户不被接管。
