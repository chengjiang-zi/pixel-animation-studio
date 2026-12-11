# API 常见错误
JSON 结构：`{"status":400,"code":"VALIDATION_ERROR","message":"Check the highlighted fields","fields":{"name":"Invalid value"}}`。不回显字段值或解析异常原文。
- 400：VALIDATION_ERROR / INVALID_REQUEST / BAD_REQUEST
- 401：AUTH_REQUIRED / INVALID_CREDENTIALS（登录失败始终通用提示）
- 403：ACCESS_DENIED
- 404：NOT_FOUND（不存在或未授权访问相同）
- 409：CONFLICT（状态、依赖或重名冲突）
- 413：FILE_TOO_LARGE
成功响应保持原有 REST 数据格式与 201 / 204。未知框架异常、非 API 路由仍可由框架处理，不承诺全部错误已覆盖。
