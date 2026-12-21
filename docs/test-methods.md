# 测试函数与断言导读

10 个测试类包含 67 个独立测试方法和 26 个辅助方法或生命周期钩子。65 个普通方法加上两组参数化测试（3 次和 5 次），共执行 73 次。内容对应分支代码基线 a373e41。

先看准备数据，再看调用和断言。MockMvc 模拟 HTTP 请求，Mockito 验证依赖调用，H2 事务测试检查实际写入和回滚。浏览器联调需要单独开启。

[主样图 flying-cat.png](../frontend/public/assets/flying-cat.png) 整图 96 × 24，单格 24 × 24。[备用 four.png](../frontend/public/assets/four.png) 整图 64 × 16，单格 16 × 16。均为一张横排四帧 PNG。

## AnimationPageTest

### [setup](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L22) · 搭建独立接口环境

**辅助方法**　每项开始前建立 H2 内存库，插入两名用户、两个项目和四条动画。

把真实仓库和服务接到独立 MockMvc 控制器。这里主要测查询逻辑，身份由 principal 提供。

### [close](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L38) · 释放连接

**辅助方法**　每个用例执行结束后关闭测试连接。

不让上个用例的数据影响下一项。

### [defaultsAndLegacyList](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L43) · 默认分页兼容旧接口

**本轮通过 1 次**　以 Alice 请求项目 10 的分页接口，并请求原来的列表接口。

新接口总数 3、页码 0、每页 12、第一条 ID 为 3。旧接口仍返回长度 3 的数组，避免升级破坏旧页面。

### [literalSearchAndOffset](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L53) · 特殊字符搜索和翻页

**本轮通过 1 次**　输入带首尾空格的 run%_，每页 1 条，取页码 1。

总数为 2，第二页只有 ID 1。RunXY 不应被 SQL 通配符误匹配，大小写和空格也不应干扰结果。

### [hidesOtherOwnersProjects](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L62) · 另一用户不能看到项目

**本轮通过 1 次**　项目 10 属于 Alice，用 Bob 的身份请求其动画分页。

返回 404，避免向其他创作者暴露项目下的动画列表。

### [rejectsInvalidParameters](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L67) · 拒绝非法分页参数

**本轮通过 1 次**　循环传负页码、极大页码、非数字、页长 0 或 51、121 字符的关键词。

每次均应返回 400。这里是一个方法内的六次请求，JUnit 只记一次执行。

## AuditTest

### [as](../backend/src/test/java/cn/pixelstudio/AuditTest.java#L32) · 构造带指定权限的用户

**辅助方法**　模拟有效的 PixelPrincipal，并给它传入的权限。

把认证对象附加到请求，可单独比较审核权限和后台管理权限。

### [requiresBusinessTransaction](../backend/src/test/java/cn/pixelstudio/AuditTest.java#L39) · 审计必须跟随业务事务

**本轮通过 1 次**　先在事务外发布事件，再在事务里发布同一事件并主动标记回滚。

外部调用抛出事务异常，事务内能查到 1 条，回滚后变为 0。证明业务失败不会留下孤立的审计记录。

### [adminCanFilterAndPageNewestFirst](../backend/src/test/java/cn/pixelstudio/AuditTest.java#L50) · 只有管理员能分页筛选审计记录

**本轮通过 1 次**　准备三条事件，分别以匿名、审核员和管理员查询，再按条件筛选并翻页。

匿名 401、审核员 403。管理员看到最新动画 22，筛选后总数 2，取到 owner 的 SUBMIT 和动画 21。非法分页返回 400。

## BusinessTimeTest

### [freshSchemaProvidesDefaultsAndUpdateRules](../backend/src/test/java/cn/pixelstudio/BusinessTimeTest.java#L22) · 新表自动记录创建和修改时间

**本轮通过 1 次**　在新库执行建表脚本，检查时间列定义。插入用户后把两个时间设为历史值，再修改启用状态。

初始两列时间一致。修改后创建时间仍为 2001 年设定值，更新时间晚于 2002 年设定值。用固定旧值避免依赖暂停等待。

