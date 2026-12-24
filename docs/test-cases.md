# 73 项后端测试与源码位置

读取五轮普通构建和五轮联调的 100 份 Surefire XML，每次均为相同的 10 个测试类、73 项执行结果，无失败、错误和跳过。参数化用例按实际参数组列出。额外的浏览器和 Godot 验收不叠加进 JUnit 数量。

在仓库根目录执行 `mvn -f backend/pom.xml clean verify`。原始报告位于 `backend/target/surefire-reports`，服务层报告在 `backend/target/site/jacoco/index.html`。见[五轮结果](evidence/acceptance-20261221/runs.json)和[日志摘录](evidence/acceptance-20261221/maven.txt)。

| 测试类 | 实际用例数 | 检验重点 |
|---|---:|---|
| AnimationPageTest | 4 | 动画分页、关键字与归属 |
| AuditTest | 2 | 审核日志分页、过滤和事务 |
| BusinessTimeTest | 2 | 时间戳与旧表升级 |
| DatabaseSeedTest | 1 | 重复初始化时保留原权限配置 |
| FoundationTest | 37 | MockMvc 接口、持久化、错误响应、授权和业务操作 |
| GradingDemoGuardTest | 14 | 演示账号初始化的条件、约束与原子性 |
| LiveHubTest | 4 | 通知隔离、撤权、会话和事务 |
| ReviewRaceTest | 2 | 相反决定并发提交与审计故障回滚 |
| ReviewWorkflowTest | 3 | 独立审核核心与端口调用 |
| TimingTest | 4 | 时长统计与本机 HTTP 替身，未请求大模型 |

## 可复核用例

链接指向本次测试源码的声明行。`[n]` 是测试报告中的参数组编号。

