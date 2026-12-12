# 智能像素动画生成与管理平台
Vue 3 + Spring Boot 3.5 + Java 21 + JDBC；H2 本地开发，MySQL 待实库验收。

## 快速启动
安装 JDK 21、Maven 3.9、Node.js 22。终端一：`cd backend && mvn spring-boot:run`，默认持久化 H2。管理员首次启动前通过环境变量 PIXEL_ADMIN_USERNAME、PIXEL_ADMIN_PASSWORD 设置自选账号密码。终端二：`cd frontend && npm ci && npm run dev`，打开 Vite 显示的本地地址。普通用户自行注册，管理员可配置审核员账号及角色。不要提交真实密码。
## 已实现
注册登录、项目/动画 CRUD、RBAC、审核与版本链、PNG 精灵表上传、实际 alpha 统计、逐帧毫秒时长、审核员素材预览与原素材下载。已审核版本独立保存，下一版本可更换素材。支持逐帧 PNG + JSON + 原图 ZIP 导出；持久化像素颜色量化任务、处理前后对照与显式应用；另支持 Godot 4 SpriteFrames 导出，生成式 AI 仍待开发。
## 测试
`cd backend && mvn verify` 为目标标准命令，覆盖率门槛 60%；当前云端 Maven 依赖解析受限，实际采用 `bash tools/direct-test.sh`（需缓存官方依赖）。详见 [运行验证](docs/runtime-verification.md) 和 [审核工作流](docs/review-workflow.md)。MySQL 与 Maven 标准生命周期仍待验证；核心业务已通过 [Chromium 浏览器端到端验收](docs/browser-acceptance.md)。
## 数据
用户、角色、权限、两张关联表、项目、动画、生成任务、初始化标记、版本链、动画素材；素材表保存原始 PNG 及单帧尺寸、列数、有序毫秒时长。素材更换、审核、版本创建在事务中进行。
## 项目搜索与接口错误
项目列表支持按名称或描述搜索、服务端分页（每页12条），所有查询仅返回登录者自己拥有的项目。接口 `GET /api/projects/page?q=&page=0&size=12` 返回 items、total、page、size；size 范围 1–50。旧列表接口保持兼容。常见 API/认证错误统一 JSON，详见 [错误约定](docs/api-errors.md)。