### [legacyAndPartiallyMigratedTablesSurviveRepeatedStartup](../backend/src/test/java/cn/pixelstudio/BusinessTimeTest.java#L42) · 旧库重复升级保留数据

**本轮通过 1 次**　构造缺列、部分迁移及已有时间值的旧表，反复执行初始化和迁移逻辑。

核对旧项目和动画的指定日期仍在，缺失时间得到补齐。重复启动不能把已有历史时间重置为当前时间。

## DatabaseSeedTest

### [seedingTwicePreservesCustomizedPermissionsAndNames](../backend/src/test/java/cn/pixelstudio/DatabaseSeedTest.java#L13) · 重复初始化不覆盖自定义授权

**本轮通过 1 次**　首次建库检查 3 个角色、5 个权限和 5 条授权关系。改创作者名称并删去部分授权，再执行种子脚本。

名称保留，角色和权限不重复，授权只剩预期的管理员关系，初始化标记为 3 条。证明重启不会把已撤销的权限加回来。

## FoundationTest

### [timestamp](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L24) · 读数据库时间

**辅助方法**　指定测试表、列和主键，通过 JDBC 查询时间戳。

给后面的时间断言提供真实数据库值。

### [markOld](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L27) · 将时间移到固定过去

**辅助方法**　把指定记录的时间列改成固定旧值。

这样即使操作很快，也能可靠判断之后有没有更新。

### [assertUpdated](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L30) · 判断只有更新时间改变

**辅助方法**　读取记录的创建和更新时间，和 OLD 比较。

创建时间等于 OLD，更新时间严格晚于 OLD，防止把创建时间也改掉。

### [browserCheck](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L37) · 可选浏览器联调钩子

**辅助方法**　整类测试结束后先判断 pixel.browser 开关。开启才调用 Python 浏览器脚本，并等待最多 120 秒。

检查退出码为 0 和 PASS 文件。普通离线运行直接返回，不能据此声称这次执行了 Chrome 联调。

### [register](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L53) · 注册测试用户

**辅助方法**　MockMvc 提交带 CSRF 的注册 JSON，请求中包含测试用户名和固定测试输入。

预期 201。其他用例调用它准备账号，注册失败会立即中断后续逻辑。

### [login](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L57) · 登录并取出模拟会话

**辅助方法**　向登录接口提交用户名和测试输入，检查响应并从请求中取出现有 Session。

预期 204，返回 MockHttpSession。后续请求用 session(...) 模拟同一个人连续操作。

### [anonymousLiveAndTimingRequireAuthentication](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L62) · 匿名访问三个敏感入口

**本轮通过 1 次**　不登录，分别访问实时连接、动画节奏和审计接口。

三次都是 401，且业务码为 AUTH_REQUIRED，说明这些入口需要登录。

### [healthIsPublic](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L69) · 健康检查允许匿名访问

**本轮通过 1 次**　不附带登录会话，直接请求健康检查。

返回 200 且 data.status 为 UP。启动脚本据此判断服务可用。

### [loginRequired](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L72) · 未登录必须拒绝

**本轮通过 1 次**　不提供 Session，直接访问 /api/projects。

预期 401，说明用户必须先证明身份。

### [duplicateUsernameRejected](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L75) · 重复用户名不能注册

**本轮通过 1 次**　先通过 register 注册账号，再用同名提交第二次注册。

第一次 201，第二次 409。请求本身合法，但与已有用户名冲突。

### [ownerCrudAndIsolation](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L80) · 项目增删改查与归属隔离

**本轮通过 1 次**　准备两个创作者。所有者创建 Idle、读取、改成 Run 并删除，另一个用户尝试访问和操作。

所有者能看到新名称，更新时间改变。跨用户请求 404，合法删除 204，删除后再查 404。

### [logoutInvalidatesSession](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L96) · 退出在服务器端失效

**本轮通过 1 次**　注册并登录，先检查 /api/me 返回本人，再带原会话和 CSRF 退出。

退出返回 204。session.isInvalid() 为真，随后无会话访问返回 401。直接断言原对象失效，没有在这里重放原始 Cookie。

