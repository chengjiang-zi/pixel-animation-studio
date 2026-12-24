# 动画审核与版本管理

- 管理员给专用审核账户分配 REVIEWER 角色（默认 ANIMATION_REVIEW 权限）。
- 创作者在自己的动画草稿选择非自己的启用审核员，至少一帧才允许提交。
- 审核员只能看到分配给自己的元数据；可通过或填写理由驳回。审核提交后禁止原记录编辑/删除，不能重复决策。
- 通过、驳回均可创建下一份草稿，版本号 +1，由 animation_revision_links 保存前驱且限制单一后继。创建新版本不覆盖审核结果。未提交的新草稿可删除并重建。
- 此次审核目前针对动画元数据，真实素材预览、导出、生成任务后续实现。审核员权限更新后需重新登录。
- API: GET /api/projects/reviewers；POST /api/projects/{projectId}/animations/{id}/submit (reviewerId)；GET /api/reviews；POST /api/reviews/{id}/decision (approved,note)；POST /api/projects/{projectId}/animations/{id}/revision。

## 12月9日更新
审核从元数据升级到实际 PNG：必须存在已校验精灵表；审核员可读取本人分配的素材和逐帧毫秒时长；新版本复制原始素材记录，替换新稿不会变更已审核原稿。原图下载保持字节不变；尚未实现生成任务与引擎导出。
