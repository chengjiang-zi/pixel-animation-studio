> 以下为早期版本的记录或操作参考。当前工作区的证据、命令及限制见[本轮核查](course-audit.md)和[双窗口验收](additional-features.md)。

# Windows 本地修订验收记录

基线为 `feat/project-foundation` 的 `7e7471b` 加本地工作区变更。本记录由 Codex 在 Windows 11 自动执行，日期取本机日志 2026-12-20。未做学生现场计时、教师访问验证或 MySQL 实库验证。

| 操作 | 本机结果 |
|---|---|
| npm ci --offline、npm run build | 使用本机缓存安装 34 个包，Vite 生产构建成功 |
| Maven 离线 -Pdemo clean verify | 36 项通过，0 失败、0 错误、0 跳过，36.511 秒 |
| 独立副本再跑现场测试 | 36 项通过，39.787 秒。独立 JAR 在测试期间继续服务 |
| JaCoCo | 7 个 Service 共 282 行，覆盖 266 行，通过 60% 门槛。详见[截图](evidence/windows-services.png) |
| 三账号启动 | 正常模式不自动建号。演示模式独立创建三角色。修改密码和角色后重启保留。已有数据的未初始化库拒绝演示初始化 |
| 旧库升级 | 从原始 7e7471b JAR 创建一次性 H2 文件库，模拟缺列。新版本重复启动，检查 11 表共 22 个时间列、历史值、新增默认值、自动更新 |
| Chrome 测试 | 管理员分配角色，创作者注册、上传、处理，审核员审批，创建下一版本，下载 ZIP。新 JVM 重启保留已审素材与时长 |
| 账户状态 | 同一审核会话访问自身 200、管理员接口 403、页面退出 204、再次访问自身 401。未独立等待 30 分钟超时 |
| 四帧图 | 独立浏览器上下文使用预置账号。样图 64×16，子帧 16×16。核对帧文件名、RGBA 像素及 80/160/100/60 ms。下一版改为 80/120/140/60 ms 后旧任务被拒，新任务可应用，原版未变 |
| 教师启动脚本 | 以自动生成的临时输入代替交互输入，在 19362 端口单独验证打包后启动和健康检查。未计入首次安装工具、冷下载和人工输入耗时 |

## 复现

从[根目录](../README.md)完成前端和 JAR 构建。安装 Python Playwright 并准备 Chromium，Windows 可将 PIXEL_CHROMIUM 设置为 Chrome 可执行文件路径。

```powershell
$jar = 'backend/target/pixel-studio-0.1.0-SNAPSHOT.jar'
python -X utf8 tools/browser-smoke.py --jar $jar --restart
python -X utf8 tools/grading-demo-smoke.py --jar $jar
```

升级测试还需旧版打包文件和 H2 驱动。将 `$legacy` 和 `$h2` 分别指向旧版 JAR 与 h2-2.3.232.jar，再运行以下命令。

```powershell
python -X utf8 tools/timestamp-upgrade-smoke.py --legacy $legacy --current $jar --h2 $h2
```

## 本轮排查

1. 首轮统一响应测试发现错误对象的 Void 属性未序列化。改用正常的可空属性后，403 也带有 data 空值。保留了测试断言。
2. Windows 测试直接结束 JVM 后，首次升级及账号重启检查未通过。将临时文件库改为 WRITE_DELAY=0 后，两套检查均通过。测试保留原有校验条件。没有操作日常库。
3. 内部异常脱敏测试会故意产生一条 IllegalStateException 日志，用来验证响应不带内部错误详情。请以 Maven 的 Tests run 汇总和 BUILD SUCCESS 判断结果。

## 提交前由本人确认

- [ ] 核实选题登记、教师确认与私有分支访问。课堂实际交付必须含本地修订，远端基线不含这次改动。
- [ ] 确认正式截止时刻。以课程指定时区核对最后 48 小时有效提交占比，不能用当前日期替代截止日期。
- [ ] 约定演示密码交付方式，不在仓库、截图或录屏展示真实口令。
- [ ] 填写实名分工、贡献比例、个人简历、真实 AI 原文、本人做过的修改和复核。无法找回的记录保留说明。
- [ ] 本人完成五分钟操作与三分钟问答，现场重新运行测试并打开当次报告。