### [animationCrudAndOwnerIsolation](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L103) · 动画关联、编辑和删除顺序

**本轮通过 1 次**　在项目下建立 8 帧动画，检查列表、修改帧率到 20，让另一账号尝试访问。

动画更新时间改变，越权 404。仍含动画的项目删除返回 409，先删动画再删项目都返回 204。

### [ordinaryUserCannotManageRoles](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L124) · 普通用户不能管理角色

**本轮通过 1 次**　登录普通账号后访问管理员的角色接口。

预期 403。账号已经登录，但没有管理权限，所以与匿名 401 不同。

### [pageAdministrator](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L128) · 准备分页管理员

**辅助方法**　注册 page_manager，插入 ADMIN 关联，再登录。

用真正建立的会话测试后台用户分页，区分造数据与待测查询。

### [accountPagesKeepAllRolesAndIncludeUnassignedUsers](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L140) · 用户分页保留多角色和无角色用户

**本轮通过 1 次**　准备名称相近的三个账号，其中一个有两个角色，另一个停用且没有角色。按带下划线的名字分页查询。

总数是 2，首条保留两个角色且无密码字段，第二条停用且角色为空。百分号查询不能匹配全部用户。

### [accountPageRequiresAdministrationAndBoundedArguments](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L172) · 账号分页的权限和参数边界

**本轮通过 1 次**　分别用匿名、普通用户、管理员查询。管理员再提交负页码、非法页长、超大偏移和超长查询。

匿名 401，普通用户 403。管理员即使有权限，参数非法仍返回 400，data 不含结果。

### [adminPermissionsReflectAfterRelogin](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L185) · 改权限重登后生效

**本轮通过 1 次**　创建只读角色并分给目标账号，先读项目再尝试创建。去掉读取权限后退出并重登，最后禁用账号。

只读时可以查但创建为 403。撤销后重登连读取也变为 403。禁用后登录返回 401，证明权限来自数据库。

### [adminUserLifecycle](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L212) · 用户创建、禁用、恢复、改密和删除

**本轮通过 1 次**　管理员创建用户并让其登录，禁用后用原会话查询。随后恢复、改密码，分别用新旧输入登录，最后删除。

旧会话被拒绝，旧密码 401、新密码 204。删除成功后查数据库计数为 0，排除只在页面移除的情况。

### [admin](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L233) · 准备管理会话

**辅助方法**　在测试库中建立指定管理员及其角色关联，再调用登录辅助函数。

让不同管理测试获得自己的会话，避免依赖其他测试的执行顺序。

### [registrationRejectsWeakPassword](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L238) · 拒绝缺少数字的密码

**本轮通过 1 次**　输入 6 位纯字母密码，用户名正常。

返回 400。此例隔离的是字符组成要求，长度达标也需要数字。

### [registrationRejectsInvalidUsername](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L241) · 拒绝含空格用户名

**本轮通过 1 次**　使用含空格的用户名，密码符合基本格式。

返回 400，把失败原因限定在用户名格式。

### [passwordStoredAsHash](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L244) · 验证存储的密码哈希

**本轮通过 1 次**　注册后直接查询 users 表的哈希值。

先断言它与原输入不同，再用 encoder.matches 匹配成功。只检查不相等无法排除存错数据。

### [wrongPasswordRejected](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L249) · 错误密码不能登录

**本轮通过 1 次**　创建有效账号后用错误密码登录。

期望 401，不能凭正确用户名取得会话。

### [profileSeparatesRolesAndOperations](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L253) · 角色列表与权限列表分离

**本轮通过 1 次**　登录创作者后读取个人信息，对比 roles 和 permissions。

角色中有 CREATOR，权限中有 PROJECT_READ 且没有 ROLE_CREATOR；不返回 password 或 hash。

### [currentUserHasCreatorAuthorities](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L263) · 新账号默认角色

**本轮通过 1 次**　新注册用户登录，读取当前用户的 authorities。

至少包含 ROLE_CREATOR、PROJECT_READ 和 PROJECT_WRITE。hasItems 检查包含关系，不表示集合只有这三项。

### [invalidProjectNameRejected](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L268) · 空项目名

