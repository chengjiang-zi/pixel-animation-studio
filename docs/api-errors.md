# 接口响应与错误

成功 JSON 由 ApiResponses 包装。GET /api/health 示例

    {"code":"OK","message":"","data":{"status":"UP"}}

对象、数组、分页、CSRF 令牌及当前用户均从 data 读取。登录和退出成功为 204，注册为 201 空正文。二进制下载按 Content-Type 读取，包内的 animation.json 是动画文件，不使用 HTTP 包装。

错误示例

    {"status":403,"code":"ACCESS_DENIED","message":"Access denied","fields":{},"data":null}

ApiErrors 处理控制器与常见框架异常，认证过滤器共用相同结构。校验失败的 fields 仅列字段和通用原因。未知控制器异常返回 500 INTERNAL_SERVER_ERROR，不回传异常详情。容器在请求进入应用前拒绝的流量不在此约定内。

- 400：VALIDATION_ERROR / INVALID_REQUEST / BAD_REQUEST
- 401：AUTH_REQUIRED / INVALID_CREDENTIALS（登录失败始终通用提示）
- 403：ACCESS_DENIED
- 404：NOT_FOUND（不存在或未授权访问相同）
- 409：CONFLICT（状态、依赖或重名冲突）
- 413：FILE_TOO_LARGE

本轮新增的时长建议接口可能返回 429（正在推理）、502（模型不可用）或 503（未配置），仍使用统一 JSON 错误。WebSocket 握手及升级后的事件使用各自协议，详情见[附加功能](additional-features.md)。
