# AI 使用记录

本项目允许 AI 辅助。此文件保存实际使用的提示词和对应代码/设计位置。作者应在完成审阅与修改后据实补充修改说明，不将 AI 辅助内容冒充个人独立编写成果。

| 日期 | 工具 | 实际用户指令 | 对应文件 | 作者修改 |
|---|---|---|---|---|
| 2026-12-02 | ChatGPT | 你可以开始就做好一点的,反正快点开始做好,其他可以慢慢提交不是吗 | docs/design.md, .gitignore | 待作者审阅 |


## 核心模块的历史证据

下列链接用于追溯实际代码变更，不代表找回了当时提交给 AI 的提示词原文。历史认证、权限与核心业务的详细提示词未核实，不补写成原文；作者独立审阅及修改待本人填写。设计上，项目借鉴图片素材的审核流程，额外保留逐帧顺序与停留时长，以便游戏引擎导入。

- 认证与项目 CRUD：[ccad67f](https://github.com/chengjiang-zi/pixel-animation-studio/commit/ccad67f8de604c23c606f5c5bae1c9adc1f5e4fe)
- 动画 CRUD：[2c38f5e](https://github.com/chengjiang-zi/pixel-animation-studio/commit/2c38f5e078d98a4a3f047406abe2145ca32a0627)
- RBAC：[327ae87](https://github.com/chengjiang-zi/pixel-animation-studio/commit/327ae87b1ce04c28ab856d489ef2dad7725822fb)

## 2026-12-17：业务时间戳与升级验证

- 实际定期开发指令节录：“每次完成并测试一批实质开发增量后上传；先核对远端和本地”，“更新 AI 使用记录及真实测试状态。”
- 本批 AI 实现说明（非历史提示词）：按任务书 §4.4 为项目、动画和处理任务增加更新时间。保留创建时间；处理任务执行只更新任务，成功应用结果时才在同一事务更新动画，过期结果被拒绝时不改动画。旧库只从创建时间回填空值。
- 对应代码：`schema.sql`、`BusinessTimestampMigration`、各业务服务及 `FoundationTest`；升级测试入口 `tools/timestamp-upgrade-smoke.py`。实测见 [运行验收记录](runtime-verification.md)；作者独立审阅及修改待本人据实填写。

## 2026-12-19：演示交付与时序回归
- 实际用户指令：“今天继续推送5次”。具体技术实现由 AI 根据任务书和当前代码选择；不把实现说明当作用户原始提示词。
- 本批涉及演示构建防漏、精灵表版本用词、审核会话退出、默认关闭的三角色演示初始化、逐帧时序更新的过期结果回归。测试结果见 [运行验收记录](runtime-verification.md)，作者独立审阅及修改待本人填写。