**本轮通过 1 次**　登录后创建项目，描述合法而名称为空。

400 表明后端也会检查必填项。

### [missingProjectRejected](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L273) · 不存在的项目

**本轮通过 1 次**　使用已登录账号查询没有对应记录的项目编号。

返回 404，区分对象缺失和身份无效。

### [roleCrud](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L277) · 角色创建、改名和删除

**本轮通过 1 次**　管理员新建自定义角色，改名为 Renamed，最后删除。

核对创建 201、修改和删除 204；直接查库检查名称已变、删除后记录数为 0。

### [builtInAdminRoleProtected](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L288) · 内置管理员保护

**本轮通过 1 次**　管理员读取内置 ADMIN 的编号并请求删除。

返回 409。即便操作者具有管理权限，内置角色保护规则仍然生效。

### [unknownPermissionRejected](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L293) · 权限编号必须存在

**本轮通过 1 次**　管理员为审核角色提交不存在的权限编号。

返回 400，阻止无效权限配置。

### [assignedRoleCannotBeDeleted](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L299) · 已分配角色不能直接删除

**本轮通过 1 次**　让角色与用户存在关联，再调用角色删除接口。

预期 409，提醒先处理角色的使用关系。

### [reviewAssignmentAndImmutableRevision](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L308) · 指定审核员、通过与已审版本保护

**本轮通过 1 次**　创作者上传素材并提交给指定审核员。比较不同用户能看到的队列和图片，审批通过后尝试重复操作，再建立新版。

只有对应人员可操作。日志顺序为 SUBMIT、APPROVE。第二版是 DRAFT 且复制素材，原版仍为 APPROVED，覆盖原图和重复建版返回 409。

### [rejectedReviewCanBeRevisedAndDraftRemoved](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L358) · 驳回必须有理由，修订草稿可删除

**本轮通过 1 次**　先尝试无素材提审，再上传并指定不存在的审核员，随后正确提审、填写理由驳回并建立修订版。

无效操作被拒绝。原版为 REJECTED 且意见保留，删除修订草稿后可以再次创建修订版。

### [samplePNG](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L384) · 制造像素可预测的样图

**辅助方法**　按指定帧数生成 2 像素高的小 PNG，每格含不透明、半透明和透明像素。

让测试可以逐点比较颜色和透明度，避免依赖外部图片。

### [uploadAsset](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L389) · 上传并核对样图

**辅助方法**　调用 samplePNG，以模拟文件上传图片及每帧时长，再取回 PNG。

核对三类透明度的像素数量及原图字节，供审核和处理任务复用。

### [spriteExportKeepsExactPixelsAndTiming](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L397) · 普通帧包的图像和时长

**本轮通过 1 次**　上传四帧样图，检查其他账号的访问，再下载 ZIP，展开文件、读取 JSON 并解码帧图片。

共 6 个条目，原图逐字节相等，第二帧 160 毫秒。抽样像素的颜色与透明度都符合预期。

### [processingJobsPreserveAlphaAndRejectStaleApply](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L420) · 量化保留透明度并拒绝旧结果

**本轮通过 1 次**　创建处理任务后替换素材，执行旧任务并尝试应用，再为当前素材创建新任务。

旧任务可成功计算但应用返回 409，原草稿保持不变。新任务可应用，校验量化后的 RGB、透明度及更新时间。

### [changedOrderedDurationsInvalidateJobEvenWhenImageAndTotalMatch](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L458) · 总时长相同也可能是不同节奏

**本轮通过 1 次**　保持同一张图，把 80、160、100、60 换成 80、120、140、60。两组总长均为 400 毫秒，再应用旧任务。

旧结果 409，原图和更新时间未变。使用当前时序的新任务可以应用，数据库保存新顺序。只比较总时长会漏掉这个错误。

### [timingAsset](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L503) · 上传指定时序

**辅助方法**　将调用者提供的 PNG 和时长字符串作为 multipart 请求提交。

预期 200。保持图片不变，单独改变节奏，便于定位过期结果问题。

### [queueTimingJob](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L509) · 创建用于时序测试的任务

