# 智能像素动画生成与管理平台：初版设计

状态：设计草案，未实现。AI 辅助整理，待作者审阅。

## MVP
面向独立游戏开发者，管理项目中的像素动画素材、生成任务、审核与导出。先实现确定性的 PNG 帧处理及预览，再接入一个实际模型服务。严禁将占位结果描述为 AI 生成成果。

## 角色与权限
- CREATOR：创建自己的项目、动画、任务，提交审核，下载自己有权读取的素材。
- REVIEWER：查看被分配的待审核动画与预览，批准或驳回；不修改源帧或分配权限。
- ADMIN：管理用户、角色及权限；审核业务权限另行显式授予。
- 每个业务 API 检查操作权限及资源归属，默认拒绝未配置权限。新注册用户只分配 CREATOR。用户支持多个角色。

## 数据库（至少八张表）
| 表 | 关键字段 |
|---|---|
| users | id, username(unique), password_hash, enabled |
| roles | id, code(unique), name |
| permissions | id, code(unique), name |
| user_roles | user_id, role_id（联合唯一） |
| role_permissions | role_id, permission_id（联合唯一） |
| projects | id, owner_id, name, description, created_at, updated_at |
| animations | id, project_id, name, revision, frame_count, fps, status, reviewer_id, review_note, created_at, updated_at |
| generation_jobs | id, animation_id, input_ref, parameters, status, result_ref, error_summary, created_at, updated_at |

关系：用户一对多项目，项目一对多动画，动画一对多生成任务。文件存储只记录相对标识，禁止直接暴露任意服务器路径。增加独立帧或修订表时更新 ER 图。数据库脚本及种子演示账号后续实现。

## 状态流转
动画：DRAFT → PENDING_REVIEW（创作者）→ APPROVED / REJECTED（指定审核员）；REJECTED → DRAFT（创作者修改）。批准版本不可原地覆写，创建新修订。任何非法转换返回业务错误。任务：QUEUED → RUNNING → SUCCEEDED / FAILED；失败可以创建新任务。

## 技术方案
Vue 3 + Java Spring Boot + Spring Security + MySQL。Controller 接收 DTO 并返回统一响应，Service 管理业务规则，Repository 持久化。认证优先 Session，使用 BCrypt，退出服务端失效。图片处理先用确定性算法保证帧顺序、透明度与尺寸；AI 将来经后端服务接入，凭据通过环境变量配置。具体版本在实际搭建时记录。

## 验收与开发节奏
- 第一阶段：工程结构、数据库、认证、权限、归属校验。
- 第二阶段：三实体 CRUD、分页筛选、状态流转、素材上传、预览导出。
- 第三阶段：真实 AI 接入、测试、运行文档、答辩演示，视进度增加实时进度和 Docker Compose。
- 核心验收：至少 20 个有断言测试，Service 行覆盖率 ≥60%，至少 3 个 Controller 测试；真实数据库、三角色、五张 RBAC 表。
- Git：至少 30 次真实有意义的提交，跨 3 个不同周，最后 48 小时提交量不超过总量 50%；使用功能分支，不伪造作者和时间。
- README：按照任务书 14 项逐项完善，包括作者实际分工、真实核心 prompt、ER 图、架构、访问权限、演示账号、真实测试报告；不要虚报未完成能力。
