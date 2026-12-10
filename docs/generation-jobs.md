# 像素处理任务
- POST /api/projects/{project}/animations/{animation}/jobs {"step":32} 将当前草稿精灵表及布局/逐帧毫秒时长存为独立输入快照，返回 QUEUED。
- POST /jobs/{job}/run 原子领取 QUEUED，转为 RUNNING；同步执行确定性 RGB 统一步长量化，保留 alpha 和每个像素坐标。成功时同事务写入结果 PNG 与 SUCCEEDED，失败为 FAILED。该算法是确定性 CV 基线，不是生成式 AI。
- GET /jobs/{job}/result.png 下载独立结果；POST /jobs/{job}/apply 仅当仍是 DRAFT 且原始 PNG、布局和时长均与输入快照相同才替换。否则返回 409，结果仍可读取。
- 单实例运行策略：启动将遗留 RUNNING 标记 FAILED，QUEUED 保留供再次手动执行；不声称当前具有后台自动调度或多实例恢复能力。
- 测试：输入 A 排队后替换 B，再运行 A；确认 B 未被覆盖、A 结果可读、重复运行拒绝、B 的新任务可显式应用，alpha 与坐标不变。
- GET /jobs/{job}/source.png 读取排队时的输入，而非当前草稿。前端提供原始/结果并排对照、创建、执行、刷新、下载、应用。