**辅助方法**　发送新建处理任务请求，从创建响应中取得编号并构造后续请求路径。

创建必须为 201，之后运行和应用均使用同一任务地址。

### [validationErrorsDoNotEchoCredentials](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L516) · 校验错误不能回显敏感输入

**本轮通过 1 次**　提交有问题的注册参数，再发送无法正常解析的请求。

400 和 VALIDATION_ERROR 指明字段无效，响应中不能出现原始测试口令片段。格式错误使用 INVALID_REQUEST。

### [accessAndLoginFailuresHaveConsistentSafeResponses](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L525) · 登录失败一致，权限错误可区分

**本轮通过 1 次**　对存在账号输错密码、对不存在账号尝试登录，比较完整响应；再验证匿名访问、越权和冲突。

两次登录失败均为 401 且响应正文一致，避免通过提示推断用户是否存在。其他情况分别有明确业务码。

### [projectSearchAndPaginationAreOwnerScoped](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L539) · 项目搜索、翻页与所有者隔离

**本轮通过 1 次**　两个用户创建项目。查询名称和描述，翻到第二页，搜索百分号，尝试不合法的分页参数。

命中总计 3 条，第一页 2 条、第二页 1 条。百分号按字面匹配，其他用户数据不混入，非法参数 400。

### [godotExportPreservesAtlasAndNonUniformTiming](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L565) · Godot 资源保留图集和不等时长

**本轮通过 1 次**　上传四帧，下载 Godot ZIP，检查原始图集和 sprite_frames.tres 中的裁切区域、速度、时长。

原图一致，速度为 10，系数包含 0.8、1.6 等，压缩包无额外条目。这里验证文件结构，实际引擎播放由另一项联调完成。

### [taskCancellationAndRetryPreserveSnapshotsAndAccess](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L597) · 任务取消、重试和快照隔离

**本轮通过 1 次**　先取消排队任务，再模拟失败任务并重试，其间更换原图和切换账号。

非所有者 404，非法转换 409。重试恢复为排队并清空错误，任务快照仍是旧图，当前草稿保留新图。

### [jsonEnvelopePreservesObjectsArraysAndErrors](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L635) · 统一 JSON 包装

**本轮通过 1 次**　分别请求返回对象、数组和权限错误的接口。

成功时 code 为 OK，数据保留对象或数组结构。权限不足时 403、ACCESS_DENIED 且 data 为 null。

### [writeWithoutDeleteCannotRemoveOwnedProject](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L648) · 写权限不等于删除权限

**本轮通过 1 次**　给用户保留写入权限但去掉删除权限，尝试删除自己的项目，再检查项目并用有删除权限的会话操作。

缺权限删除返回 403，项目仍能读到；有权限后删除 204 且无正文，证明操作级授权和归属是两道不同的检查。

### [internalErrorsDoNotExposeTechnicalDetails](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L675) · 未知异常不泄露内部细节

**本轮通过 1 次**　直接调用全局异常处理器，故意传入带诊断内容的 IllegalStateException。

返回 500、INTERNAL_SERVER_ERROR 和空 data，序列化结果不含原诊断文本。终端出现异常日志时还要看 JUnit 的最终断言。

## GradingDemoGuardTest

### [disposableH2](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L20) · 模拟一次性 H2 环境

**辅助方法**　模拟数据库类型与明确授权开关。

隔离演示库前提，避免访问真实存储。

### [mockInputs](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L25) · 构造三组模拟输入

**辅助方法**　为演示账号模拟环境变量与编码行为。

让测试可以单独改变一个条件观察结果。

### [assertRejectedWithoutWrites](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L33) · 公共拒绝断言

**辅助方法**　调用初始化程序并检查异常。

必须抛 IllegalStateException，不能调用编码器、插入用户或登记完成标记。

### [rejectsOtherEnginesEvenWithOptIn](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L40) · 非 H2 拒绝初始化

**本轮通过 1 次**　模拟 PostgreSQL 并打开授权开关。

初始化仍然拒绝，甚至不会查询种子标记。只允许专门的 H2 演示路径。

### [h2RequiresExplicitOptIn](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L47) · H2 仍需明确授权

