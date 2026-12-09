# 精灵表导出
GET /api/projects/{projectId}/animations/{id}/export：项目所有者读取 ZIP。
- sheet.png：上传原始文件，字节保持一致。
- frames/000.png 等：按从左到右、从上到下取有效格，保留 alpha。
- animation.json：width/height 与有序 frames，每项 file、duration_ms、x、y。
- 毫秒时长为权威；例如 80,160,100,60 共 400ms，Godot 基础 10 FPS 时相对时长 0.8,1.6,1.0,0.6。尚未生成 Godot 原生资源或验证导入。
- 不自动镜像、不改变画布或调整锚点，避免破坏作者意图。
