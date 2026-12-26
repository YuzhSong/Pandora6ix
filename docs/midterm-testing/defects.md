# 问题记录（进行中）

> **中期工作稿 · `6b8b482`** · 保留当时的待办、用例及判断。现行测试入口见[系统测试报告](../testing/README.md)。

## AND-01：共享完成状态变更后旧单元测试和设计文档未同步

- 类型：基线既有测试/文档不一致；未证明运行时产品缺陷。
- 复现：在基线 `6b8b482` 使用 JDK 21 和 Android SDK 运行 `:app:testDebugUnitTest`；193 项中 `DesignTokensTest.statusMappingFollowsDesignSystem` 失败，期望 INFO、实际 NEUTRAL。见 `D:\Code\midterm-android-retry.log` 和 Gradle XML。
- 根因：提交 `203edce` 根据 `openspec/changes/unify-task-completion-state` 将 ACTIVE 状态统一为未完成并改为中性色，但未更新该旧测试和设计表格；旧文档要求 IN_PROGRESS 显示进行中。
- 本次处理：将两种 ACTIVE 工作状态都明确断言为 NEUTRAL，更新过时说明；不改变产品运行逻辑。需执行完整 Android 回归后才能标记复测完成。
- 状态：修订待复测。人工需确认文档中其他关于状态色的旧条目与新版规范是否一致。