**本轮通过 1 次**　模拟 H2，关闭一次性库开关。

初始化中止且不写数据，数据库类型本身不能代替授权。

### [rejectsUnmarkedDatabaseWithExistingData](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L55) · 已有业务数据不能初始化

**本轮通过 1 次**　模拟已授权 H2，库内已有数据但没有初始化标记。

拒绝写入且尚未读取口令，防止污染现有库。

### [missingInputForAnyRolePreventsAllWrites](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L64) · 任一角色输入缺失都整体失败

**本轮通过 3 次**　参数化运行三次，依次缺少创作者、审核员、管理员的口令。

分别验证三个场景都不编码、不插入、不登记，避免只建部分账号。

① CREATOR 缺失　② REVIEWER 缺失　③ ADMIN 缺失

### [rejectsShortOrMalformedInput](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L73) · 演示口令格式校验

**本轮通过 5 次**　五次依次输入过短、全数字、全字母、含空格、含非半角字符的测试值。

五次均拒绝且不落库。演示初始化要求 12 至 60 位，与普通注册规则不同。

① 长度不足　② 全数字　③ 全字母　④ 含空格　⑤ 非半角字符

### [rejectsMoreThanSixtyCharacters](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L80) · 超过长度上限

**本轮通过 1 次**　给一个演示角色传入超过 60 位的输入。

所有账号都不写入，检查长度上限。

### [rejectsDuplicateInputsAcrossRoles](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L87) · 三个角色不可共用口令

**本轮通过 1 次**　让不同角色使用重复输入。

拒绝整批初始化，避免不同角色共用同一个口令。

### [mapsEachRoleAndMarksOnlyAfterAllThreeInserts](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L95) · 三角色正确映射并且只初始化一次

**本轮通过 1 次**　模拟有效输入和完成标志，连续调用初始化两次。

第一次按对应角色插入三条后才能写标记。第二次发现标记直接结束，不再编码或创建用户。

## LiveHubTest

### [login](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L29) · 模拟登录身份

**辅助方法**　构造带有用户编号、会话和权限的登录对象。

为后续测试提供可以独立撤销的身份。

### [connect](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L44) · 模拟在线连接

**辅助方法**　模拟 WebSocket 连接和异步发送端，并连接到消息中心。

返回可被 Mockito 检查的发送端，便于判断消息是否真的发出。

### [originAndSessionRequired](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L53) · 同源和会话都要检查

**本轮通过 1 次**　分别测试缺失来源、错误协议、端口、相似域名、重复来源，以及无会话或身份不匹配。

合法单一来源才通过来源判断。即使来源合法，缺会话或凭据不一致也返回 403。

### [logoutRevocationAndDisableStopDelivery](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L79) · 退出、撤权和禁用后停止推送

**本轮通过 1 次**　建立三个模拟连接，分别使会话失效、移除审核权限和禁用账号，再触发通知。

三个发送端都没有收到调用，说明连接建立后仍会检查资格。

### [missingRecipientsSkipDelivery](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L94) · 找不到接收人不发送

**本轮通过 1 次**　让仓库对指定审核员和所有者均返回空值，触发两种通知。

在线用户没有收到消息。不能因为目标缺失就广播给其他人。

### [onlyCommittedChangesReachTheirRecipient](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L103) · 提交后只通知对应用户

**本轮通过 1 次**　模拟事务外、事务回滚和成功提交，分别检查审核员与创作者的发送端。

提交前不发送，回滚不发送。提交后审核员只收到 review，所有者只收到 animation，且无额外发送。

## ReviewRaceTest

### [prepare](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L35) · 准备并发测试库

**辅助方法**　保持内存库连接并建立审核所需的测试数据。

让两个事务都能操作同一条待审记录。

### [close](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L44) · 释放事务测试环境

**辅助方法**　先关闭 Spring 上下文，再关闭保持内存库的连接。

即使上下文关闭产生异常，也会进入 finally 清理连接。

### [service](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L52) · 建立真实事务服务

**辅助方法**　向 Spring 上下文注册 JDBC、事务管理器、指定审核仓库和依赖服务。