| 序号 | 类 | 方法与源码 |
|---:|---|---|
| 1 | AnimationPageTest | [`defaultsAndLegacyList`](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L43) |
| 2 | AnimationPageTest | [`hidesOtherOwnersProjects`](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L62) |
| 3 | AnimationPageTest | [`literalSearchAndOffset`](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L53) |
| 4 | AnimationPageTest | [`rejectsInvalidParameters`](../backend/src/test/java/cn/pixelstudio/AnimationPageTest.java#L67) |
| 5 | AuditTest | [`adminCanFilterAndPageNewestFirst`](../backend/src/test/java/cn/pixelstudio/AuditTest.java#L50) |
| 6 | AuditTest | [`requiresBusinessTransaction`](../backend/src/test/java/cn/pixelstudio/AuditTest.java#L39) |
| 7 | BusinessTimeTest | [`freshSchemaProvidesDefaultsAndUpdateRules`](../backend/src/test/java/cn/pixelstudio/BusinessTimeTest.java#L22) |
| 8 | BusinessTimeTest | [`legacyAndPartiallyMigratedTablesSurviveRepeatedStartup`](../backend/src/test/java/cn/pixelstudio/BusinessTimeTest.java#L42) |
| 9 | DatabaseSeedTest | [`seedingTwicePreservesCustomizedPermissionsAndNames`](../backend/src/test/java/cn/pixelstudio/DatabaseSeedTest.java#L13) |
| 10 | FoundationTest | [`accessAndLoginFailuresHaveConsistentSafeResponses`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L525) |
| 11 | FoundationTest | [`accountPageRequiresAdministrationAndBoundedArguments`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L172) |
| 12 | FoundationTest | [`accountPagesKeepAllRolesAndIncludeUnassignedUsers`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L140) |
| 13 | FoundationTest | [`adminPermissionsReflectAfterRelogin`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L185) |
| 14 | FoundationTest | [`adminUserLifecycle`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L212) |
| 15 | FoundationTest | [`animationCrudAndOwnerIsolation`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L103) |
| 16 | FoundationTest | [`anonymousLiveAndTimingRequireAuthentication`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L62) |
| 17 | FoundationTest | [`assignedRoleCannotBeDeleted`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L299) |
| 18 | FoundationTest | [`builtInAdminRoleProtected`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L288) |
| 19 | FoundationTest | [`changedOrderedDurationsInvalidateJobEvenWhenImageAndTotalMatch`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L458) |
| 20 | FoundationTest | [`currentUserHasCreatorAuthorities`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L263) |
| 21 | FoundationTest | [`duplicateUsernameRejected`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L75) |
| 22 | FoundationTest | [`godotExportPreservesAtlasAndNonUniformTiming`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L565) |
| 23 | FoundationTest | [`healthIsPublic`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L69) |
| 24 | FoundationTest | [`internalErrorsDoNotExposeTechnicalDetails`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L675) |
| 25 | FoundationTest | [`invalidProjectNameRejected`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L268) |
| 26 | FoundationTest | [`jsonEnvelopePreservesObjectsArraysAndErrors`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L635) |
| 27 | FoundationTest | [`loginRequired`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L72) |
| 28 | FoundationTest | [`logoutInvalidatesSession`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L96) |
| 29 | FoundationTest | [`missingProjectRejected`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L273) |
| 30 | FoundationTest | [`ordinaryUserCannotManageRoles`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L124) |
| 31 | FoundationTest | [`ownerCrudAndIsolation`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L80) |
| 32 | FoundationTest | [`passwordStoredAsHash`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L244) |
| 33 | FoundationTest | [`processingJobsPreserveAlphaAndRejectStaleApply`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L420) |
| 34 | FoundationTest | [`profileSeparatesRolesAndOperations`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L253) |
| 35 | FoundationTest | [`projectSearchAndPaginationAreOwnerScoped`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L539) |
| 36 | FoundationTest | [`registrationRejectsInvalidUsername`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L241) |
| 37 | FoundationTest | [`registrationRejectsWeakPassword`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L238) |
| 38 | FoundationTest | [`rejectedReviewCanBeRevisedAndDraftRemoved`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L358) |
| 39 | FoundationTest | [`reviewAssignmentAndImmutableRevision`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L308) |
| 40 | FoundationTest | [`roleCrud`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L277) |
| 41 | FoundationTest | [`spriteExportKeepsExactPixelsAndTiming`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L397) |
| 42 | FoundationTest | [`taskCancellationAndRetryPreserveSnapshotsAndAccess`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L597) |
| 43 | FoundationTest | [`unknownPermissionRejected`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L293) |
| 44 | FoundationTest | [`validationErrorsDoNotEchoCredentials`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L516) |
| 45 | FoundationTest | [`writeWithoutDeleteCannotRemoveOwnedProject`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L648) |
| 46 | FoundationTest | [`wrongPasswordRejected`](../backend/src/test/java/cn/pixelstudio/FoundationTest.java#L249) |
| 47 | GradingDemoGuardTest | [`h2RequiresExplicitOptIn`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L47) |
| 48 | GradingDemoGuardTest | [`mapsEachRoleAndMarksOnlyAfterAllThreeInserts`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L95) |
| 49 | GradingDemoGuardTest | [`missingInputForAnyRolePreventsAllWrites[1]`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L64) |
| 50 | GradingDemoGuardTest | [`missingInputForAnyRolePreventsAllWrites[2]`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L64) |
| 51 | GradingDemoGuardTest | [`missingInputForAnyRolePreventsAllWrites[3]`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L64) |
| 52 | GradingDemoGuardTest | [`rejectsDuplicateInputsAcrossRoles`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L87) |
| 53 | GradingDemoGuardTest | [`rejectsMoreThanSixtyCharacters`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L80) |
| 54 | GradingDemoGuardTest | [`rejectsOtherEnginesEvenWithOptIn`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L40) |
| 55 | GradingDemoGuardTest | [`rejectsShortOrMalformedInput[1]`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L73) |
| 56 | GradingDemoGuardTest | [`rejectsShortOrMalformedInput[2]`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L73) |
| 57 | GradingDemoGuardTest | [`rejectsShortOrMalformedInput[3]`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L73) |
| 58 | GradingDemoGuardTest | [`rejectsShortOrMalformedInput[4]`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L73) |
| 59 | GradingDemoGuardTest | [`rejectsShortOrMalformedInput[5]`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L73) |
| 60 | GradingDemoGuardTest | [`rejectsUnmarkedDatabaseWithExistingData`](../backend/src/test/java/cn/pixelstudio/GradingDemoGuardTest.java#L55) |
| 61 | LiveHubTest | [`logoutRevocationAndDisableStopDelivery`](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L79) |
| 62 | LiveHubTest | [`missingRecipientsSkipDelivery`](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L94) |
| 63 | LiveHubTest | [`onlyCommittedChangesReachTheirRecipient`](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L103) |
| 64 | LiveHubTest | [`originAndSessionRequired`](../backend/src/test/java/cn/pixelstudio/LiveHubTest.java#L53) |
| 65 | ReviewRaceTest | [`auditInsertFailureRollsBackDecisionAndNote`](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L111) |
| 66 | ReviewRaceTest | [`oppositeDecisionsCommitExactlyOneMatchingAuditEntry`](../backend/src/test/java/cn/pixelstudio/ReviewRaceTest.java#L63) |
| 67 | ReviewWorkflowTest | [`concurrentDecisionDoesNotNotify`](../backend/src/test/java/cn/pixelstudio/ReviewWorkflowTest.java#L15) |
| 68 | ReviewWorkflowTest | [`rejectedRevisionCopiesOnlyAfterLink`](../backend/src/test/java/cn/pixelstudio/ReviewWorkflowTest.java#L23) |
| 69 | ReviewWorkflowTest | [`submissionChecksOwnershipBeforeWritingAndPublishing`](../backend/src/test/java/cn/pixelstudio/ReviewWorkflowTest.java#L33) |
| 70 | TimingTest | [`disabledModelStillAllowsExactTimingAnalysis`](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L23) |
| 71 | TimingTest | [`lateSuggestionCannotDescribeChangedTiming`](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L39) |
| 72 | TimingTest | [`loopbackContractContainsOnlyTimingAndRejectsMalformedResponse`](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L47) |
| 73 | TimingTest | [`permissionFailurePreventsModelUse`](../backend/src/test/java/cn/pixelstudio/TimingTest.java#L32) |
