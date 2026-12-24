# 精灵表导出
GET /api/projects/{projectId}/animations/{id}/export：项目所有者读取 ZIP。
- sheet.png：所选版本当前精灵表（整图字节不重编码；处理任务的原始输入仍在任务对照中），字节保持一致。
- frames/000.png 等：按从左到右、从上到下取有效格，保留 alpha。
- animation.json：width/height 与有序 frames，每项 file、duration_ms、x、y。
- 毫秒时长为权威；例如 80,160,100,60 共 400ms，Godot 基础 10 FPS 时相对时长 0.8,1.6,1.0,0.6。
- 不自动镜像、不改变画布或调整锚点，避免破坏作者意图。

## Godot 4 导出
点击“导出 Godot”，或 GET /api/projects/{projectId}/animations/{id}/export/godot。将 ZIP 内 `sheet.png` 和 `sprite_frames.tres` 解到 Godot 项目内同一个独立子目录（每段动画一个目录），等待 Godot 导入。将 `sprite_frames.tres` 拖入 AnimatedSprite2D 的 Sprite Frames 属性，选 `animation` 播放；像素画可设 Texture Filter 为 Nearest。资源使用相对路径及同一张图集，原 PNG 不变，帧尺寸、顺序和单帧时长来自素材记录，参考 FPS 不会将不等长帧拉齐。
 
实际用 Godot 4.7.2 无界面编辑器导入 API 直接导出的合成样例，并从嵌套目录加载资源，验证四个图集区域和 80/160/100/60 ms（总计 400 ms）。未测试其他引擎版本、用户美术或运行时画面。复跑：`PIXEL_GODOT_SMOKE_ZIP=/tmp/pixel-godot.zip bash tools/direct-test.sh` 后 `python tools/godot-import-smoke.py /tmp/pixel-godot.zip --godot /path/to/godot`。