从容器取得 ReviewService，让事务代理真正执行，避免直接 new 服务绕过事务。

### [oppositeDecisionsCommitExactlyOneMatchingAuditEntry](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L63) · 两个相反决定只有一个成功

**本轮通过 1 次**　两个线程在各自事务里先读到 IN_REVIEW，借助倒计时锁存器同步，再分别通过和驳回。同名内部方法 assignedStatus 用于同步读取。

两个布尔结果必须不同，最终状态、意见和唯一日志必须与获胜方一致。测试不预设哪方获胜。

### [assignedStatus](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L66) · 同步两笔事务的读取

**辅助方法**　重写测试仓库的 assignedStatus，确认事务活跃且读到待审核状态，两个请求到齐后才放行。

这是第 63 行方法里的并发控制辅助代码，让竞争可复现，超时则测试失败。

### [decide](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L101) · 把审批冲突转换成可比较结果

**辅助方法**　在每个线程调用审核服务，成功返回真；捕获业务拒绝时核对原因。

只有 CONFLICT 可作为预期失败返回假，其他错误不能混为正常竞争。

### [auditInsertFailureRollsBackDecisionAndNote](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L111) · 审计失败必须回滚审批

**本轮通过 1 次**　给 H2 审计表增加禁止 APPROVE 的测试约束，执行通过操作，主动使日志写入失败。

期望数据完整性异常，再查数据库仍为 IN_REVIEW、意见为空、日志数为 0。证明审批和审计在同一事务。

## ReviewWorkflowTest

### [concurrentDecisionDoesNotNotify](../backend/src/test/java/cn/pixelstudio/ReviewWorkflowTest.java#L15) · 并发冲突不发通知

**本轮通过 1 次**　用模拟仓库制造读取时待审、实际更新影响零行的情形。

抛出业务冲突且事件端口没有任何调用。这个用例独立验证规则，并发数据库行为另看 ReviewRaceTest。

### [rejectedRevisionCopiesOnlyAfterLink](../backend/src/test/java/cn/pixelstudio/ReviewWorkflowTest.java#L23) · 修订时先建关联再复制素材

**本轮通过 1 次**　模拟已驳回的旧版 2，调用 revise 建立版本 3。

按顺序验证锁住旧版、关联新旧版、复制素材。返回新编号 3。

### [submissionChecksOwnershipBeforeWritingAndPublishing](../backend/src/test/java/cn/pixelstudio/ReviewWorkflowTest.java#L33) · 提审必须先查归属

**本轮通过 1 次**　准备可提交的草稿，调用审核核心提交给审核员 8。

Mockito 按顺序检查先通过归属端口加载，再更新草稿，最后发布提交事件。

## TimingTest

### [asset](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L19) · 构造时长元数据

**辅助方法**　把传入时长列表放进 Asset 对象。

测试无需真实上传图片就能切换时序。

### [disabledModelStillAllowsExactTimingAnalysis](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L23) · 未启用模型仍能计算节奏

**本轮通过 1 次**　输入 80、160、100、60，先做本地统计，再请求未配置的模型。

4 帧共 400 毫秒，最短 60、最长 160、首次最长是第 2 帧，平均每秒 10 帧。模型请求 503 且没有调用推理。

### [permissionFailurePreventsModelUse](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L32) · 未授权时不能调用模型

**本轮通过 1 次**　让素材读取对其他用户返回 404，再请求建议。

原样返回 404，并验证模型对象没有发生任何调用。先做归属检查，后处理数据。

### [lateSuggestionCannotDescribeChangedTiming](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L39) · 生成建议期间节奏发生变化

**本轮通过 1 次**　模拟模型调用前后返回不同的帧时长。

服务返回 409，防止把旧建议套在新节奏上。

### [loopbackContractContainsOnlyTimingAndRejectsMalformedResponse](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L47) · 模型请求最小化和异常响应

**本轮通过 1 次**　启动本机 HTTP 替身，捕获请求，先返回模拟建议，再返回空对象。

用户消息只含四个时长数字，请求中没有所有者名称。合法结果与时长对应，异常格式返回 502。这里没有真实大模型推理。
