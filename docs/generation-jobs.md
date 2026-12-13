# 像素处理任务
- POST /api/projects/{project}/animations/{animation}/jobs {"step":32} 将当前草稿精灵表及布局/逐帧毫秒时长存为独立输入快照，返回 QUEUED。
- POST /jobs/{job}/run 原子领取 QUEUED，转为 RUNNING；同步执行确定性 RGB 统一步长量化，保留 alpha 和每个像素坐标。成功时同事务写入结果 PNG 与 SUCCEEDED，失败为 FAILED。该算法是确定性 CV 基线，不是生成式 AI。
- GET /jobs/{job}/result.png 下载独立结果；POST /jobs/{job}/apply 仅当仍是 DRAFT 且原始 PNG、布局和时长均与输入快照相同才替换。否则返回 409，结果仍可读取。
- 单实例运行策略：启动将遗留 RUNNING 标记 FAILED，QUEUED 保留供再次手动执行；不声称当前具有后台自动调度或多实例恢复能力。
- 测试：输入 A 排队后替换 B，再运行 A；确认 B 未被覆盖、A 结果可读、重复运行拒绝、B 的新任务可显式应用，alpha 与坐标不变。
- GET /jobs/{job}/source.png 读取排队时的输入，而非当前草稿。前端提供原始/结果并排对照、创建、执行、刷新、下载、应用。
- 重启回归：先 `bash tools/direct-test.sh` 编译，再执行 `python tools/job-restart-smoke.py`；实际两次服务器进程及一次性持久 H2 文件库，验证结果和队列状态。脚本模拟遗留 RUNNING 行，不声称复现了实际处理中强杀。
- POST /jobs/{job}/cancel：仅 QUEUED 可转 CANCELLED，取消后不可执行或重试。取消与执行均以数据库条件更新决定，先成功者生效；不强停已经 RUNNING 的任务。
- POST /jobs/{job}/retry：仅草稿上的 FAILED 任务可重新排队，清除旧错误、保留同一任务 ID 和原始输入快照，不读取新素材。用户需再次点击执行；素材已换时结果仍不能应用。其他账户不能访问操作。
