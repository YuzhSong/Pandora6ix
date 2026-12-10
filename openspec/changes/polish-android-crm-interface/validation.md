# 验证记录（2026-12-10）

## 构建与单元测试

- `:app:assembleDebug` 成功，产物为 `android/app/build/outputs/apk/debug/app-debug.apk`。
- 隔离 QA APK 和 Android instrumentation 测试代码编译成功，包含新增的 `CrmThemeDeviceTest`。
- `:app:testDebugUnitTest` 成功：200 个测试，0 失败、0 错误、0 跳过。
- `openspec validate polish-android-crm-interface --strict` 通过。
- `git diff --check` 通过。

构建时通过命令行临时使用独立 Kotlin daemon（8 GiB）和 Gradle heap（2 GiB），未修改仓库的 `gradle.properties`。单元测试使用 `-Dfile.encoding=GBK` 兼容当前 Windows 中文用户目录。

## 设备及视觉验收边界

- 尝试运行 `:app:connectedAvatarQaAndroidTest`，指定 `CrmThemeDeviceTest` 和 `CustomerProfilesDeviceTest`。
- QA 应用安装阶段返回 `INSTALL_FAILED_ABORTED: User rejected permissions`，实际运行测试数量为 0；不能视为设备测试通过。
- 用户明确选择“暂不进行手机测试”，因此没有重试手机安装。
- 尝试只读、无窗口的本地 Pixel_5 模拟器；图形初始化未完成，未取得可用测试设备。
- 新增测试覆盖 12 个主题的样例页面、窄屏和大字号、负责人单选及授权多选回调，但本次仅完成编译，尚无执行结果或截图。OpenSpec 任务 3.1 保留未完成状态。

## 修改范围

仅调整 Android CRM 展示组件和相关入口，复用现有主题颜色、圆角、间距及边框 Token；未修改 Web、后端、业务接口或权限规则。
